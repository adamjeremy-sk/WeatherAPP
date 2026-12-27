"""Makes app/src/main/assets/charts/stations.tsv: the weather stations the charts can ask, so that the nearest one is found on the phone.

python3 -I make.py <folder with the three lists> <output file>
  eccc_stations.json       https://api.weather.gc.ca/collections/climate-stations/items?f=json&limit=10000
  eccc_ltce_stations.json  the properties of https://api.weather.gc.ca/collections/ltce-stations/items (all pages)
  air/stations.cache.json.gz, air/metars.cache.csv.gz  https://aviationweather.gov/data/cache/ (the airports of the world, and those reporting now)
Columns: kind, id, latitude, longitude, elevation in metres (empty if unknown), name, then the French name (R) or the country (A).
Kinds: C = Canadian station with hourly readings, A = airport of the world that reports, R = area with Canadian daily records.
"""
import json, re, sys
src, out = sys.argv[1:3]
load = lambda n: json.load(open(f"{src}/{n}", encoding="utf-8"))
clean = lambda s: re.sub(r"\s+", " ", s or "").strip()
num = lambda e: "" if e in (None, "") else str(round(float(e)))
rows, place = [], {}
eccc = load("eccc_stations.json")["features"]
newest = max((f["properties"]["HLY_LAST_DATE"] or "") for f in eccc)[:10]
for f in eccc:
    p = f["properties"]; g = f.get("geometry")
    if not g: continue
    lon, lat = g["coordinates"][:2]; place[p["CLIMATE_IDENTIFIER"]] = (lat, lon, num(p["ELEVATION"]))
    if (p["HLY_LAST_DATE"] or "")[:7] == newest[:7]:
        rows.append(("C", p["CLIMATE_IDENTIFIER"], f"{lat:.3f}", f"{lon:.3f}", num(p["ELEVATION"]), clean(p["STATION_NAME"]), ""))
import csv, gzip, io
raw = gzip.open(f"{src}/air/metars.cache.csv.gz", "rt", encoding="utf-8", errors="replace").read()
reporting = {r["station_id"] for r in csv.DictReader(io.StringIO(raw[raw.index("raw_text"):]))}
for v in json.load(gzip.open(f"{src}/air/stations.cache.json.gz")):
    if v["icaoId"] in reporting and v["lat"] is not None and abs(v["lat"]) <= 90 and abs(v["lon"]) <= 180 and v["elev"] != 9999:
        rows.append(("A", v["icaoId"], f"{v['lat']:.3f}", f"{v['lon']:.3f}", num(v["elev"]), clean(v["site"]), v["country"] or ""))
seen = set()
for a in load("eccc_ltce_stations.json"):
    if a["END_DATE"] or a["ELEMENT_NAME_E"] != "DAILY MAXIMUM TEMPERATURE" or a["VIRTUAL_CLIMATE_ID"] in seen: continue
    if a["CLIMATE_IDENTIFIER"] not in place: continue
    seen.add(a["VIRTUAL_CLIMATE_ID"]); lat, lon, e = place[a["CLIMATE_IDENTIFIER"]]
    rows.append(("R", a["VIRTUAL_CLIMATE_ID"], f"{lat:.3f}", f"{lon:.3f}", e, clean(a["VIRTUAL_STATION_NAME_E"]), clean(a["VIRTUAL_STATION_NAME_F"])))
rows.sort()
open(out, "w", encoding="utf-8", newline="\n").write("".join("\t".join(r) + "\n" for r in rows))
print({k: sum(r[0] == k for r in rows) for k in "CAR"}, "newest hourly", newest)
