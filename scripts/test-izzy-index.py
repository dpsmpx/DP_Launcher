#!/usr/bin/env python3
"""Offline regressions for the Izzy source failover and real JAR signatures."""
import hashlib
import io
import json
from pathlib import Path
import shutil
import sqlite3
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import urllib.error
import zipfile

import build_app_categories as cat


def index_bytes(count=3,timestamp=1234):
    return json.dumps({"repo":{"timestamp":timestamp},"packages":{
        f"org.example.p{i}":{"metadata":{"categories":["Tools"],
                                        "sourceCode":"https://github.com/example/project"}}
        for i in range(count)}}).encode()


def entry_bytes(raw,descriptor=None,timestamp=1234):
    index={"name":"/index-v2.json","sha256":hashlib.sha256(raw).hexdigest(),
           "size":len(raw),"numPackages":len(json.loads(raw)["packages"])}
    index.update(descriptor or {})
    output=io.BytesIO()
    with zipfile.ZipFile(output,"w") as archive:
        archive.writestr("entry.json",json.dumps({"timestamp":timestamp,"version":20002,"index":index}))
    return output.getvalue()


PRIMARY,MIRROR=cat.IZZY_BASES


class IzzyFallbackTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.cache=Path(self.temp.name)
        self.addCleanup(patch.stopall)
        self.sig=patch.object(cat,"verify_izzy_signature").start()
        patch.object(cat.time,"sleep").start()
        self.raw=index_bytes()
        self.entry=entry_bytes(self.raw)

    def request(self,replies):
        def open_url(request,timeout):
            response=replies[request.full_url]
            if isinstance(response,list):response=response.pop(0)
            if isinstance(response,Exception):raise response
            return io.BytesIO(response)
        return patch.object(cat.urllib.request,"urlopen",side_effect=open_url)

    def replies(self,base,raw=None,entry=None):
        raw=self.raw if raw is None else raw
        return {base+"/entry.jar":entry_bytes(raw) if entry is None else entry,
                base+"/index-v2.json":raw}

    def bundle(self,base,entry=None,raw=None,extra=None):
        path=cat.izzy_cache_path(base,self.cache)
        with zipfile.ZipFile(path,"w") as archive:
            archive.writestr("entry.jar",self.entry if entry is None else entry)
            archive.writestr("index-v2.json",self.raw if raw is None else raw)
            if extra:archive.writestr(extra,b"unexpected")
        return path

    def test_primary_refusal_uses_complete_mirror(self):
        with self.request({PRIMARY+"/entry.jar":urllib.error.URLError("refused"),
                           **self.replies(MIRROR)}) as req:
            rows,meta,rejected=cat.izzy_index(self.cache,3)
        self.assertEqual(5,req.call_count)
        self.assertEqual(3,len(rows))
        self.assertEqual("https://github.com/example/project",rows[0]["sourceCode"])
        self.assertEqual(MIRROR+"/index-v2.json",meta["izzy_index_url"])
        self.assertEqual(hashlib.sha256(self.raw).hexdigest(),meta["izzy_index_sha256"])
        self.assertEqual(hashlib.sha256(self.entry).hexdigest(),meta["izzy_entry_sha256"])
        cat.validate_izzy_metadata(meta)
        self.assertEqual(1,len(rejected))
        self.assertFalse(cat.izzy_cache_path(PRIMARY,self.cache).exists())
        self.assertTrue(cat.izzy_cache_path(MIRROR,self.cache).is_file())

    def test_valid_cached_mirror_prevents_network_calls(self):
        self.bundle(MIRROR)
        with patch.object(cat.urllib.request,"urlopen") as req:
            self.assertEqual(MIRROR+"/index-v2.json",cat.izzy_index(self.cache,3)[1]["izzy_index_url"])
            req.assert_not_called()
        self.assertEqual(1,self.sig.call_count)

    def test_bad_cache_is_replaced_only_after_validation(self):
        old=cat.izzy_cache_path(PRIMARY,self.cache)
        old.write_bytes(b"corrupt")
        with self.request(self.replies(PRIMARY)):
            self.assertEqual(PRIMARY+"/index-v2.json",cat.izzy_index(self.cache,3)[1]["izzy_index_url"])
        with zipfile.ZipFile(old) as archive:
            self.assertEqual(self.raw,archive.read("index-v2.json"))
        self.assertEqual([old],list(self.cache.iterdir()))

    def test_incomplete_index_falls_back_without_caching(self):
        with self.request({**self.replies(PRIMARY,index_bytes(2)),**self.replies(MIRROR)}):
            self.assertEqual(MIRROR+"/index-v2.json",cat.izzy_index(self.cache,3)[1]["izzy_index_url"])
        self.assertFalse(cat.izzy_cache_path(PRIMARY,self.cache).exists())

    def test_primary_and_mirror_fail_closed(self):
        with self.request({base+"/entry.jar":urllib.error.URLError("offline") for base in cat.IZZY_BASES}):
            with self.assertRaisesRegex(ValueError,"No verified complete"):
                cat.izzy_index(self.cache,3)
        self.assertEqual([],list(self.cache.iterdir()))

    def test_bad_signature_cannot_be_cached_or_used(self):
        self.sig.side_effect=ValueError("bad signature")
        with self.request({**self.replies(PRIMARY),**self.replies(MIRROR)}):
            with self.assertRaisesRegex(ValueError,"bad signature"):
                cat.izzy_index(self.cache,3)
        self.assertEqual([],list(self.cache.iterdir()))

    def test_download_size_limit_preserves_old_file_on_failure(self):
        url=PRIMARY+"/entry.jar"
        path=cat.download_cache_path(url,self.cache)
        path.write_bytes(b"invalid")
        with self.request({url:b"x"*20}):
            with self.assertRaisesRegex(ValueError,"oversized download"):
                cat.download(url,self.cache,lambda _:None,max_bytes=5)
        self.assertEqual(b"invalid",path.read_bytes())
        self.assertFalse(path.with_suffix(path.suffix+".part").exists())

    def test_metadata_requires_known_matching_endpoints_signer_and_digests(self):
        with self.request(self.replies(PRIMARY)):
            meta=cat.izzy_index(self.cache,3)[1]
        cat.validate_izzy_metadata(meta)
        for key in meta:
            with self.subTest(key=key),self.assertRaises(ValueError):
                cat.validate_izzy_metadata({**meta,key:"bad"})
        with self.assertRaises(ValueError):
            cat.validate_izzy_metadata({**meta,"izzy_entry_url":MIRROR+"/entry.jar"})

    def test_signed_descriptor_rejects_malformed_path_hash_size_count_timestamp(self):
        cases=[({"name":"https://other.invalid/index-v2.json"},1234),
               ({"name":"../index-v2.json"},1234),
               ({"sha256":"X"*64},1234),({"size":True},1234),
               ({"size":cat.IZZY_MAX_BYTES+1},1234),({"numPackages":0},1234),
               ({},True),({},0)]
        path=self.cache/"entry.jar"
        for descriptor,timestamp in cases:
            with self.subTest(descriptor=descriptor,timestamp=timestamp):
                path.write_bytes(entry_bytes(self.raw,descriptor,timestamp))
                with self.assertRaisesRegex(ValueError,"invalid signed index descriptor"):
                    cat.izzy_manifest(path)

    def test_signed_descriptor_rejects_duplicate_json_key(self):
        path=self.cache/"entry.jar"
        with zipfile.ZipFile(path,"w") as archive:
            archive.writestr("entry.json",'{"timestamp":1,"timestamp":2}')
        with self.assertRaisesRegex(ValueError,"duplicate JSON key"):
            cat.izzy_manifest(path)

    def test_v2_hash_and_size_must_match_before_parse(self):
        path=self.cache/"index-v2.json"
        desc={"size":len(self.raw),"sha256":hashlib.sha256(self.raw).hexdigest(),"numPackages":3}
        for raw in (b"!"*len(self.raw),self.raw+b" "):
            path.write_bytes(raw)
            with self.assertRaisesRegex(cat.IzzySnapshotMismatch,"SHA-256"):
                cat.izzy_rows(path,(desc,1234),3)

    def test_repo_timestamp_and_package_count_must_match_manifest(self):
        path=self.cache/"index-v2.json"
        path.write_bytes(self.raw)
        desc={"size":len(self.raw),"sha256":hashlib.sha256(self.raw).hexdigest(),"numPackages":3}
        for descriptor,timestamp in ((desc,4321),({**desc,"numPackages":4},1234)):
            with self.assertRaisesRegex(ValueError,"package count or repo timestamp"):
                cat.izzy_rows(path,(descriptor,timestamp),3)

    def test_duplicate_package_keys_rejected_even_when_hash_matches(self):
        raw=b'{"repo":{"timestamp":1234},"packages":{"org.example.p":{},"org.example.p":{}}}'
        path=self.cache/"index-v2.json"
        path.write_bytes(raw)
        desc={"size":len(raw),"sha256":hashlib.sha256(raw).hexdigest(),"numPackages":1}
        with self.assertRaisesRegex(ValueError,"duplicate JSON key"):
            cat.izzy_rows(path,(desc,1234),1)

    def test_mixed_cached_pair_rejected_and_old_cache_preserved(self):
        path=self.bundle(PRIMARY,raw=index_bytes(timestamp=9999))
        old=path.read_bytes()
        with self.request({base+"/entry.jar":urllib.error.URLError("offline") for base in cat.IZZY_BASES}):
            with self.assertRaisesRegex(ValueError,"No verified complete"):
                cat.izzy_index(self.cache,3)
        self.assertEqual(old,path.read_bytes())
        self.assertEqual([path],list(self.cache.iterdir()))

    def test_unexpected_bundle_member_fails_without_extraction(self):
        self.bundle(PRIMARY,extra="../unexpected")
        self.bundle(MIRROR)
        with patch.object(cat.urllib.request,"urlopen") as req:
            _,meta,rejected=cat.izzy_index(self.cache,3)
            req.assert_not_called()
        self.assertIn("invalid cached Izzy bundle members",rejected[0])
        self.assertEqual(MIRROR+"/index-v2.json",meta["izzy_index_url"])
        self.assertEqual(2,len(list(self.cache.iterdir())))

    def test_mirror_rollover_refreshes_complete_pair_once(self):
        newer=index_bytes(count=4,timestamp=4567)
        with self.request({PRIMARY+"/entry.jar":[self.entry,entry_bytes(newer,timestamp=4567)],
                           PRIMARY+"/index-v2.json":[newer]*4}) as req:
            rows,meta,_=cat.izzy_index(self.cache,3)
        self.assertEqual(6,req.call_count)
        self.assertEqual(4,len(rows))
        self.assertEqual("4567",meta["izzy_index_timestamp"])
        with zipfile.ZipFile(cat.izzy_cache_path(PRIMARY,self.cache)) as archive:
            self.assertEqual(newer,archive.read("index-v2.json"))

    def test_foss_loader_records_verified_provenance_and_only_category_facts(self):
        raw=index_bytes(count=100)
        with sqlite3.connect(":memory:") as db:
            cat.schema(db)
            loader=cat.Loader(db)
            fdroid=[{"packageName":f"org.fdroid.p{i}","categories":["Tools"]} for i in range(1000)]
            with self.request(self.replies(PRIMARY,raw)),patch.object(cat,"fdroid_apps",return_value=fdroid),patch.object(cat,"komi_repos",return_value={"example/project"}):
                # Leave the actual verified v2 download and loader path intact.
                original=cat.download
                with patch.object(cat,"download",side_effect=lambda url,*a,**kw: original(url,*a,**kw) if url.startswith(PRIMARY) else self.cache/"unused"):
                    cat.add_foss(loader,self.cache,lambda name,fn:fn())
            meta=dict(db.execute("SELECT key,value FROM metadata"))
            cat.validate_izzy_metadata(meta)
            self.assertEqual("100",meta["komi_exact_package_matches"])
            self.assertEqual(100,db.execute("SELECT accepted_rows FROM sources WHERE source_id=8").fetchone()[0])
            self.assertEqual(100,db.execute("SELECT count(*) FROM apps WHERE source_id=8").fetchone()[0])

    def test_interrupted_pair_never_publishes_entry_alone(self):
        with self.request({PRIMARY+"/entry.jar":self.entry,
                           PRIMARY+"/index-v2.json":urllib.error.URLError("interrupted"),
                           MIRROR+"/entry.jar":urllib.error.URLError("offline")}):
            with self.assertRaisesRegex(ValueError,"No verified complete"):
                cat.izzy_index(self.cache,3)
        self.assertEqual([],list(self.cache.iterdir()))

class JarSignatureTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp=tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.temp.cleanup)
        cls.root=Path(cls.temp.name)
        cls.jar=cls.root/"signed.jar"
        cls.raw=index_bytes()
        cls.jar.write_bytes(entry_bytes(cls.raw))
        cls.unsigned=cls.root/"unsigned.jar"
        shutil.copyfile(cls.jar,cls.unsigned)
        store=cls.root/"fixture.p12"
        cert=cls.root/"signer.der"
        def run(*args):
            subprocess.run(args,capture_output=True,check=True,timeout=60)
        run("keytool","-genkeypair","-alias","fixture","-keyalg","RSA","-keysize","2048",
            "-validity","10","-dname","CN=Fixture","-storetype","PKCS12",
            "-keystore",str(store),"-storepass","fixturepass","-keypass","fixturepass")
        signer=[shutil.which("jarsigner")] if shutil.which("jarsigner") else [
            "java","-m","jdk.jartool/sun.security.tools.jarsigner.Main"]
        run(*signer,"-keystore",str(store),"-storepass","fixturepass",str(cls.jar),"fixture")
        cls.legacy=cls.root/"legacy.jar"
        shutil.copyfile(cls.unsigned,cls.legacy)
        run(*signer,"-keystore",str(store),"-storepass","fixturepass",
            "-sigalg","SHA1withRSA","-digestalg","SHA1",str(cls.legacy),"fixture")
        run("keytool","-exportcert","-alias","fixture","-keystore",str(store),
            "-storepass","fixturepass","-file",str(cert))
        cls.pin=hashlib.sha256(cert.read_bytes()).hexdigest()

    def verify(self,path,pin):
        with patch.object(cat,"IZZY_SIGNER_SHA256",pin):
            cat.verify_izzy_signature(path)

    def test_correct_signed_entry(self):
        self.verify(self.jar,self.pin)

    def test_complete_real_signed_v2_chain(self):
        with tempfile.TemporaryDirectory() as temp:
            path=Path(temp)/"index-v2.json"
            path.write_bytes(self.raw)
            with patch.object(cat,"IZZY_SIGNER_SHA256",self.pin):
                manifest=cat.izzy_manifest(self.jar)
                self.assertEqual(3,len(cat.izzy_rows(path,manifest,3)))
                path.write_bytes(self.raw+b" ")
                with self.assertRaises(cat.IzzySnapshotMismatch):
                    cat.izzy_rows(path,manifest,3)

    def test_legacy_sha1_signature_rejected_without_security_override(self):
        with self.assertRaisesRegex(ValueError,"signature verification failed"):
            self.verify(self.legacy,self.pin)

    def test_unsigned_and_wrong_pin_rejected(self):
        for path,pin in ((self.unsigned,self.pin),(self.jar,"0"*64)):
            with self.assertRaisesRegex(ValueError,"signature verification failed"):
                self.verify(path,pin)

    def test_tampered_signed_entry_rejected(self):
        modified=self.root/"tampered.jar"
        with zipfile.ZipFile(self.jar) as original,zipfile.ZipFile(modified,"w") as replacement:
            for info in original.infolist():
                replacement.writestr(info, b"tampered" if info.filename=="entry.json" else original.read(info))
        with self.assertRaisesRegex(ValueError,"signature verification failed"):
            self.verify(modified,self.pin)

    def test_duplicate_entry_rejected(self):
        modified=self.root/"duplicate.jar"
        shutil.copyfile(self.jar,modified)
        import warnings
        with warnings.catch_warnings(),zipfile.ZipFile(modified,"a") as archive:
            warnings.simplefilter("ignore",UserWarning)
            archive.writestr("entry.json",b"duplicate")
        with self.assertRaisesRegex(ValueError,"signature verification failed"):
            self.verify(modified,self.pin)


if __name__=="__main__":
    unittest.main()
