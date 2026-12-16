"""Converts a WeatherAPP website page (header title + <main>) into the markdown subset of the app's renderer:
headings, paragraphs, ordered and unordered lists, bold, italic, links. Images, SVG, scripts and styles are dropped.
Usage: html2md.py <page.html> <out.md>"""
import html
import re
import sys
from html.parser import HTMLParser

class Conv(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.out = []          # finished blocks
        self.buf = ""          # current inline text
        self.lists = []        # stack of ["ul"|"ol", counter]
        self.skip = 0          # depth inside svg/script/style/nav/footer
        self.in_header = False
        self.in_main = False
        self.href = []
        self.block = None      # current block kind: ("h", n) | "p" | "li"
    def flush(self):
        t = re.sub(r"\s+", " ", self.buf).strip()
        self.buf = ""
        if not t or self.block is None:
            return
        kind = self.block
        if kind[0] == "h":
            self.out.append("#" * kind[1] + " " + t)
        elif kind == "li":
            depth = len(self.lists) - 1
            lst = self.lists[-1] if self.lists else ["ul", 0]
            if lst[0] == "ol":
                lst[1] += 1
                marker = f"{lst[1]}."
            else:
                marker = "-"
            self.out.append("  " * depth + marker + " " + t)
        else:
            self.out.append(t)
    def active(self):
        return (self.in_main or self.in_header) and self.skip == 0
    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag in ("svg", "script", "style", "nav", "footer", "img"):
            if tag != "img":
                self.skip += 1
            return
        if tag == "header":
            self.in_header = True; return
        if tag == "main":
            self.in_main = True; return
        if not self.active():
            return
        if re.fullmatch(r"h[1-6]", tag):
            self.flush(); self.block = ("h", int(tag[1]))
        elif tag == "p":
            self.flush(); self.block = "p"
        elif tag in ("ul", "ol"):
            self.flush(); self.lists.append([tag, 0]); self.block = None
        elif tag == "li":
            self.flush(); self.block = "li"
        elif tag in ("strong", "b"):
            self.buf += "**"
        elif tag in ("em", "i"):
            self.buf += "*"
        elif tag == "a":
            self.href.append(a.get("href", ""))
            self.buf += "["
        elif tag == "br":
            self.buf += " "
        elif tag in ("div", "section", "blockquote", "dd", "dt"):
            self.flush(); self.block = "p"
    def handle_endtag(self, tag):
        if tag in ("svg", "script", "style", "nav", "footer"):
            self.skip -= 1; return
        if tag == "header":
            self.flush(); self.in_header = False; return
        if tag == "main":
            self.flush(); self.in_main = False; return
        if not self.active():
            return
        if re.fullmatch(r"h[1-6]", tag) or tag in ("p", "li", "div", "section", "blockquote", "dd", "dt"):
            self.flush(); self.block = "li" if (tag == "li" and False) else ("p" if self.lists == [] else None) if tag != "li" else None
            if tag == "li" and self.lists:
                self.block = None
        elif tag in ("ul", "ol"):
            self.flush()
            if self.lists: self.lists.pop()
            self.block = None
        elif tag in ("strong", "b"):
            self.buf += "**"
        elif tag in ("em", "i"):
            self.buf += "*"
        elif tag == "a":
            href = self.href.pop() if self.href else ""
            start = self.buf.rfind("[")
            if start >= 0 and not self.buf[start + 1:].strip():
                self.buf = self.buf[:start]  # a link with no text (an image link) is dropped
            else:
                self.buf += f"]({href})"
    def handle_data(self, data):
        if self.active():
            if self.block is None:
                self.block = "p"
            self.buf += data

def convert(src):
    c = Conv()
    c.feed(open(src, encoding="utf-8").read())
    c.flush()
    md = []
    prev_li = False
    for b in c.out:
        is_li = bool(re.match(r"\s*(-|\d+\.) ", b))
        if md and not (is_li and prev_li):
            md.append("")
        md.append(b)
        prev_li = is_li
    text = "\n".join(md) + "\n"
    text = re.sub(r"\*\*\s+\*\*", " ", text).replace("[ ", "[").replace(" ](", "](")
    return text

if __name__ == "__main__":
    open(sys.argv[2], "w", encoding="utf-8").write(convert(sys.argv[1]))
