#!/usr/bin/env python3
"""Offline regressions for the Izzy source failover and real JAR signatures."""
import hashlib
import io
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import urllib.error
import zipfile

import build_app_categories as cat


def index_bytes(count=3, duplicate=False):
    data={"apps":[{"packageName":f"org.example.p{i if not duplicate else 0}",
                   "categories":["Tools"]} for i in range(count)]}
    output=io.BytesIO()
    with zipfile.ZipFile(output,"w") as archive:
        archive.writestr(zipfile.ZipInfo("index-v1.json"),json.dumps(data))
    return output.getvalue()


class IzzyFallbackTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.cache=Path(self.temp.name)
        self.addCleanup(patch.stopall)
        self.sig=patch.object(cat,"verify_izzy_signature").start()
        patch.object(cat.time,"sleep").start()

    def request(self, replies):
        def open_url(request, timeout):
            response=replies[request.full_url]
            if isinstance(response,Exception):raise response
            return io.BytesIO(response)
        return patch.object(cat.urllib.request,"urlopen",side_effect=open_url)

    def test_primary_refusal_uses_complete_mirror(self):
        raw=index_bytes()
        with self.request({cat.IZZY_URL:urllib.error.URLError("refused"),
                           cat.IZZY_MIRROR_URL:raw}) as req:
            rows,url,digest,rejected=cat.izzy_index(self.cache,3)
        self.assertEqual(4,req.call_count)
        self.assertEqual(3,len(rows))
        self.assertEqual(cat.IZZY_MIRROR_URL,url)
        self.assertEqual(hashlib.sha256(raw).hexdigest(),digest)
        self.assertEqual(1,len(rejected))
        self.assertFalse(cat.download_cache_path(cat.IZZY_URL,self.cache).exists())
        self.assertEqual(raw,cat.download_cache_path(url,self.cache).read_bytes())

    def test_valid_cached_mirror_prevents_network_calls(self):
        path=cat.download_cache_path(cat.IZZY_MIRROR_URL,self.cache)
        path.write_bytes(index_bytes())
        with patch.object(cat.urllib.request,"urlopen") as req:
            self.assertEqual(cat.IZZY_MIRROR_URL,cat.izzy_index(self.cache,3)[1])
            req.assert_not_called()
        self.sig.assert_called_once_with(path)

    def test_bad_cache_is_replaced_only_after_validation(self):
        path=cat.download_cache_path(cat.IZZY_URL,self.cache)
        path.write_bytes(b"corrupt")
        with self.request({cat.IZZY_URL:index_bytes()}):
            self.assertEqual(cat.IZZY_URL,cat.izzy_index(self.cache,3)[1])
        self.assertEqual(index_bytes(),path.read_bytes())
        self.assertEqual(2,self.sig.call_count)
        self.assertFalse(path.with_suffix(path.suffix+".part").exists())

    def test_incomplete_duplicate_ids_fall_back_without_caching(self):
        with self.request({cat.IZZY_URL:index_bytes(100,duplicate=True),
                           cat.IZZY_MIRROR_URL:index_bytes()}):
            self.assertEqual(cat.IZZY_MIRROR_URL,cat.izzy_index(self.cache,3)[1])
        self.assertFalse(cat.download_cache_path(cat.IZZY_URL,self.cache).exists())

    def test_primary_and_mirror_fail_closed(self):
        with self.request({url:urllib.error.URLError("offline") for url in cat.IZZY_URLS}):
            with self.assertRaisesRegex(ValueError,"No verified complete"):
                cat.izzy_index(self.cache,3)
        self.assertEqual([],list(self.cache.iterdir()))

    def test_bad_signature_cannot_be_cached_or_used(self):
        self.sig.side_effect=ValueError("bad signature")
        with self.request({url:index_bytes() for url in cat.IZZY_URLS}):
            with self.assertRaisesRegex(ValueError,"bad signature"):
                cat.izzy_index(self.cache,3)
        self.assertEqual([],list(self.cache.iterdir()))

    def test_download_size_limit_preserves_old_file_on_failure(self):
        path=cat.download_cache_path(cat.IZZY_URL,self.cache)
        path.write_bytes(b"invalid")
        with self.request({cat.IZZY_URL:b"x"*20}):
            with self.assertRaisesRegex(ValueError,"oversized download"):
                cat.download(cat.IZZY_URL,self.cache,lambda _:None,max_bytes=5)
        self.assertEqual(b"invalid",path.read_bytes())
        self.assertFalse(path.with_suffix(path.suffix+".part").exists())

    def test_metadata_requires_known_endpoint_signer_and_digest(self):
        meta={"izzy_index_url":cat.IZZY_MIRROR_URL,
              "izzy_index_sha256":"a"*64,"izzy_index_signer_sha256":cat.IZZY_SIGNER_SHA256}
        cat.validate_izzy_metadata(meta)
        for key in meta:
            with self.assertRaises(ValueError):
                cat.validate_izzy_metadata({**meta,key:"bad"})


class JarSignatureTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp=tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.temp.cleanup)
        cls.root=Path(cls.temp.name)
        cls.jar=cls.root/"signed.jar"
        cls.jar.write_bytes(index_bytes())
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
        run("keytool","-exportcert","-alias","fixture","-keystore",str(store),
            "-storepass","fixturepass","-file",str(cert))
        cls.pin=hashlib.sha256(cert.read_bytes()).hexdigest()

    def verify(self,path,pin):
        with patch.object(cat,"IZZY_SIGNER_SHA256",pin):
            cat.verify_izzy_signature(path)

    def test_correct_signed_entry(self):
        self.verify(self.jar,self.pin)

    def test_unsigned_and_wrong_pin_rejected(self):
        for path,pin in ((self.unsigned,self.pin),(self.jar,"0"*64)):
            with self.assertRaisesRegex(ValueError,"signature verification failed"):
                self.verify(path,pin)

    def test_tampered_signed_entry_rejected(self):
        modified=self.root/"tampered.jar"
        with zipfile.ZipFile(self.jar) as original,zipfile.ZipFile(modified,"w") as replacement:
            for info in original.infolist():
                replacement.writestr(info, b"tampered" if info.filename=="index-v1.json" else original.read(info))
        with self.assertRaisesRegex(ValueError,"signature verification failed"):
            self.verify(modified,self.pin)

    def test_duplicate_entry_rejected(self):
        modified=self.root/"duplicate.jar"
        shutil.copyfile(self.jar,modified)
        import warnings
        with warnings.catch_warnings(),zipfile.ZipFile(modified,"a") as archive:
            warnings.simplefilter("ignore",UserWarning)
            archive.writestr("index-v1.json",b"duplicate")
        with self.assertRaisesRegex(ValueError,"signature verification failed"):
            self.verify(modified,self.pin)


if __name__=="__main__":
    unittest.main()
