#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Real loopback HTTP upstream and TLS bridge tests, no Docker or external traffic."""
import http.client
import http.server
import json
import pathlib
import ssl
import subprocess
import tempfile
import threading
import unittest

from tls_bridge import handler_for, MAX_RESPONSE, MAX_REQUEST

class Upstream(http.server.BaseHTTPRequestHandler):
    def log_message(self, *_args):
        pass

    def do_POST(self):
        data = self.rfile.read(int(self.headers["Content-Length"]))
        if data == b"oversize":
            payload = b"x" * (MAX_RESPONSE + 1)
        else:
            payload = json.dumps({
                "path": self.path,
                "body": data.decode("utf-8"),
                "ip": self.headers.get("X-Real-IP"),
                "encoding": self.headers.get("Accept-Encoding"),
            }).encode()
        self.send_response(429 if data == b"limited" else 200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

class BridgeTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.work = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.work.cleanup)
        root = pathlib.Path(cls.work.name)
        cls.cert, key = root / "cert.pem", root / "key.pem"
        subprocess.run(["openssl", "req", "-x509", "-newkey", "ec",
                        "-pkeyopt", "ec_paramgen_curve:prime256v1", "-nodes",
                        "-days", "2", "-subj", "/CN=localhost",
                        "-addext", "subjectAltName=IP:127.0.0.1",
                        "-keyout", str(key), "-out", str(cls.cert)],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        cls.upstream = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Upstream)
        cls.start(cls.upstream)
        cls.bridge = http.server.ThreadingHTTPServer(
            ("127.0.0.1", 0), handler_for("127.0.0.1", cls.upstream.server_port))
        ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ctx.minimum_version = ssl.TLSVersion.TLSv1_2
        ctx.load_cert_chain(cls.cert, key)
        cls.bridge.socket = ctx.wrap_socket(cls.bridge.socket, server_side=True)
        cls.start(cls.bridge)

    @classmethod
    def start(cls, server):
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        def stop():
            server.shutdown()
            server.server_close()
            thread.join(timeout=3)
        cls.addClassCleanup(stop)

    def call(self, body=b"q=dp", path="/search", content_type="application/x-www-form-urlencoded"):
        ctx = ssl.create_default_context(cafile=str(self.cert))
        with_connection = http.client.HTTPSConnection("127.0.0.1", self.bridge.server_port,
                                                        timeout=4, context=ctx)
        try:
            with_connection.request("POST", path, body=body, headers={"Content-Type": content_type})
            response = with_connection.getresponse()
            return response.status, response.read()
        finally:
            with_connection.close()

    def test_exact_form_and_forwarded_headers(self):
        body = b"q=%D1%80%D1%83&format=json&pageno=2"
        status, data = self.call(body)
        self.assertEqual(200, status)
        self.assertEqual({"path": "/search", "body": body.decode(), "ip": "127.0.0.1",
                          "encoding": "identity"}, json.loads(data))

    def test_default_trust_rejects_certificate(self):
        connection = http.client.HTTPSConnection("127.0.0.1", self.bridge.server_port, timeout=4)
        try:
            with self.assertRaises(ssl.SSLCertVerificationError):
                connection.request("POST", "/search", body=b"q=dp")
        finally:
            connection.close()

    def test_rejects_invalid_input(self):
        self.assertEqual(404, self.call(path="/other")[0])
        self.assertEqual(400, self.call(body=b"")[0])
        self.assertEqual(400, self.call(body=b"x" * (MAX_REQUEST + 1))[0])
        self.assertEqual(415, self.call(content_type="text/plain")[0])

    def test_preserves_error_and_bounds_response(self):
        self.assertEqual(429, self.call(body=b"limited")[0])
        self.assertEqual(502, self.call(body=b"oversize")[0])

if __name__ == "__main__":
    unittest.main(verbosity=2)
