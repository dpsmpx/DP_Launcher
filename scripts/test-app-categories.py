#!/usr/bin/env python3
import csv, io, sqlite3, tarfile, tempfile, pathlib, unittest
from build_app_categories import Loader,schema,fdroid_category,fdroid_rows,github_repo,play_tar,category,normalized_category,appgoblin
class CategoriesTest(unittest.TestCase):
    def test_normalization_and_precedence(self):
        db=sqlite3.connect(':memory:')
        schema(db)
        loader=Loader(db)
        self.assertEqual(loader.add([('org.example.app','Tools'),('invalid','Tools')],1),1)
        self.assertEqual(loader.add(fdroid_rows([{'packageName':'org.example.app','categories':['Games']}]),9),1)
        self.assertEqual(db.execute('SELECT key FROM apps JOIN categories USING(category_id)').fetchone(),('games',))
        self.assertEqual(db.execute('SELECT count(*) FROM apps').fetchone(),(1,))
        self.assertIsNone(fdroid_category({'categories':['Unrecognized']}))
        self.assertEqual(github_repo('https://github.com/Example/Repo.git'),'example/repo')
        self.assertIsNone(github_repo('https://github.com.evil.example/Example/Repo'))
    def test_unknown_is_never_inserted_or_allowed_to_override_known(self):
        db=sqlite3.connect(':memory:');schema(db);loader=Loader(db)
        loader.add([('org.example.known','Tools')],2)
        loader.add([('org.example.known',None),('org.example.unknown',None)],5)
        self.assertEqual(dict(db.execute('SELECT package_name,key FROM apps JOIN categories USING(category_id)')),
                         {'org.example.known':'tools'})
        self.assertEqual(loader.uncategorized[5],2)
        self.assertEqual(loader.input_rows[5],2)
        self.assertEqual(loader.counts[5],0)
        self.assertIsNone(db.execute("SELECT 1 FROM categories WHERE key='unknown'").fetchone())
        loader.add([('org.example.unknown','Games')],1)
        self.assertEqual(db.execute("SELECT key FROM apps JOIN categories USING(category_id) WHERE package_name='org.example.unknown'").fetchone(),('games',))
    def test_headerless_part_keeps_first_record(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'part.tar.gz'
            buf=io.StringIO();csv.writer(buf).writerow(['Name, Inc.','org.example.app','Tools']+['']*21)
            binary=buf.getvalue().encode()
            with tarfile.open(p,'w:gz') as archive:
                member=tarfile.TarInfo('part.csv');member.size=len(binary)
                archive.addfile(member,io.BytesIO(binary))
            self.assertEqual(list(play_tar(p)),[('org.example.app','Tools')])
    def test_archive_only_fills_gaps(self):
        db=sqlite3.connect(':memory:');schema(db);loader=Loader(db)
        loader.add([('org.example.active','Tools'),('org.example.uncat',None)],9)
        loader.add([('org.example.play','Education')],2)
        loader.add([('org.example.active','Games'),('org.example.uncat','Games'),
                    ('org.example.play','Games'),('org.example.archived','Tools'),
                    ('org.example.idonly',None)],10)
        loader.add([('org.example.archived','Education')],1)
        self.assertEqual(dict(db.execute('SELECT package_name,key FROM apps JOIN categories USING(category_id)')),
            {'org.example.active':'tools','org.example.uncat':'games','org.example.play':'education',
             'org.example.archived':'education'})
        self.assertEqual(db.execute("SELECT source_id FROM apps WHERE package_name='org.example.uncat'").fetchone(),(10,))
    def test_minimum_rows_rolls_back_whole_source(self):
        db=sqlite3.connect(':memory:');schema(db);loader=Loader(db)
        loader.add([('org.example.active','Tools')],9)
        with self.assertRaises(ValueError):
            loader.add([('org.example.archived','Games')],10,min_rows=2)
        self.assertEqual(db.execute('SELECT count(*) FROM apps').fetchone(),(1,))
        self.assertEqual(db.execute('SELECT accepted_rows FROM sources WHERE source_id=10').fetchone(),(0,))
        self.assertNotIn('games',loader.ids)
        self.assertEqual(loader.input_rows[10],0)
        self.assertEqual(loader.uncategorized[10],0)
        loader.add([('org.example.archived','Games')],10,min_rows=1)
        self.assertEqual(db.execute('PRAGMA foreign_key_check').fetchall(),[])
    def test_malformed_index_metadata(self):
        self.assertIsNone(fdroid_category({'categories':None}))
        self.assertIsNone(fdroid_category({'categories':'Games'}))
        self.assertEqual(fdroid_category({'categories':[None,42,'Games']}),'games')
        self.assertEqual(list(fdroid_rows([None,42,{'packageName':'org.example.app','categories':[]} ])),
                         [('org.example.app',None)])
        self.assertIsNone(github_repo('https://[broken'))
        self.assertIsNone(github_repo('https://user@github.com/owner/repo'))
        self.assertIsNone(github_repo('https://github.com/owner/..'))
    def test_no_false_category(self):
        self.assertIsNone(fdroid_category({'categories':['Unknown']}))
    def test_headerless_unknown_first_row_and_streaming_archive(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'part.tar.gz'
            buf=io.StringIO();writer=csv.writer(buf)
            writer.writerow(['First','org.example.unknown','Unknown']+['']*21)
            writer.writerow(['Second','org.example.tools','Tools']+['']*21)
            binary=buf.getvalue().encode()
            with tarfile.open(p,'w:gz') as archive:
                member=tarfile.TarInfo('part.csv');member.size=len(binary)
                archive.addfile(member,io.BytesIO(binary))
            self.assertEqual(list(play_tar(p)),[('org.example.unknown','Unknown'),('org.example.tools','Tools')])
    def test_multiple_or_missing_csv_members_are_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'part.tar.gz'
            for names in [('readme.txt',),('a.csv','b.csv')]:
                with tarfile.open(p,'w:gz') as archive:
                    for name in names:
                        data=b'App Id,Category\norg.example.tools,Tools\n'
                        member=tarfile.TarInfo(name);member.size=len(data)
                        archive.addfile(member,io.BytesIO(data))
                with self.assertRaises(ValueError):list(play_tar(p))
    def test_partition_gate_is_atomic_and_counts_all_valid_ids(self):
        db=sqlite3.connect(':memory:');schema(db);loader=Loader(db)
        rows=[('org.example.tools','Tools'),('org.example.unknown',None),('bad','Games')]
        with self.assertRaises(ValueError):loader.add(rows,2,min_valid_rows=3,input_name='part')
        self.assertEqual(db.execute('SELECT count(*) FROM apps').fetchone(),(0,))
        self.assertEqual(loader.inputs,{})
        self.assertEqual(loader.add(rows,2,min_rows=1,min_valid_rows=2,input_name='part'),1)
        self.assertEqual(loader.inputs['part'],{'source':2,'valid':2,'classified':1,'unknown':1,'invalid':1})
        with self.assertRaises(ValueError):loader.add(rows,2,input_name='part')
        self.assertEqual(loader.counts[2],1)
    def test_sorted_batches_preserve_first_category_for_equal_priority(self):
        db=sqlite3.connect(':memory:');schema(db);loader=Loader(db)
        loader.add([('org.example.z','Games'),('org.example.a','Tools'),('org.example.z','Education')],2)
        self.assertEqual(dict(db.execute('SELECT package_name,key FROM apps JOIN categories USING(category_id)')),
            {'org.example.a':'tools','org.example.z':'games'})
        self.assertEqual(loader.counts[2],3)
    def test_category_cache_is_bounded_and_unknown_is_rejected_by_schema(self):
        normalized_category.cache_clear()
        self.assertEqual(category('Tools'),'tools')
        self.assertEqual(category('Tools'),'tools')
        self.assertEqual(normalized_category.cache_info().hits,1)
        for i in range(500):self.assertIsNone(category('unknown-'+str(i)))
        self.assertLessEqual(normalized_category.cache_info().currsize,256)
        self.assertIsNone(category('x'*129))
        self.assertIsNone(category(['Tools']))
        db=sqlite3.connect(':memory:');schema(db)
        with self.assertRaises(sqlite3.IntegrityError):Loader(db).cid('unknown')
    def test_duplicate_appgoblin_columns_are_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'apps.tsv'
            p.write_text('store_id\tstore\tcategory\tCategory\norg.example.app\tandroid\tTools\tGames\n')
            with self.assertRaises(ValueError):list(appgoblin(p))
if __name__=='__main__':unittest.main()
