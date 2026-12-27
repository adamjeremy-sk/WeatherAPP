"""Makes app/src/main/assets/charts/stations.tsv: the weather stations the charts can ask, so that the nearest one is found on the phone.

python3 -I make.py <folder with the three lists> <output file>
  eccc_stations.json       https://api.weather.gc.ca/collections/climate-stations/items?f=json&limit=10000
  eccc_ltce_stations.json  the properties of https://api.weather.gc.ca/collections/ltce-stations/items (all pages)
  nws_all_stations.json    id -> [name, time zone, lon, lat, provider, sub-provider, elevation] from https://api.weather.gov/stations (all pages)
Columns: kind, id, latitude, longitude, elevation in metres (empty if unknown), name, French name (R only).
Kinds: C = Canadian station with hourly readings, U = U.S. airport station, R = area with Canadian daily records.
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
for i, v in load("nws_all_stations.json").items():
    if re.fullmatch(r"K[A-Z]{3}|P[AFGHOP][A-Z]{2}|T[IJ][A-Z]{2}|NST[A-Z]", i):
        rows.append(("U", i, f"{v[3]:.3f}", f"{v[2]:.3f}", num(v[6]), clean(v[0]), ""))
seen = set()
for a in load("eccc_ltce_stations.json"):
    if a["END_DATE"] or a["ELEMENT_NAME_E"] != "DAILY MAXIMUM TEMPERATURE" or a["VIRTUAL_CLIMATE_ID"] in seen: continue
    if a["CLIMATE_IDENTIFIER"] not in place: continue
    seen.add(a["VIRTUAL_CLIMATE_ID"]); lat, lon, e = place[a["CLIMATE_IDENTIFIER"]]
    rows.append(("R", a["VIRTUAL_CLIMATE_ID"], f"{lat:.3f}", f"{lon:.3f}", e, clean(a["VIRTUAL_STATION_NAME_E"]), clean(a["VIRTUAL_STATION_NAME_F"])))
rows.sort()
open(out, "w", encoding="utf-8", newline="\n").write("".join("\t".join(r) + "\n" for r in rows))
print({k: sum(r[0] == k for r in rows) for k in "CUR"}, "newest hourly", newest)
