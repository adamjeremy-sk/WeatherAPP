"""Makes app/src/main/assets/globe/{land,lakes,cities}.bin from Natural Earth (public domain).

python3 -I make.py <folder with the three .geojson files> <output folder>
Files: big-endian. land/lakes: int32 number of rings, then for each ring int32 number of points and that many pairs of int16
(longitude, latitude) in units of 1/180 degree; the last point is not repeated. cities: int32 number, then int16 longitude, int16 latitude,
int16 people in units of 10,000. Rings keep Natural Earth's cut along the 180th meridian.
"""
import json, struct, sys, os
UNIT = 180
def simplify(p, tol):
    keep = [False] * len(p); keep[0] = keep[-1] = True; todo = [(0, len(p) - 1)]
    while todo:
        a, b = todo.pop(); (ax, ay), (bx, by) = p[a], p[b]; dx, dy = bx - ax, by - ay; n = dx * dx + dy * dy; far, at = -1, 0
        for i in range(a + 1, b):
            x, y = p[i]
            t = 0 if n == 0 else max(0, min(1, ((x - ax) * dx + (y - ay) * dy) / n))
            d = (x - ax - t * dx) ** 2 + (y - ay - t * dy) ** 2
            if d > far: far, at = d, i
        if far > tol * tol: keep[at] = True; todo += [(a, at), (at, b)]
    return [q for q, k in zip(p, keep) if k]
def area(p): return abs(sum(p[i][0] * p[i - 1][1] - p[i - 1][0] * p[i][1] for i in range(len(p)))) / 2
def rings(name, tol, least):
    out = []
    for f in json.load(open(name))["features"]:
        g = f["geometry"]
        for poly in g["coordinates"] if g["type"] == "MultiPolygon" else [g["coordinates"]]:
            for k, r in enumerate(poly):
                if k > 0 and area(r) < 3: continue          # holes: only a real one, such as the Caspian Sea
                if area(r) < least: continue
                half = len(r) // 2
                s = simplify(r[:half + 1], tol)[:-1] + simplify(r[half:], tol)[:-1]
                if len(s) >= 3: out.append((k > 0, s))
    return out
def write(path, rs):
    with open(path, "wb") as o:
        o.write(struct.pack(">i", len(rs)))
        for _, r in rs:
            o.write(struct.pack(">i", len(r)))
            for x, y in r: o.write(struct.pack(">hh", round(x * UNIT), round(y * UNIT)))
    print(os.path.basename(path), len(rs), "rings", sum(len(r) for _, r in rs), "points", sum(h for h, _ in rs), "holes", os.path.getsize(path), "bytes")
src, out = sys.argv[1:3]; os.makedirs(out, exist_ok=True)
land = rings(f"{src}/ne_50m_land.geojson", 0.12, 0.12); write(f"{out}/land.bin", land)
write(f"{out}/lakes.bin", rings(f"{src}/ne_50m_lakes.geojson", 0.1, 0.6))
c = sorted(((f["properties"]["pop_max"], f["properties"]["longitude"], f["properties"]["latitude"]) for f in json.load(open(f"{src}/ne_50m_populated_places_simple.geojson"))["features"]), reverse=True)
c = [q for q in c if q[0] >= 300000]
with open(f"{out}/cities.bin", "wb") as o:
    o.write(struct.pack(">i", len(c)))
    for n, x, y in c: o.write(struct.pack(">hhh", round(x * UNIT), round(y * UNIT), min(32767, n // 10000)))
print("cities.bin", len(c), os.path.getsize(f"{out}/cities.bin"), "bytes")
