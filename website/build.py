#!/usr/bin/env python3
"""Builds the website of WeatherAPP Libre from Markdown.

Usage: python3 website/build.py OUTPUT_FOLDER      (needs markdown-it-py: pip install markdown-it-py)

The seven information pages come from app/src/main/assets/pages/, the files that the app itself shows, so a
text is changed in one place and is the same in both. Support and the 404 page come from website/pages/. The
start page is website/home.html. All of them go into website/frame.html, with style.css and sky.js inside
each page: versions of the app up to 0.9.0 keep a copy of the page alone. website/static/ is copied as it is.

The addresses are those of the site before 2026-12 (about.html, privacypolicy.html, ...). They must stay:
Google Play links to the privacy policy, and versions up to 0.9.0 load these pages.

Exits 1, and names each problem, when a page would load anything from another server, when a link or an
anchor inside the site leads nowhere, or when a page is missing.
"""
import html
import re
import shutil
import subprocess
import sys
from pathlib import Path

from markdown_it import MarkdownIt

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
BUNDLED = ROOT / "app/src/main/assets/pages"
SITE = "https://www.weatherapplibre.ca/"
NAV = [("usermanual", "Manual"), ("almanac", "Almanac"), ("changelog", "Changelog"), ("privacypolicy", "Privacy"), ("support", "Support")]
BUNDLED_PAGES = ["about", "almanac", "changelog", "licenses", "privacypolicy", "roadmap", "usermanual"]
OWN_PAGES = ["support", "404"]
HOME_TITLE = "WeatherAPP Libre: weather and natural light for Android"
HOME_DESCRIPTION = ("An open-source Android app with forecasts from five weather services, official warnings, and the times of golden "
                    "hour, blue hour and true darkness for any place you choose.")


def slug(text, used):
    """The anchor GitHub gives a heading; a version of the changelog gets its code, as on the old site (vc31)."""
    version = re.search(r"VC(\d+)", text)
    base = "vc" + version.group(1) if version else re.sub(r"[^\w\- ]", "", text.lower()).strip().replace(" ", "-")
    name, n = base, 1
    while name in used:
        name, n = f"{base}-{n}", n + 1
    used.add(name)
    return name


def plain(fragment):
    return html.unescape(re.sub(r"<[^>]+>", "", fragment)).strip()


def convert(source):
    """The title, the body and the contents (anchor, text) of a Markdown page."""
    body = MarkdownIt("commonmark", {"html": False}).enable("table").render(source)
    title = re.search(r"<h1>(.*?)</h1>\n?", body)
    body = body.replace(title.group(0), "", 1)
    used, contents = set(), []

    def heading(match):
        level, text = match.groups()
        anchor = slug(plain(text), used)
        if level == "2":
            contents.append((anchor, text))
        return f'<h{level} id="{anchor}">{text}</h{level}>'

    body = re.sub(r"<h([2-4])>(.*?)</h\1>", heading, body)
    body = body.replace("<p>{{form}}</p>", (HERE / "pages/form.html").read_text(encoding="utf-8"))
    # A short line without a full stop, above a paragraph, is the word that the paragraph explains.
    body = re.sub(r"<p>([^<\n]{3,60}[^.:!?<\n])</p>(?=\n<p>)", r'<p class="term">\1</p>', body)
    body = re.sub(r'href="([a-z0-9]+)\.md', r'href="\1.html', body)
    body = body.replace('href="' + SITE, 'href="')  # the app needs the whole address, the site does not
    return plain(title.group(1)), body, contents


def shorten(text, limit=155):
    text = " ".join(text.split())
    return text if len(text) <= limit else text[:limit].rsplit(" ", 1)[0].rstrip(",;:") + "…"


def fill(name, kind, title, description, opening, body):
    frame = (HERE / "frame.html").read_text(encoding="utf-8")
    nav = "\n".join(f'<li><a href="{page}.html"{" aria-current=" + chr(34) + "page" + chr(34) if page == name else ""}>{label}</a></li>'
                    for page, label in NAV)
    values = {"title": html.escape(title), "description": html.escape(description), "kind": kind, "nav": nav, "opening": opening, "body": body,
              "address": SITE + ("" if name == "index" else name + ".html"),
              "style": (HERE / "style.css").read_text(encoding="utf-8").strip(), "script": (HERE / "sky.js").read_text(encoding="utf-8").strip()}
    return re.sub(r"\{\{(\w+)\}\}", lambda m: values[m.group(1)], frame)


def document(name, source):
    title, body, contents = convert(source)
    first = next((plain(p) for p in re.findall(r"<p>(.*?)</p>", body, re.S) if len(plain(p)) > 50), title)
    items = "\n".join(f'<li><a href="#{anchor}">{text}</a></li>' for anchor, text in contents)
    aside = f'<nav class="contents" aria-label="Contents"><details><summary>On this page</summary><ol>\n{items}\n</ol></details></nav>' if len(contents) > 2 else "<div></div>"
    page = f'<div class="wide columns">\n{aside}\n<main id="main" class="text">\n{body}</main>\n</div>'
    shown = title if "WeatherAPP" in title else f"{title} – WeatherAPP Libre"
    return fill(name, "document", shown, shorten(first), f"<h1>{html.escape(title)}</h1>", page)


def changed(path):
    """The day of the last commit that changed a file, or None outside a git checkout."""
    try:
        return subprocess.run(["git", "log", "-1", "--format=%cs", "--", str(path)], cwd=ROOT, capture_output=True, text=True, check=True).stdout.strip() or None
    except (OSError, subprocess.CalledProcessError):
        return None


def problems(pages, out):
    """What is wrong with the finished pages, a line each."""
    found = []
    anchors = {name: set(re.findall(r'\bid="([^"]+)"', text)) for name, text in pages.items()}
    for name, text in pages.items():
        loaded = re.findall(r'<(?:img|script|iframe|source|video|audio|embed|object|form)\b[^>]*?\b(?:src|srcset|data|action|poster)="([^"]*)"', text)
        loaded += re.findall(r'<link rel="(?!canonical)[^"]*"[^>]*?href="([^"]*)"', text) + re.findall(r"""url\(\s*["']?([^"')]+)""", text) + re.findall(r"""@import\s+["']([^"']+)""", text)
        for address in loaded:
            if address.startswith("#"):
                continue
            if re.match(r"(?:[a-z]+:)?//", address):
                found.append(f"{name}: loads {address}")
            elif not (out / address).is_file():
                found.append(f"{name}: no file {address}")
        if re.search(r"\b(?:fetch|XMLHttpRequest|WebSocket|sendBeacon|EventSource|document\.write|document\.cookie|localStorage)\b", " ".join(re.findall(r"<script>(.*?)</script>", text, re.S))):
            found.append(f"{name}: a script that contacts a server or keeps data")
        for address in re.findall(r'<a\b[^>]*?href="([^"]*)"', text):
            if re.match(r"[a-z]+:", address):
                continue
            target, _, anchor = html.unescape(address).partition("#")
            target = target or name
            if target not in pages:
                found.append(f"{name}: link to {address}, which does not exist")
            elif anchor and anchor not in anchors[target]:
                found.append(f"{name}: link to {address}, which has no such heading")
    return found


def build(out):
    if out.exists() and any(out.iterdir()):
        sys.exit(f"{out} is not empty")
    shutil.copytree(HERE / "static", out, dirs_exist_ok=True)
    shutil.copytree(HERE / "images", out / "images")
    shutil.copytree(HERE / "fonts", out / "fonts")
    opening, body = (HERE / "home.html").read_text(encoding="utf-8").split("\n===\n")
    pages, sources = {"index.html": fill("index", "home-page", HOME_TITLE, HOME_DESCRIPTION, opening, body)}, {"index.html": HERE / "home.html"}
    for folder, names in ((BUNDLED, BUNDLED_PAGES), (HERE / "pages", OWN_PAGES)):
        for name in names:
            sources[name + ".html"] = folder / (name + ".md")
            pages[name + ".html"] = document(name, sources[name + ".html"].read_text(encoding="utf-8"))
    pages["404.html"] = pages["404.html"].replace("<head>", '<head>\n<base href="/">', 1).replace('href="#main"', 'href="404.html#main"')
    for name, text in pages.items():
        (out / name).write_text(text, encoding="utf-8")
    rows = []
    for name, source in sources.items():
        if name != "404.html":
            day = changed(source)
            rows.append(f"<url><loc>{SITE}{'' if name == 'index.html' else name}</loc>{f'<lastmod>{day}</lastmod>' if day else ''}</url>")
    (out / "sitemap.xml").write_text('<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n' + "\n".join(rows) + "\n</urlset>\n", encoding="utf-8")
    found = problems(pages, out)
    if found:
        sys.exit("\n".join(found))
    print(f"{len(pages)} pages in {out}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    build(Path(sys.argv[1]).resolve())
