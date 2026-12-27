"""Makes the app icon ("Orbit", chosen by Adam 2026-12-27) from one set of numbers: the Earth, half day and half night, its line leaning 23.44 degrees like the
Earth's axis, and the Sun on its path around it.

python3 make.py <repo folder> <folder for the website's pictures>
Writes the two vector drawables of the adaptive icon and the 512 pixel picture for Google Play into the repo, and mark.svg, touch.png and logo.png for the website
into the second folder (they go to `website/` only with a release, because a push of that folder publishes it). Needs playwright with Chromium for the PNG files.
All numbers are in the 108 x 108 field of an adaptive icon; everything lies within the circle of radius 33 that no phone cuts off.
"""
import math, sys, os
TILT, C = 23.44, 54
RING_R, RING_W = 27.9, 2.7                 # the Sun's path
EARTH_R, EARTH_W = 19.0, 2.4               # the outline of the day side
SUN_R, SUN_GAP, SUN_AT = 5.0, 1.9, 205     # degrees, counted from the right against the clock
TAN, INK, DAY, SUN = "#D0A67C", "#000000", "#F3DFC6", "#E8662E"
def at(deg, r=RING_R): a = math.radians(deg); return round(C + r * math.cos(a), 3), round(C - r * math.sin(a), 3)
gap = math.degrees(2 * math.asin((SUN_R + SUN_GAP) / (2 * RING_R)))
(x0, y0), (x1, y1), (sx, sy) = at(SUN_AT - gap), at(SUN_AT + gap), at(SUN_AT)
ring = f"M{x0},{y0}A{RING_R},{RING_R} 0 1 1 {x1},{y1}"
o = EARTH_R + EARTH_W / 2
night = f"M{C},{C - o}A{o},{o} 0 0 1 {C},{C + o}Z"
day = f"M{C},{C - EARTH_R}A{EARTH_R},{EARTH_R} 0 0 0 {C},{C + EARTH_R}A{EARTH_R},{EARTH_R} 0 0 0 {C},{C - EARTH_R}Z"   # the whole circle; the night lies on it
sun = f"M{round(sx - SUN_R, 3)},{sy}a{SUN_R},{SUN_R} 0 1 1 {2 * SUN_R},0a{SUN_R},{SUN_R} 0 1 1 -{2 * SUN_R},0Z"
def vector(ink, fill_day, sun_colour, what):
    f = f'\n            android:fillColor="{fill_day}"' if fill_day else ""
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- {what} Made by docs/tools/app-icon/make.py: change the numbers there, not here. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:pathData="{ring}"
        android:strokeWidth="{RING_W}"
        android:strokeColor="{ink}" />
    <group
        android:pivotX="{C}"
        android:pivotY="{C}"
        android:rotation="{TILT}">
        <path{f}
            android:pathData="{day}"
            android:strokeWidth="{EARTH_W}"
            android:strokeColor="{ink}" />
        <path
            android:fillColor="{ink}"
            android:pathData="{night}" />
    </group>
    <path
        android:fillColor="{sun_colour}"
        android:pathData="{sun}" />
</vector>
'''
def svg(box, back, ink=INK, fill_day=DAY, sun_colour=SUN, extra=""):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{box}">{back}<path d="{ring}" fill="none" stroke="{ink}" stroke-width="{RING_W}"/>'
            f'<g transform="rotate({TILT} {C} {C})"><path d="{day}" fill="{fill_day}" stroke="{ink}" stroke-width="{EARTH_W}"/><path d="{night}" fill="{ink}"/></g>'
            f'<path d="{sun}" fill="{sun_colour}"/>{extra}</svg>')
def png(text, size, path):
    from playwright.sync_api import sync_playwright
    with sync_playwright() as p:
        b = p.chromium.launch(); g = b.new_page(viewport={"width": size, "height": size})
        g.set_content(f'<style>*{{margin:0}}svg{{display:block;width:{size}px;height:{size}px}}</style>{text}'); g.screenshot(path=path, omit_background=True); b.close()
if __name__ == "__main__":
    repo, web = sys.argv[1:3]; res = f"{repo}/app/src/main/res"; os.makedirs(web, exist_ok=True)
    open(f"{res}/drawable/ic_launcher_foreground.xml", "w").write(vector(INK, DAY, SUN, "The app icon: day and night on the Earth, and the Sun on its path."))
    open(f"{res}/drawable/ic_launcher_monochrome.xml", "w").write(vector("#FF000000", None, "#FF000000", "The app icon in one colour, for themed icons."))
    full, seen = f'<path d="M0 0h108v108H0z" fill="{TAN}"/>', "18 18 72 72"
    png(svg(seen, full), 512, f"{repo}/app/src/main/ic_launcher-playstore.png")
    disc = f'<circle cx="54" cy="54" r="36" fill="{TAN}"/>'
    open(f"{web}/mark.svg", "w").write(svg(seen, disc) + "\n"); png(svg(seen, full), 180, f"{web}/touch.png"); png(svg(seen, disc), 512, f"{web}/logo.png")
