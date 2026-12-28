#!/usr/bin/env python3
"""Fetches what wanted.txt lists, one after the other, into the folder of this file. Run again, it goes on with what is missing.
For each line <key>.body and <key>.type (the content type, or "HTTP <code>" for an answer that was none), and fetched-at.txt."""
import pathlib, sys, time, urllib.error, urllib.request
here = pathlib.Path(__file__).resolve().parent
lines = [l.split("\t") for l in (here / "wanted.txt").read_text().splitlines() if l.strip()]
todo = [l for l in lines if not (here / (l[0] + ".type")).exists()]
last_archive = 0.0
failed = 0
with (here / "fetched-at.txt").open("a") as log:
    log.write("start " + time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()) + "\n")
for i, (key, method, url, headers, body) in enumerate(todo, 1):
    host = url.split("/")[2]
    if host.startswith("archive-api"):  # each weighs much: at least 70 s apart, as the app does it
        time.sleep(max(0.0, last_archive + 70 - time.time()))
        last_archive = time.time()
    request = urllib.request.Request(url, method=method, data=body.encode() if body else None)
    for header in filter(None, headers.split(" | ")):
        request.add_header(*header.split(": ", 1))
    try:
        with urllib.request.urlopen(request, timeout=90) as r:
            data, kind = r.read(), (r.headers.get("Content-Type") or "application/json") if r.status == 200 else "HTTP %d" % r.status
    except urllib.error.HTTPError as e:
        data, kind = e.read(), "HTTP %d" % e.code
    except OSError as e:
        failed += 1
        print("NO ANSWER", type(e).__name__, url[:110]); continue
    if kind[:8] in ("HTTP 429", "HTTP 403") or kind.startswith("HTTP 5"):  # try again later
        failed += 1
        print(kind, url[:110]); time.sleep(5); continue
    (here / (key + ".body")).write_bytes(data)
    (here / (key + ".type")).write_text(kind)
    print("%d/%d %s %d bytes %s" % (i, len(todo), kind, len(data), url[:100]))
    time.sleep(0.5)
with (here / "fetched-at.txt").open("a") as log:
    log.write("end " + time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()) + "\n")
print("missing:", failed)
sys.exit(1 if failed else 0)
