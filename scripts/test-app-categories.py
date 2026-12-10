#!/usr/bin/env python3
import sqlite3, tempfile, pathlib, unittest
from build_app_categories import Loader,schema,fdroid_category,fdroid_rows,github_repo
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
    def test_no_false_category(self):
        self.assertIsNone(fdroid_category({'categories':['Unknown']}))
if __name__=='__main__':unittest.main()
