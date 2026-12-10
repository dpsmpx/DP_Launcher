#!/usr/bin/env python3
"""Verify the bundled database is genuinely compressed and matches its manifest."""
import hashlib, json, sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
    name='assets/dp_app_categories.sqlite'
    entry=apk.getinfo(name)
    manifest=json.loads(apk.read('assets/category_manifest.json'))
    assert entry.compress_type==zipfile.ZIP_DEFLATED,'Category database is not DEFLATE-compressed'
    assert 0<entry.compress_size<entry.file_size,'Database compression ineffective'
    assert manifest['schema']==1 and manifest['bytes']==entry.file_size and entry.file_size>1000000
    with apk.open(entry) as db:
        assert hashlib.file_digest(db,'sha256').hexdigest()==manifest['sha256']
    print(f'Category DB bytes: {entry.file_size}; compressed in APK: {entry.compress_size}; ratio: {entry.compress_size/entry.file_size:.3f}')
