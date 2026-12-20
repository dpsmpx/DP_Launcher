#!/usr/bin/env python3
"""Build a compact read-only offline database for the APK. No APK downloads."""
import argparse, hashlib, json, pathlib, sqlite3, subprocess, sys
from build_app_categories import download,validate_izzy_metadata

LICENSES={
 1:'https://raw.githubusercontent.com/heysupratim/android-app-categories/master/UNLICENSE.txt',
 2:'https://raw.githubusercontent.com/gauthamp10/Google-Playstore-Dataset/main/LICENSE',
 3:'https://www.gnu.org/licenses/gpl-3.0.txt',
 4:'https://creativecommons.org/licenses/by/4.0/legalcode.txt',
 5:'https://creativecommons.org/licenses/by/4.0/legalcode.txt',
 6:'https://creativecommons.org/licenses/by/4.0/legalcode.txt',
 7:'https://creativecommons.org/licenses/by/4.0/legalcode.txt',
 8:'https://gitlab.com/IzzyOnDroid/repo/-/raw/master/LICENSE',
 9:'https://gitlab.com/fdroid/fdroiddata/-/raw/master/LICENSE',
 10:'https://gitlab.com/fdroid/fdroiddata/-/raw/master/LICENSE'}
def main():
    p=argparse.ArgumentParser()
    p.add_argument('--output-dir',type=pathlib.Path,required=True)
    p.add_argument('--cache-dir',type=pathlib.Path,required=True)
    a=p.parse_args()
    a.output_dir.mkdir(parents=True,exist_ok=True)
    a.cache_dir.mkdir(parents=True,exist_ok=True)
    db=a.output_dir/'dp_app_categories.sqlite'
    subprocess.run([sys.executable,str(pathlib.Path(__file__).with_name('build_app_categories.py')),
                    '--output',str(db),'--cache-dir',str(a.cache_dir),'--replace','--foss','--allow-partial'],check=True)
    with sqlite3.connect(db) as con:
        sources=con.execute('SELECT source_id,name,license,url,notes,accepted_rows FROM sources ORDER BY source_id').fetchall()
        counts={s[0]:s[-1] for s in sources}
        winners=dict(con.execute('SELECT source_id,count(*) FROM apps GROUP BY source_id'))
        n=con.execute('SELECT count(*) FROM apps').fetchone()[0]
        if n<1000000 or counts.get(9,0)<1000 or counts.get(8,0)<100:
            raise SystemExit('Incomplete category catalog: require >=1M unique packages, F-Droid >=1000 and IzzyOnDroid >=100')
        assert con.execute('PRAGMA integrity_check').fetchone()==('ok',)
        assert not con.execute('PRAGMA foreign_key_check').fetchone()
        plan=con.execute("EXPLAIN QUERY PLAN SELECT c.folder_key,c.label_en,c.label_ru FROM apps a JOIN categories c USING(category_id) WHERE a.package_name=?",('org.fdroid.fdroid',)).fetchall()
        assert any('SEARCH a USING PRIMARY KEY' in row[3] for row in plan),plan
        meta=dict(con.execute('SELECT key,value FROM metadata'))
        validate_izzy_metadata(meta)
        completed=set(json.loads(meta['completed_inputs']))
        required={f'Part{i}.csv.tar.gz' for i in (1,2,3)}
        if not required.issubset(completed):raise SystemExit('Missing full input: '+str(sorted(required-completed)))
        if json.loads(meta['valid_input_rows']).get('2',0)<2200000:raise SystemExit('Google Play dataset appears incomplete')
        details=json.loads(meta['input_details'])
        for i in (1,2,3):
            name=f'Part{i}.csv.tar.gz'; minimum=650000 if i<3 else 600000
            row=details.get(name,{})
            if row.get('source')!=2 or row.get('valid',0)<minimum or row.get('classified',0)<minimum-100000:
                raise SystemExit('Incomplete Google Play partition: '+name)
            if row['valid']!=row['classified']+row['unknown']:raise SystemExit('Inconsistent input counts: '+name)
        if int(meta['unknown_packages'])!=0 or con.execute("SELECT 1 FROM categories WHERE key='unknown'").fetchone():
            raise SystemExit('Unclassified rows must not be packaged')
        if counts.get(2,0)<1000000:raise SystemExit('Google Play classified coverage unexpectedly small')
        skipped=sum(json.loads(meta['uncategorized_input_rows']).values())
        invalid=sum(json.loads(meta['invalid_input_rows']).values())
        if sum(winners.values())!=n:raise SystemExit('Inconsistent source attribution')
        assert con.execute("SELECT 1 FROM apps WHERE package_name='org.fdroid.fdroid'").fetchone()
    lines=[f'Offline category database: {n:,} classified unique packages; {db.stat().st_size:,} bytes.',
           f'Uncategorized input rows skipped: {skipped:,} (not unique package count); ID-only dump not downloaded.',f'Invalid package IDs skipped: {invalid:,}.','Package/category facts normalized and deduplicated by DP Launcher. No APKs, icons or app descriptions included.','']
    for sid,name,license,url,notes,count in sources:
        lines.extend([f'{name} — {license}',url,notes,f'Accepted input rows: {count:,}',f'Final unique packages attributed to this source: {winners.get(sid,0):,}',LICENSES[sid],''])
    for name,row in sorted(details.items()):
        lines.append(f"{name}: {row['valid']:,} valid IDs; {row['classified']:,} classified rows; {row['unknown']:,} uncategorized; {row['invalid']:,} invalid IDs")
    lines.append(f'F-Droid archive accepted rows: {counts.get(10,0):,} (optional; active classifications take precedence).')
    lines.extend(['Verified IzzyOnDroid index: '+meta['izzy_index_url'],
                  'Index SHA-256: '+meta['izzy_index_sha256'],
                  'Signed entry: '+meta['izzy_entry_url'],
                  'Entry SHA-256: '+meta['izzy_entry_sha256'],
                  'Index size (bytes): '+meta['izzy_index_size'],
                  'Index timestamp (ms): '+meta['izzy_index_timestamp'],
                  'Index signer SHA-256: '+meta['izzy_index_signer_sha256'],
                  'Rejected Izzy endpoints: '+meta.get('izzy_index_rejected_endpoints','[]')])
    lines.extend(['Komi Store cached data — Apache-2.0 (repository matching only; no guessed package IDs)',
                  'https://github.com/komi-store/komi-store-backend-data',
                  'https://www.apache.org/licenses/LICENSE-2.0',
                  'Exact package matches: '+meta.get('komi_exact_package_matches','unavailable'),
                  'Source warnings: '+meta.get('input_warnings','[]')])
    lines.extend(['','Input SHA-256 fingerprints:'])
    for path in sorted(a.cache_dir.iterdir()):
        if path.is_file() and not path.name.endswith('.part'):
            with path.open('rb') as binary:
                lines.append(path.name+' '+hashlib.file_digest(binary,'sha256').hexdigest())
    (a.output_dir/'category_sources.txt').write_text('\n'.join(lines)+'\n',encoding='utf-8')
    licenses=[]
    for sid,*_ in sources:
        path=pathlib.Path(__file__).resolve().parents[1]/'LICENSE' if sid==3 else download(LICENSES[sid],a.cache_dir)
        licenses.append(f'\n===== Source {sid}: {LICENSES[sid]} =====\n'+path.read_text(encoding='utf-8',errors='strict'))
    licenses.append('\n===== Komi Store / Apache-2.0 =====\n'+download('https://www.apache.org/licenses/LICENSE-2.0.txt',a.cache_dir).read_text(encoding='utf-8'))
    (a.output_dir/'category_licenses.txt').write_text('\n'.join(licenses),encoding='utf-8')
    print('\n'.join(lines))
    with db.open('rb') as binary:
        digest=hashlib.file_digest(binary,'sha256').hexdigest()
    (a.output_dir/'category_manifest.json').write_text(json.dumps({'schema':1,'bytes':db.stat().st_size,'sha256':digest,'packages':n})+'\n',encoding='utf-8')
    print('DP_CATEGORY_DB',n,db.stat().st_size,digest)
if __name__=='__main__':main()
