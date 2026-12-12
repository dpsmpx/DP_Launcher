#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Isolated SearXNG upstream fixture and API contract checks; standard library only."""
import argparse
import http.server
import json
import time
import urllib.error
import urllib.parse
import urllib.request

LIMIT = 256 * 1024
BASE = "http://127.0.0.1:8080/search"
EN = "dp launcher fixture"
RU = "русский & Kotlin"

class Fixture(http.server.BaseHTTPRequestHandler):
    def log_message(self, *_args):
        pass

    def do_GET(self):
        path = urllib.parse.urlsplit(self.path)
        q = urllib.parse.parse_qs(path.query)
        category = path.path.strip("/")
        if category not in ("general", "news"):
            self.send_error(404)
            return
        if q.get("q") == ["dp error fixture"]:
            self.send_error(503)
            return
        page = q.get("page", ["1"])[0]
        if page not in ("1", "2", "3", "4", "5"):
            self.send_error(400)
            return
        query = q.get("q", [""])[0]
        lang = q.get("lang", [""])[0]
        hours = q.get("hours", ["any"])[0]
        safe = q.get("filter", ["none"])[0]
        rows = [] if query == "dp empty fixture" else [{
            "title": f"DP {category} page {page}",
            "url": f"https://example.test/{category}/{page}",
            "content": f"lang={lang} hours={hours} filter={safe} query={query}",
        }]
        body = json.dumps({"results": rows}, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *_args, **_kwargs):
        return None

def request(query, *, category="general", lang="en", safe=1, period=None, page=1):
    values = {"q": query, "format": "json", "categories": category,
              "language": lang, "safesearch": str(safe)}
    if period:
        values["time_range"] = period
    if page != 1:
        values["pageno"] = str(page)
    req = urllib.request.Request(BASE, data=urllib.parse.urlencode(values).encode(),
        headers={"Accept": "application/json", "Accept-Encoding": "identity",
                 "Cache-Control": "no-store",
                 "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8"})
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())
    with opener.open(req, timeout=6) as response:
        if response.status != 200 or response.headers.get_content_type() != "application/json":
            raise ValueError("Unexpected response status or media type")
        if response.headers.get("Content-Encoding", "identity").lower() != "identity":
            raise ValueError("Unexpected compression")
        payload = response.read(LIMIT + 1)
        if len(payload) > LIMIT:
            raise ValueError("Oversized response")
    root = json.loads(payload.decode("utf-8-sig"))
    if not isinstance(root, dict) or not isinstance(root.get("results"), list):
        raise ValueError("Missing results array")
    return root

def hit(root, category, page):
    url = f"https://example.test/{category}/{page}"
    rows = [r for r in root["results"] if isinstance(r, dict) and r.get("url") == url]
    if len(rows) != 1 or not isinstance(rows[0].get("title"), str):
        raise AssertionError(f"Expected exactly one fixture result for {category}/{page}")
    if root.get("unresponsive_engines"):
        raise AssertionError("Unexpected engine failures in successful request")
    return rows[0]

def check():
    # Bound startup polling; no automatic retry of the actual test cases.
    deadline = time.monotonic() + 60
    while True:
        try:
            hit(request(EN), "general", 1)
            break
        except (OSError, ValueError, AssertionError):
            if time.monotonic() >= deadline:
                raise RuntimeError("SearXNG did not become ready with the fixture") from None
            time.sleep(2)

    first = hit(request(EN), "general", 1)
    assert "query=dp launcher fixture" in first["content"]
    assert "filter=moderate" in first["content"]
    print("PASS general POST + default safe search", flush=True)

    second = hit(request(RU, lang="ru", page=2, safe=2, period="day"), "general", 2)
    for expected in ("lang=ru", "hours=24", "filter=strict", f"query={RU}"):
        assert expected in second["content"], f"Missing upstream parameter: {expected}"
    print("PASS UTF-8 + Russian + page 2 + day + strict", flush=True)

    news = hit(request(EN, category="news", safe=0, period="month"), "news", 1)
    assert "hours=720" in news["content"] and "filter=none" in news["content"]
    print("PASS news + month + safe search off", flush=True)

    empty = request("dp empty fixture")
    assert empty["results"] == [] and not empty.get("unresponsive_engines")
    print("PASS empty result", flush=True)

    failed = request("dp error fixture")
    assert failed["results"] == []
    assert isinstance(failed.get("unresponsive_engines"), list) and failed["unresponsive_engines"]
    print("PASS upstream failure metadata", flush=True)

def self_test():
    from threading import Thread
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Fixture)
    worker = Thread(target=server.serve_forever, daemon=True)
    worker.start()
    base = f"http://127.0.0.1:{server.server_port}"
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())
    try:
        values = {"q": RU, "page": "2", "lang": "ru", "hours": "24", "filter": "strict"}
        with opener.open(base + "/general?" + urllib.parse.urlencode(values), timeout=3) as response:
            result = json.load(response)["results"][0]
        assert result["url"] == "https://example.test/general/2"
        assert result["content"] == f"lang=ru hours=24 filter=strict query={RU}"
        with opener.open(base + "/news?q=dp+empty+fixture", timeout=3) as response:
            assert json.load(response)["results"] == []
        for path, code in (("/general?q=dp+error+fixture", 503), ("/general?page=6", 400), ("/other", 404)):
            try:
                opener.open(base + path, timeout=3)
                raise AssertionError("Expected HTTP failure")
            except urllib.error.HTTPError as error:
                assert error.code == code
                error.close()
        print("PASS isolated upstream fixture self-test", flush=True)
    finally:
        server.shutdown()
        server.server_close()
        worker.join(timeout=3)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("serve", "check", "self-test"))
    args = parser.parse_args()
    if args.mode == "serve":
        http.server.ThreadingHTTPServer(("0.0.0.0", 8765), Fixture).serve_forever()
    elif args.mode == "check":
        check()
    else:
        self_test()

if __name__ == "__main__":
    main()
