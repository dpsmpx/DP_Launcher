#!/usr/bin/env python3
"""Verify the bundled database, its compression, integrity and classified coverage."""
import hashlib, json, pathlib, sqlite3, sys, tempfile, zipfile
from contextlib import closing
from build_app_categories import validate_izzy_metadata
with zipfile.ZipFile(sys.argv[1]) as apk:
    name='assets/dp_app_categories.sqlite'
    entry=apk.getinfo(name)
    manifest=json.loads(apk.read('assets/category_manifest.json'))
    assert entry.compress_type==zipfile.ZIP_DEFLATED,'Category database is not DEFLATE-compressed'
    assert 0<entry.compress_size<entry.file_size,'Database compression ineffective'
    assert manifest['schema']==1 and manifest['bytes']==entry.file_size and entry.file_size>1000000
    with tempfile.TemporaryDirectory() as work:
        path=pathlib.Path(work)/'catalog.sqlite'
        digest=hashlib.sha256()
        with apk.open(entry) as db,path.open('wb') as out:
            for chunk in iter(lambda:db.read(1024*1024),b''):
                digest.update(chunk)
                out.write(chunk)
        assert digest.hexdigest()==manifest['sha256']
        with closing(sqlite3.connect(path.resolve().as_uri()+'?mode=ro',uri=True)) as con:
            assert con.execute('PRAGMA user_version').fetchone()==(1,)
            count=con.execute('SELECT count(*) FROM apps').fetchone()[0]
            assert count>=1000000 and count==manifest['packages']
            assert con.execute("SELECT value FROM metadata WHERE key='unique_packages'").fetchone()==(str(count),)
            assert con.execute("SELECT 1 FROM categories WHERE key='unknown'").fetchone() is None
            assert not con.execute('PRAGMA foreign_key_check').fetchone()
            assert con.execute("SELECT 1 FROM apps WHERE package_name='org.fdroid.fdroid'").fetchone()
            sources=dict(con.execute('SELECT source_id,accepted_rows FROM sources'))
            assert sources.get(8,0)>=100 and sources.get(9,0)>=1000,'Incomplete FOSS catalog'
            validate_izzy_metadata(dict(con.execute('SELECT key,value FROM metadata')))
            print(f'Classified packages verified in APK: {count}')
    print(f'Category DB bytes: {entry.file_size}; compressed in APK: {entry.compress_size}; ratio: {entry.compress_size/entry.file_size:.3f}')
