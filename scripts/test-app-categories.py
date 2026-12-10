#!/usr/bin/env python3
import csv, io, sqlite3, tarfile, tempfile, pathlib, unittest
from build_app_categories import Loader,schema,fdroid_category,fdroid_rows,github_repo,play_tar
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
if __name__=='__main__':unittest.main()
