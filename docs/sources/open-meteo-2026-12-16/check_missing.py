"""Requests the app's forecast URL for each model and reports missing or null variables."""
import json
import sys
import urllib.request

CUR = "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility,uv_index,cloud_cover"
DAI = "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,precipitation_sum,rain_sum,snowfall_sum,precipitation_probability_max"
HOU = "temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,wind_speed_10m,wind_gusts_10m,wind_direction_10m,relative_humidity_2m,dew_point_2m,cloud_cover,visibility,uv_index"
MODELS = [("GEM", "gem_global", "https://api.open-meteo.com/v1/forecast"),
          ("GFS", "gfs_seamless", "https://api.open-meteo.com/v1/forecast"),
          ("ECMWF", "ecmwf_ifs025", "https://api.open-meteo.com/v1/forecast"),
          ("GEFS", "gfs_seamless", "https://ensemble-api.open-meteo.com/v1/ensemble"),
          ("CMA_GFS", "cma_grapes_global", "https://api.open-meteo.com/v1/forecast")]
lat, lon = 43.6532, -79.3832
for name, key, base in MODELS:
    url = (f"{base}?latitude={lat}&longitude={lon}&current={CUR}&daily={DAI}&hourly={HOU}"
           f"&forecast_days=8&models={key}&timeformat=iso8601&timezone=auto")
    try:
        raw = urllib.request.urlopen(url, timeout=60).read()
    except urllib.error.HTTPError as e:
        print(f"== {name}: HTTP {e.code} {e.read()[:300]!r}"); continue
    open(f"{name}.json", "wb").write(raw)
    d = json.loads(raw)
    print(f"== {name}: {len(raw)} bytes")
    for sect, wanted in (("current", CUR), ("daily", DAI), ("hourly", HOU)):
        block = d.get(sect)
        if block is None:
            print(f"   {sect}: MISSING BLOCK"); continue
        for v in wanted.split(","):
            if v not in block:
                cands = [k for k in block if k.startswith(v + "_member") or k.startswith(v)]
                print(f"   {sect}.{v}: absent{' (has ' + str(len(cands)) + ' like ' + cands[0] + ')' if cands else ''}")
                continue
            val = block[v]
            if isinstance(val, list):
                n = sum(1 for x in val if x is None)
                if n:
                    first = next(i for i, x in enumerate(val) if x is None)
                    print(f"   {sect}.{v}: {n}/{len(val)} null, first at index {first} ({block['time'][first]})")
            elif val is None:
                print(f"   {sect}.{v}: null")
