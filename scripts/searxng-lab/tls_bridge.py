#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Test-only TLS bridge, loopback listener and fixed SearXNG container destination."""
import argparse
import http.client
import http.server
import ipaddress
import pathlib
import ssl

MAX_REQUEST = 8192
MAX_RESPONSE = 256 * 1024

def handler_for(upstream, upstream_port=8080):
    class Bridge(http.server.BaseHTTPRequestHandler):
        def log_message(self, *_args):
            pass

        def do_POST(self):
            self.connection.settimeout(6)
            if self.path != "/search":
                self.send_error(404)
                return
            try:
                size = int(self.headers.get("Content-Length", "0"))
            except ValueError:
                size = 0
            if not 0 < size <= MAX_REQUEST or self.headers.get("Transfer-Encoding"):
                self.send_error(400)
                return
            if self.headers.get_content_type() != "application/x-www-form-urlencoded":
                self.send_error(415)
                return
            connection = http.client.HTTPConnection(upstream, upstream_port, timeout=5)
            try:
                data = self.rfile.read(size)
                if len(data) != size:
                    self.send_error(400)
                    return
                connection.request("POST", "/search", body=data, headers={
                    "Content-Type": self.headers["Content-Type"],
                    "Accept": "application/json",
                    "Accept-Encoding": "identity",
                    "Cache-Control": "no-store",
                    "X-Forwarded-For": "127.0.0.1",
                    "X-Real-IP": "127.0.0.1",
                })
                response = connection.getresponse()
                payload = response.read(MAX_RESPONSE + 1)
                if len(payload) > MAX_RESPONSE:
                    self.send_error(502)
                    return
                self.send_response(response.status)
                for name in ("Content-Type", "Content-Encoding"):
                    value = response.getheader(name)
                    if value:
                        self.send_header(name, value)
                self.send_header("Content-Length", str(len(payload)))
                self.end_headers()
                self.wfile.write(payload)
            except (OSError, http.client.HTTPException):
                self.send_error(502)
            finally:
                connection.close()
    return Bridge

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--upstream", required=True)
    parser.add_argument("--cert", required=True)
    parser.add_argument("--key", required=True)
    parser.add_argument("--port-file", type=pathlib.Path, required=True)
    args = parser.parse_args()
    address = ipaddress.IPv4Address(args.upstream)
    if not address.is_private or address.is_loopback or address.is_unspecified:
        parser.error("Expected isolated Docker bridge IPv4 address")
    with http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler_for(str(address))) as server:
        context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        context.minimum_version = ssl.TLSVersion.TLSv1_2
        context.load_cert_chain(args.cert, args.key)
        server.socket = context.wrap_socket(server.socket, server_side=True)
        args.port_file.write_text(str(server.server_port), encoding="ascii")
        server.serve_forever()

if __name__ == "__main__":
    main()
