#!/usr/bin/env python3
"""DP Launcher standalone Android package/category database builder.
Python 3.10+ standard library. --foss also requires JDK 17+ to verify the IzzyOnDroid signed index.
Default: fetch public datasets, merge, verify, atomically write SQLite. --foss adds F-Droid and IzzyOnDroid plus exact Komi repository matches.
--seed-db: reuse the supplied verified starter database. --seed-only: no large archives.
--local-appgoblin: optionally supply a more recent licensed .tsv.xz export.
"""
import argparse, csv, gzip, hashlib, io, json, lzma, os, re, shutil, sqlite3, subprocess, tarfile, tempfile, urllib.request, zipfile, time
from collections import Counter
from functools import lru_cache
from pathlib import Path

SEED_URL='https://raw.githubusercontent.com/heysupratim/android-app-categories/master/apps_with_category.txt'
ANDRO_URL='https://raw.githubusercontent.com/Trustworthy-Software/Revisiting-Android-App-Categorization/main/0_Data/CSV/0_AndroCatSet.csv'
PLAY_BASE='https://raw.githubusercontent.com/gauthamp10/Google-Playstore-Dataset/main/dataset/'
GOBLIN_BASE='https://raw.githubusercontent.com/appgoblin-dev/appgoblin-data/main/data/'
PACKAGE=re.compile(r'[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+\Z')
GAMES=set('action adventure arcade board card casino casual educational music puzzle racing role_playing simulation strategy trivia word'.split())
ALIASES={'media_and_video':'video_players','media_and_videos':'video_players','media_and_vide0':'video_players','video_players_and_editors':'video_players','media_and_audio':'music_audio','music_and_audio':'music_audio','travel_and_locale':'travel_local','travel_and_local':'travel_local','transportation':'maps_navigation','transport':'maps_navigation','maps_and_navigation':'maps_navigation','libraries_and_demo':'libraries_demo','library_and_demos':'libraries_demo','health_and_fitness':'health_fitness','news_and_magazines':'news_magazines','books_and_reference':'books_reference','art_and_design':'art_design','food_and_drink':'food_drink','auto_and_vehicles':'auto_vehicles','house_and_home':'house_home','utilities':'tools','offic':'productivity','office':'productivity','puzles':'game_puzzle','brain_games':'game_puzzle','board_games':'game_board','racing_games':'game_racing','quiz':'game_trivia','sport':'sports','general_culture':'education','game':'games','game_games':'games','library_and_demo':'libraries_demo','libraries_and_demos':'libraries_demo'}
LABELS={
 'unknown':('Unknown','Не определено'),
 'art_design':('Art & design','Искусство и дизайн'), 'auto_vehicles':('Auto & vehicles','Авто и транспорт'), 'beauty':('Beauty','Красота'), 'books_reference':('Books & reference','Книги и справочники'), 'business':('Business','Бизнес'), 'comics':('Comics','Комиксы'), 'communication':('Communication','Связь'), 'dating':('Dating','Знакомства'), 'development':('Development','Разработка'), 'education':('Education','Образование'), 'entertainment':('Entertainment','Развлечения'), 'events':('Events','События'), 'finance':('Finance','Финансы'), 'food_drink':('Food & drink','Еда и напитки'), 'health_fitness':('Health & fitness','Здоровье и фитнес'), 'house_home':('House & home','Дом'), 'libraries_demo':('Libraries & demos','Библиотеки и демо'), 'lifestyle':('Lifestyle','Образ жизни'), 'maps_navigation':('Maps & navigation','Карты и навигация'), 'medical':('Medical','Медицина'), 'music_audio':('Music & audio','Музыка и аудио'), 'news_magazines':('News & magazines','Новости и журналы'), 'parenting':('Parenting','Родительство'), 'personalization':('Personalization','Персонализация'), 'photography':('Photography','Фотография'), 'productivity':('Productivity','Продуктивность'), 'shopping':('Shopping','Покупки'), 'social':('Social','Социальные сети'), 'sports':('Sports','Спорт'), 'tools':('Tools','Инструменты'), 'travel_local':('Travel & local','Путешествия'), 'video_players':('Video players & editors','Видео'), 'weather':('Weather','Погода'), 'games':('Games','Игры'), 'game_action':('Action','Экшен'), 'game_adventure':('Adventure','Приключения'), 'game_arcade':('Arcade','Аркады'), 'game_board':('Board','Настольные игры'), 'game_card':('Card','Карточные игры'), 'game_casino':('Casino','Казино'), 'game_casual':('Casual','Казуальные игры'), 'game_educational':('Educational games','Обучающие игры'), 'game_music':('Music games','Музыкальные игры'), 'game_puzzle':('Puzzle','Головоломки'), 'game_racing':('Racing','Гонки'), 'game_role_playing':('Role-playing','Ролевые игры'), 'game_simulation':('Simulation','Симуляторы'), 'game_sports':('Sports games','Спортивные игры'), 'game_strategy':('Strategy','Стратегии'), 'game_trivia':('Trivia','Викторины'), 'game_word':('Word games','Словесные игры'), 'game_family':('Family games','Семейные игры')}
CONFLICT_FINE={'com.aloha.browser','com.wacom.bamboopapertab','com.lw.highstylelauncher','com.reebee.reebee'}
SOURCES={
 1:('heysupratim/android-app-categories','Unlicense','https://github.com/heysupratim/android-app-categories','Historical Play Store snapshot; date not asserted. Source blob b614f9eefc7d90a8fcc3076e36df64ebeb2a2281.'),
 2:('Gautham Prakash / Google-Playstore-Dataset','MIT','https://github.com/gauthamp10/Google-Playstore-Dataset','June 2021 snapshot; see original LICENSE.'),
 3:('Alecci et al. / AndroCatSet','GPL-3.0','https://github.com/Trustworthy-Software/Revisiting-Android-App-Categorization','ICSE 2024 artifact, DOI 10.5281/zenodo.10378629; selected store categories and manually annotated classes. Source blob e3241dafc25862815a040a6a25bc9a5b3cdd30ad.'),
 4:('AppGoblin metrics','CC BY 4.0','https://appgoblin.info/free-app-datasets','Data provided by AppGoblin. https://creativecommons.org/licenses/by/4.0/; GitHub compressed snapshot.'),
 5:('AppGoblin all known apps','CC BY 4.0','https://appgoblin.info/free-app-datasets','Data provided by AppGoblin. https://creativecommons.org/licenses/by/4.0/; GitHub compressed snapshot.'),
 6:('AppGoblin live apps','CC BY 4.0','https://appgoblin.info/free-app-datasets','Data provided by AppGoblin. https://creativecommons.org/licenses/by/4.0/; GitHub compressed snapshot.'),
 8:('IzzyOnDroid','GPL-2.0-or-later (repository project; package/category facts only)','https://izzyondroid.org/','Index package/category facts; APKs and descriptions not included.'),
 9:('F-Droid Data','AGPL-3.0 (metadata project; package/category facts only)','https://gitlab.com/fdroid/fdroiddata','Index package/category facts; APKs and descriptions not included.'),
 10:('F-Droid archive','AGPL-3.0 (metadata project; package/category facts only)','https://f-droid.org/archive/','Historical index; fill gaps only, never override known active classifications.'),
 7:('AppGoblin user-supplied export','CC BY 4.0','https://appgoblin.info/free-app-datasets','Data provided by AppGoblin. https://creativecommons.org/licenses/by/4.0/; user-supplied licensed file.')}

def slug(s): return re.sub(r'[^a-z0-9]+','_',str(s or '').strip().lower().replace('&',' and ')).strip('_')
def category(s):
    # Store categories are a tiny repeated vocabulary; bound both key length
    # and cache size so arbitrary upstream strings cannot inflate the cache.
    if not isinstance(s,str) or len(s)>128:return None
    return normalized_category(s)

@lru_cache(maxsize=256)
def normalized_category(s):
    k=slug(s)
    if not k or k in {'unknown','undefined','null','none','uncategorized','n_a','application','applications'}: return None
    k=ALIASES.get(k,k)
    if k in GAMES: k='game_'+k
    return k if k in LABELS else None

def schema(db):
    db.executescript('''PRAGMA page_size=4096; PRAGMA journal_mode=DELETE; PRAGMA synchronous=NORMAL; PRAGMA foreign_keys=ON; PRAGMA user_version=1;
CREATE TABLE sources(source_id INTEGER PRIMARY KEY,name TEXT NOT NULL,license TEXT NOT NULL,url TEXT NOT NULL,notes TEXT NOT NULL,accepted_rows INTEGER NOT NULL DEFAULT 0);
CREATE TABLE categories(category_id INTEGER PRIMARY KEY,key TEXT NOT NULL UNIQUE CHECK(key<>'unknown'),folder_key TEXT NOT NULL,label_en TEXT NOT NULL,label_ru TEXT NOT NULL);
CREATE TABLE apps(package_name TEXT PRIMARY KEY COLLATE BINARY,category_id INTEGER NOT NULL REFERENCES categories(category_id),source_id INTEGER NOT NULL REFERENCES sources(source_id)) WITHOUT ROWID;
CREATE TABLE fine_classes(package_name TEXT PRIMARY KEY COLLATE BINARY REFERENCES apps(package_name),class_name TEXT NOT NULL,source_id INTEGER NOT NULL REFERENCES sources(source_id)) WITHOUT ROWID;
CREATE TABLE metadata(key TEXT PRIMARY KEY,value TEXT NOT NULL) WITHOUT ROWID;
CREATE VIEW app_categories AS SELECT a.package_name,c.key AS category,c.folder_key,c.label_en,c.label_ru,f.class_name AS fine_category,s.name AS source FROM apps a JOIN categories c USING(category_id) JOIN sources s ON s.source_id=a.source_id LEFT JOIN fine_classes f USING(package_name);
''')
    db.executemany('INSERT INTO sources(source_id,name,license,url,notes) VALUES(?,?,?,?,?)',[(i,*s) for i,s in SOURCES.items()])
    db.executemany('INSERT INTO metadata VALUES(?,?)',[('schema','1'),('purpose','Offline Android package-name classification for DP Launcher'),('package_case','case sensitive'),('category_precedence','classified packages only; archive has lowest known-category priority; otherwise higher source_id wins'),('fine_class_policy','AndroCatSet labels independent of broad category; conflicting fine annotations omitted'),('license_policy','Retain source notices. Verify applicable dataset rights before public distribution; AppGoblin attribution required.')])

class Loader:
    def __init__(self,db): self.db=db; self.ids={}; self.counts=Counter(); self.invalid=Counter(); self.uncategorized=Counter(); self.input_rows=Counter(); self.inputs={}
    def cid(self,k):
        if k not in self.ids:
            en,ru=LABELS.get(k,(k.replace('_',' ').title(),k.replace('_',' ')))
            folder='games' if k.startswith('game_') else k
            self.ids[k]=self.db.execute('INSERT INTO categories(key,folder_key,label_en,label_ru) VALUES(?,?,?,?)',(k,folder,en,ru)).lastrowid
        return self.ids[k]
    def add(self,rows,source,min_rows=0,min_valid_rows=0,input_name=None):
        if input_name is not None and input_name in self.inputs:raise ValueError('Duplicate input name: '+input_name)
        buf=[]; fine=[]; count=0; invalid=0; unknown=0; valid=0
        before_ids=self.ids.copy()
        def flush():
            # Stable order preserves the first row at equal source priority.
            # Nearby primary keys improve B-tree locality without sorting a full source.
            buf.sort(key=lambda row:row[0])
            self.db.executemany('INSERT INTO apps VALUES(?,?,?) ON CONFLICT(package_name) DO UPDATE SET category_id=excluded.category_id,source_id=excluded.source_id WHERE (CASE WHEN excluded.source_id=10 THEN 0 ELSE excluded.source_id END)>(CASE WHEN apps.source_id=10 THEN 0 ELSE apps.source_id END)',buf)
            self.db.executemany('INSERT OR IGNORE INTO fine_classes VALUES(?,?,?)',fine)
            buf.clear();fine.clear()
        self.db.execute('SAVEPOINT source_input')
        try:
            for p,c,*rest in rows:
                p=str(p or '').strip()
                if len(p)>255 or not PACKAGE.fullmatch(p): invalid+=1;continue
                valid+=1;k=category(c)
                if not k:unknown+=1;continue
                buf.append((p,self.cid(k),source)); count+=1
                if rest and rest[0] and p not in CONFLICT_FINE: fine.append((p,str(rest[0])[:100],source))
                if len(buf)>=25000:flush()
            if buf:flush()
            if valid<min_valid_rows:raise ValueError(f'Unexpectedly small input: {valid} valid rows < {min_valid_rows}')
            if count<min_rows:raise ValueError(f'Unexpectedly small index: {count} < {min_rows}')
            self.db.execute('UPDATE sources SET accepted_rows=? WHERE source_id=?',(self.counts[source]+count,source))
            self.db.execute('RELEASE source_input');self.db.commit()
        except BaseException:
            self.db.execute('ROLLBACK TO source_input');self.db.execute('RELEASE source_input')
            self.ids=before_ids;raise
        self.counts[source]+=count;self.invalid[source]+=invalid;self.uncategorized[source]+=unknown;self.input_rows[source]+=valid
        if input_name is not None:self.inputs[input_name]={'source':source,'valid':valid,'classified':count,'unknown':unknown,'invalid':invalid}
        print(f'{SOURCES[source][0]}: {count:,} classified rows; {unknown:,} uncategorized rows skipped; {invalid:,} invalid IDs',flush=True)
        return count

def download_cache_path(url,cache):
    return cache/(hashlib.sha256(url.encode()).hexdigest()[:16]+'-'+url.rsplit('/',1)[-1])

def download(url,cache,validate=None,max_bytes=None):
    path=download_cache_path(url,cache)
    if path.exists() and path.stat().st_size>0:
        try:
            if max_bytes is not None and path.stat().st_size>max_bytes:raise ValueError('oversized cached input')
            if validate is not None:validate(path)
            return path
        except (OSError,ValueError) as exc:
            print(f'Rejecting cached input {path.name}: {exc}',flush=True)
    temp=path.with_suffix(path.suffix+'.part')
    print('Downloading',url,flush=True)
    for attempt in range(3):
        try:
            req=urllib.request.Request(url,headers={'User-Agent':'DP-App-Categories-Builder/1.0'})
            with urllib.request.urlopen(req,timeout=60) as response,temp.open('wb') as out:
                if max_bytes is None:shutil.copyfileobj(response,out,1024*1024)
                else:
                    total=0
                    for chunk in iter(lambda:response.read(1024*1024),b''):
                        total+=len(chunk)
                        if total>max_bytes:raise ValueError('oversized download')
                        out.write(chunk)
            if temp.stat().st_size==0:raise ValueError('empty download')
            if validate is not None:validate(temp)
            temp.replace(path)
            break
        except (OSError,ValueError):
            if attempt==2:raise
            time.sleep(2**attempt)
        finally:
            if temp.exists():temp.unlink()
    return path

def seed_json(path):
    with path.open(encoding='utf-8-sig') as f: data=json.load(f)
    for a in data['apps']:yield a.get('packagename'),a.get('type')

def andro_csv(path):
    with path.open(encoding='utf-8-sig',newline='') as f:
        for a in csv.DictReader(f):yield a.get('pkgName'),a.get('googlePlayCategoryID'),a.get('classID')

class SequentialReader(io.RawIOBase):
    """Expose tar's forward-only member as a non-seekable binary stream."""
    def __init__(self,source):self.source=source
    def readable(self):return True
    def readinto(self,buffer):return self.source.readinto(buffer)

def play_tar(path):
    found=False
    with tarfile.open(path,'r|gz') as archive:
        for member in archive:
            if member.isfile() and member.name.lower().endswith('.csv'):
                if found:raise ValueError('Multiple Google Play CSV members')
                found=True
                with archive.extractfile(member) as binary,io.TextIOWrapper(io.BufferedReader(SequentialReader(binary)),encoding='utf-8-sig',newline='') as f:
                    reader=csv.reader(f)
                    first=next(reader,None)
                    if not first:raise ValueError('Empty Google Play CSV')
                    if {'App Id','Category'}.issubset(first):
                        if first.count('App Id')!=1 or first.count('Category')!=1:raise ValueError('Duplicate Google Play CSV columns')
                        pk,cat=first.index('App Id'),first.index('Category')
                    elif len(first)==24 and PACKAGE.fullmatch(first[1]):
                        pk,cat=1,2
                        yield first[pk],first[cat]
                    else:raise ValueError('Unrecognized Google Play CSV schema')
                    width=len(first)
                    for row in reader:
                        if len(row)!=width:raise ValueError('Inconsistent Google Play CSV width')
                        yield row[pk],row[cat]
    if not found:raise ValueError('Missing Google Play CSV member')

def appgoblin(path,allow_uncategorized=False):
    opener=lzma.open if path.suffix=='.xz' else gzip.open if path.suffix=='.gz' else open
    with opener(path,'rt',encoding='utf-8-sig',newline='') as f:
        reader=csv.DictReader(f,delimiter='\t'); names=reader.fieldnames or []
        fields={slug(k):k for k in names}
        if len(fields)!=len(names):raise ValueError('Duplicate AppGoblin columns')
        def pick(*names):return next((fields[n] for n in names if n in fields),None)
        pk=pick('store_id','app_id','package_name','packagename');cat=pick('app_category','category','genre');store=pick('store','appstore','platform','app_store')
        if not (pk and store and (cat or allow_uncategorized)):raise ValueError(f'No store/package/category columns in {path.name}: {reader.fieldnames}')
        for a in reader:
            if slug(a.get(store)) in {'android','google','google_play','googleplay','play_store','playstore','google_play_store'}:yield a.get(pk),a.get(cat) if cat else None

FDROID_URL='https://f-droid.org/repo/index-v1.jar'
FDROID_ARCHIVE_URL='https://f-droid.org/archive/index-v1.jar'
IZZY_BASE='https://apt.izzysoft.de/fdroid/repo'
# Primary rsync mirror documented by https://izzyondroid.org/docs/general/Mirrors/.
IZZY_BASES=(IZZY_BASE,'https://izzy.zw.is/fdroid/repo')
IZZY_SIGNER_SHA256='3bf0d6abfeae2f401707b6d966be743bf0eee49c2561b9ba39073711f628937a'
IZZY_MAX_BYTES=64*1024*1024
IZZY_ENTRY_MAX_BYTES=4*1024*1024
IZZY_BUNDLE_MAX_BYTES=IZZY_MAX_BYTES+IZZY_ENTRY_MAX_BYTES+4096

def izzy_cache_path(base,cache):
    return cache/(hashlib.sha256(base.encode()).hexdigest()[:16]+'-izzy-v2.zip')

def validate_izzy_metadata(meta):
    def hex_digest(key):
        value=meta.get(key,'')
        return isinstance(value,str) and re.fullmatch(r'[0-9a-f]{64}',value)
    def positive_decimal(key,limit):
        value=meta.get(key,'')
        return isinstance(value,str) and re.fullmatch(r'[1-9][0-9]{0,18}',value) and int(value)<=limit
    if (not any(meta.get('izzy_index_url')==base+'/index-v2.json' and
                meta.get('izzy_entry_url')==base+'/entry.jar' for base in IZZY_BASES) or
        meta.get('izzy_index_signer_sha256')!=IZZY_SIGNER_SHA256 or
        not hex_digest('izzy_index_sha256') or not hex_digest('izzy_entry_sha256') or
        not positive_decimal('izzy_index_size',IZZY_MAX_BYTES) or
        not positive_decimal('izzy_index_timestamp',2**63-1)):
        raise ValueError('Missing or invalid verified Izzy v2 index provenance')
KOMI_BASE='https://raw.githubusercontent.com/komi-store/komi-store-backend-data/main/cached-data/'
FD_MAP={
 'connectivity':'communication','development':'development','games':'games','graphics':'art_design',
 'internet':'communication','money':'finance','multimedia':'video_players','navigation':'maps_navigation',
 'phone_and_sms':'communication','reading':'books_reference','science_and_education':'education',
 'security':'tools','sports_and_health':'health_fitness','system':'tools','time':'productivity',
 'writing':'productivity','theming':'personalization','office':'productivity','news':'news_magazines',
 'weather':'weather','food':'food_drink','shopping':'shopping','pass_wallet':'finance',
 'music_and_audio':'music_audio','social_network':'social','file_management':'tools',
 'multimedia_and_graphics':'video_players','education':'education','productivity':'productivity'}
def fdroid_apps(path):
    with zipfile.ZipFile(path) as z:
        info=z.getinfo('index-v1.json')
        if info.file_size>256*1024*1024:raise ValueError('F-Droid index too large')
        with z.open(info) as binary:data=json.load(binary)
    apps=data.get('apps') if isinstance(data,dict) else None
    if not isinstance(apps,list):raise ValueError('Unexpected F-Droid index')
    return apps
def fdroid_category(app):
    categories=app.get('categories',[])
    if not isinstance(categories,list):return None
    for item in categories:
        if not isinstance(item,str):continue
        key=FD_MAP.get(slug(item)) or category(item)
        if key:return key
    return None
def fdroid_rows(apps):
    for app in apps:
        if isinstance(app,dict):yield app.get('packageName'),fdroid_category(app)

def verify_izzy_signature(path):
    java=(str(Path(os.environ['JAVA_HOME'])/'bin'/('java.exe' if os.name=='nt' else 'java'))
          if os.environ.get('JAVA_HOME') else 'java')
    verifier=Path(__file__).with_name('VerifyIzzyIndex.java')
    try:
        result=subprocess.run([java,str(verifier),str(path),IZZY_SIGNER_SHA256],
                              capture_output=True,text=True,timeout=60)
    except (OSError,subprocess.TimeoutExpired) as exc:
        raise ValueError(f'Izzy index signature verifier unavailable: {exc}') from exc
    if result.returncode!=0:raise ValueError('Izzy index signature verification failed: '+result.stderr.strip()[-600:])

def unique_json_pairs(pairs):
    result={}
    for key,value in pairs:
        if key in result:raise ValueError('duplicate JSON key: '+key)
        result[key]=value
    return result

def izzy_json(raw):
    return json.loads(raw,object_pairs_hook=unique_json_pairs)

def izzy_manifest(path):
    if not 0<path.stat().st_size<=IZZY_ENTRY_MAX_BYTES:raise ValueError('invalid entry.jar size')
    verify_izzy_signature(path)
    with zipfile.ZipFile(path) as archive:
        info=archive.getinfo('entry.json')
        if not 0<info.file_size<=IZZY_ENTRY_MAX_BYTES:raise ValueError('invalid entry.json size')
        data=izzy_json(archive.read(info))
    entry=data.get('index') if isinstance(data,dict) else None
    if not isinstance(entry,dict):raise ValueError('missing signed index descriptor')
    def positive(value,limit):return type(value) is int and 0<value<=limit
    if (entry.get('name') not in ('index-v2.json','/index-v2.json') or
        not isinstance(entry.get('sha256'),str) or not re.fullmatch(r'[0-9a-f]{64}',entry['sha256']) or
        not positive(entry.get('size'),IZZY_MAX_BYTES) or
        not positive(entry.get('numPackages'),2**31-1) or
        not positive(data.get('timestamp'),2**63-1)):
        raise ValueError('invalid signed index descriptor')
    return entry,data['timestamp']

class IzzySnapshotMismatch(ValueError):
    """A mirror may have advanced between entry.jar and index-v2.json."""

def izzy_rows(path,manifest,minimum):
    entry,timestamp=manifest
    if path.stat().st_size!=entry['size'] or file_sha256(path)!=entry['sha256']:
        raise IzzySnapshotMismatch('index-v2 size or SHA-256 differs from signed entry')
    with path.open('rb') as binary:data=izzy_json(binary.read())
    packages=data.get('packages') if isinstance(data,dict) else None
    repo=data.get('repo') if isinstance(data,dict) else None
    if (not isinstance(packages,dict) or len(packages)!=entry['numPackages'] or
        not isinstance(repo,dict) or type(repo.get('timestamp')) is not int or repo['timestamp']!=timestamp):
        raise ValueError('index-v2 package count or repo timestamp differs from signed entry')
    rows=[]
    for package,app in packages.items():
        metadata=app.get('metadata') if isinstance(app,dict) else None
        if not isinstance(metadata,dict):continue
        rows.append({'packageName':package,'categories':metadata.get('categories',[]),
                     'sourceCode':metadata.get('sourceCode')})
    classified={p for p,c in fdroid_rows(rows) if len(p)<=255 and PACKAGE.fullmatch(p) and category(c)}
    if len(classified)<minimum:raise ValueError(f'Incomplete signed Izzy index: {len(classified)} unique classified IDs < {minimum}')
    return rows

def izzy_provenance(base,entry_path,manifest):
    descriptor,timestamp=manifest
    return {'izzy_index_url':base+'/index-v2.json','izzy_entry_url':base+'/entry.jar',
            'izzy_index_sha256':descriptor['sha256'],'izzy_entry_sha256':file_sha256(entry_path),
            'izzy_index_signer_sha256':IZZY_SIGNER_SHA256,
            'izzy_index_size':str(descriptor['size']),'izzy_index_timestamp':str(timestamp)}

def izzy_cached(base,cache,minimum):
    path=izzy_cache_path(base,cache)
    if not 0<path.stat().st_size<=IZZY_BUNDLE_MAX_BYTES:raise ValueError('invalid cached Izzy bundle size')
    limits={'entry.jar':IZZY_ENTRY_MAX_BYTES,'index-v2.json':IZZY_MAX_BYTES}
    with tempfile.TemporaryDirectory(dir=cache) as temp,zipfile.ZipFile(path) as archive:
        root=Path(temp)
        if sorted(archive.namelist())!=sorted(limits):raise ValueError('invalid cached Izzy bundle members')
        for name,limit in limits.items():
            info=archive.getinfo(name)
            if info.is_dir() or not 0<info.file_size<=limit:raise ValueError('invalid cached Izzy member size')
            # Fixed filenames only; never extract a path supplied by the archive.
            with archive.open(info) as source,(root/name).open('wb') as out:
                total=0
                for chunk in iter(lambda:source.read(1024*1024),b''):
                    total+=len(chunk)
                    if total>limit:raise ValueError('oversized cached Izzy member')
                    out.write(chunk)
                if total!=info.file_size:raise ValueError('invalid cached Izzy member length')
        entry_path=root/'entry.jar'
        manifest=izzy_manifest(entry_path)
        return izzy_rows(root/'index-v2.json',manifest,minimum),izzy_provenance(base,entry_path,manifest)

def izzy_fetch(base,cache,minimum):
    for attempt in range(2):
        with tempfile.TemporaryDirectory(dir=cache) as temp:
            root=Path(temp)
            manifest=None
            rows=None
            def validate_entry(path):
                nonlocal manifest
                manifest=izzy_manifest(path)
            def validate_index(path):
                nonlocal rows
                rows=izzy_rows(path,manifest,minimum)
            entry_path=download(base+'/entry.jar',root,validate=validate_entry,max_bytes=IZZY_ENTRY_MAX_BYTES)
            try:
                index_path=download(base+'/index-v2.json',root,validate=validate_index,max_bytes=IZZY_MAX_BYTES)
            except IzzySnapshotMismatch:
                if attempt==0:continue
                raise
            if rows is None:raise ValueError('Izzy index returned without validation')
            provenance=izzy_provenance(base,entry_path,manifest)
            bundle=root/'snapshot.zip'
            with zipfile.ZipFile(bundle,'w',compression=zipfile.ZIP_STORED) as archive:
                archive.write(entry_path,'entry.jar')
                archive.write(index_path,'index-v2.json')
            # Publish the entire verified pair in one rename; never mix generations.
            bundle.replace(izzy_cache_path(base,cache))
            return rows,provenance
    raise ValueError('Izzy snapshot changed during download')

def izzy_index(cache,minimum):
    """Accept only a complete pinned signed v2 snapshot from one known endpoint."""
    rejected=[]
    errors=(OSError,ValueError,KeyError,zipfile.BadZipFile,RuntimeError,NotImplementedError)
    for base in IZZY_BASES:
        if not izzy_cache_path(base,cache).is_file():continue
        try:
            rows,provenance=izzy_cached(base,cache,minimum)
            return rows,provenance,rejected
        except errors as exc:rejected.append(f'{base} cache: {exc}')
    for base in IZZY_BASES:
        try:
            rows,provenance=izzy_fetch(base,cache,minimum)
            return rows,provenance,rejected
        except errors as exc:rejected.append(f'{base}: {exc}')
    raise ValueError('No verified complete IzzyOnDroid index: '+'; '.join(rejected))

def github_repo(url):
    from urllib.parse import urlparse
    try:p=urlparse(str(url or ''))
    except ValueError:return None
    if p.scheme not in ('http','https') or p.hostname!='github.com' or p.username or p.password:return None
    parts=p.path.strip('/').split('/')
    if len(parts)<2:return None
    owner,repo=parts[0],parts[1].removesuffix('.git')
    if not re.fullmatch(r'[A-Za-z0-9-]+',owner) or not re.fullmatch(r'[A-Za-z0-9_.-]+',repo) or repo in ('.','..'):return None
    return (owner+'/'+repo).lower()
def komi_repos(cache):
    repos=set()
    for name in ('trending','new-releases','most-popular'):
        data=json.loads(download(KOMI_BASE+name+'/android.json',cache).read_text(encoding='utf-8'))
        rows=data.get('repositories') if isinstance(data,dict) else None
        if not isinstance(rows,list):raise ValueError('Unexpected Komi catalog')
        for row in rows:
            if not isinstance(row,dict):continue
            repo=github_repo(row.get('htmlUrl'))
            if repo:repos.add(repo)
    if not repos:raise ValueError('Empty Komi catalog')
    return repos
def add_foss(loader,cache,run):
    # Retain only repository/package identities, not the full parsed active indexes.
    identities=set()
    for sid,url,minimum in ((8,IZZY_BASE,100),(9,FDROID_URL,1000),(10,FDROID_ARCHIVE_URL,100)):
        def load(sid=sid,url=url,minimum=minimum):
            if sid==8:rows,provenance,rejected=izzy_index(cache,minimum)
            else:rows=fdroid_apps(download(url,cache))
            count=loader.add(fdroid_rows(rows),sid,min_rows=minimum)
            if sid==8:
                loader.db.executemany('INSERT INTO metadata VALUES(?,?)',[
                    *provenance.items(),
                    ('izzy_index_rejected_endpoints',json.dumps(rejected))])
                loader.db.commit()
            if sid!=10:
                for a in rows:
                    if not isinstance(a,dict):continue
                    p=a.get('packageName')
                    repo=github_repo(a.get('sourceCode'))
                    if repo and isinstance(p,str) and PACKAGE.fullmatch(p) and len(p)<=255 and fdroid_category(a):
                        identities.add((repo,p))
            return count
        run(SOURCES[sid][0],load)
    def komi():
        repos=komi_repos(cache)
        matched={p for repo,p in identities if repo in repos}
        loader.db.executemany('INSERT INTO metadata VALUES(?,?)',[
            ('komi_repositories',str(len(repos))),('komi_exact_package_matches',str(len(matched)))])
        loader.db.commit()
        return len(repos)
    run('Komi Store cached catalog (exact repository matches only)',komi)

def staged(path):
    seed=[];andro=[];dest=seed
    for line in path.read_text(encoding='utf-8-sig').splitlines():
        if line.startswith('package_name'):continue
        if line=='#ANDROCATSET':dest=andro;continue
        if not line.strip():continue
        parts=re.split(r'\t| {2,}',line.strip())
        if len(parts)!=(2 if dest is seed else 3):raise ValueError(f'malformed staged row: {line[:100]}')
        dest.append(parts)
    if len(seed)!=18940 or len(andro)!=4995:raise ValueError('unexpected staged counts')
    return seed,andro

def copy_seed(loader,path):
    uri=path.resolve().as_uri()+'?mode=ro'; src=sqlite3.connect(uri,uri=True)
    try:
        # The supplied starter includes only sources 1 and 3. Preserve provenance.
        for sid in (1,3):
            rows=src.execute('SELECT a.package_name,c.key,f.class_name FROM apps a JOIN categories c USING(category_id) LEFT JOIN fine_classes f USING(package_name) WHERE a.source_id=?',(sid,))
            loader.add(rows,sid)
    finally:src.close()

def build(args):
    out=args.output.resolve();out.parent.mkdir(parents=True,exist_ok=True)
    if out.exists() and not args.replace:raise SystemExit('Output already exists; choose another path or use --replace')
    temp=out.with_name(out.name+'.building');
    if temp.exists():raise SystemExit('Stale temporary database: '+str(temp))
    args.cache_dir.mkdir(parents=True,exist_ok=True)
    db=sqlite3.connect(temp); errors=[]; successes=[]
    try:
        schema(db);loader=Loader(db)
        def run(label,fn):
            try:
                n=fn()
                if n is not None and n<=0:raise ValueError('no usable records')
                successes.append(label)
            except Exception as exc:
                errors.append(f'{label}: {exc}');print('FAILED',errors[-1],flush=True)
                if not args.allow_partial:raise
        if args.staging_export:
            a,b=staged(args.staging_export);loader.add(a,1);loader.add(b,3);successes.extend(['heysupratim','AndroCatSet'])
        elif args.seed_db:
            copy_seed(loader,args.seed_db);successes.append('verified starter DB')
        else:
            run('heysupratim',lambda:loader.add(seed_json(download(SEED_URL,args.cache_dir)),1))
            run('AndroCatSet',lambda:loader.add(andro_csv(download(ANDRO_URL,args.cache_dir)),3))
        if not args.seed_only:
            for i in range(1,4):
                name=f'Part{i}.csv.tar.gz'
                # Independently reject truncated archives inside their transaction.
                minimum=650000 if i<3 else 600000
                run(name,lambda name=name,minimum=minimum:loader.add(play_tar(download(PLAY_BASE+name,args.cache_dir)),2,min_rows=minimum-100000,min_valid_rows=minimum,input_name=name))
            # The ID-only dump cannot improve classification; do not download it.
            for sid,name in [(4,'store_apps_metrics.tsv.xz'),(6,'live_store_apps.tsv.xz')]:
                run(name,lambda sid=sid,name=name:loader.add(appgoblin(download(GOBLIN_BASE+name,args.cache_dir)),sid))
        for path in args.local_appgoblin:run(str(path),lambda path=path:loader.add(appgoblin(path),7))
        if args.foss:add_foss(loader,args.cache_dir,run)
        n=db.execute('SELECT count(*) FROM apps').fetchone()[0]
        if n==0:raise ValueError('No classified apps; refusing empty database')
        db.execute('DELETE FROM sources WHERE accepted_rows=0')
        db.execute('DELETE FROM categories WHERE category_id NOT IN (SELECT category_id FROM apps)')
        db.executemany('INSERT INTO metadata VALUES(?,?)',[('build_scope','starter only' if args.seed_only else 'merged public snapshots'),('completed_inputs',json.dumps(successes)),('input_warnings',json.dumps(errors)),('unique_packages',str(n)),('unknown_packages','0'),('uncategorized_input_rows',json.dumps(loader.uncategorized,sort_keys=True)),('valid_input_rows',json.dumps(loader.input_rows,sort_keys=True)),('input_details',json.dumps(loader.inputs,sort_keys=True)),('invalid_input_rows',json.dumps(loader.invalid,sort_keys=True))]);db.commit()
        if db.execute("SELECT 1 FROM categories WHERE key='unknown'").fetchone():raise ValueError('Unclassified rows in final catalog')
        if db.execute('PRAGMA foreign_key_check').fetchone():raise ValueError('foreign key check failed')
        db.execute('VACUUM'); assert db.execute('PRAGMA integrity_check').fetchone()==('ok',)
        result={'packages':n,'categories':db.execute('SELECT count(*) FROM categories').fetchone()[0],'fine_classes':db.execute('SELECT count(*) FROM fine_classes').fetchone()[0],'warnings':errors}
    except BaseException:
        db.close();temp.unlink(missing_ok=True);raise
    db.close();temp.replace(out)
    result.update(bytes=out.stat().st_size,sha256=file_sha256(out));print(json.dumps(result,ensure_ascii=False,indent=2));return result

def file_sha256(path):
    h=hashlib.sha256()
    with path.open('rb') as f:
        for chunk in iter(lambda:f.read(1024*1024),b''):h.update(chunk)
    return h.hexdigest()

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--output',type=Path,default=Path('dp_app_categories.sqlite'));p.add_argument('--cache-dir',type=Path,default=Path('dp_app_sources'));p.add_argument('--seed-db',type=Path);p.add_argument('--seed-only',action='store_true');p.add_argument('--local-appgoblin',type=Path,action='append',default=[]);p.add_argument('--foss',action='store_true');p.add_argument('--allow-partial',action='store_true');p.add_argument('--replace',action='store_true');p.add_argument('--staging-export',type=Path,help=argparse.SUPPRESS);a=p.parse_args();build(a)
if __name__=='__main__':main()
