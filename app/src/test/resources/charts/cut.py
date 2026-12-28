"""Cuts the test recordings of the charts from the full ones: python3 -I cut.py <folder of the recordings> <this folder>

Whole hours and whole days only; of each entry only the fields that the app reads. See README.txt.
"""
import gzip, json, shutil, sys

source, target = sys.argv[1:3]


def load(name):
    with open(f"{source}/{name}", encoding="utf-8") as file:
        return json.load(file)


def save(name, value):
    with open(f"{target}/{name}", "w", encoding="utf-8", newline="\n") as file:
        json.dump(value, file, separators=(",", ":"), ensure_ascii=False)


def features(name, fields, keep=lambda p: True):
    return {"features": [{"properties": {k: f["properties"].get(k) for k in fields}}
                         for f in load(name)["features"] if keep(f["properties"])]}


save("eccc_hourly_regina.json", features("eccc_hourly.json", ["LOCAL_DATE", "UTC_DATE", "TEMP", "PRECIP_AMOUNT", "WIND_SPEED"]))
save("eccc_daily_regina.json", features("eccc_daily.json", [
    "LOCAL_DATE", "MAX_TEMPERATURE", "MIN_TEMPERATURE", "TOTAL_PRECIPITATION", "TOTAL_RAIN", "TOTAL_SNOW", "SPEED_MAX_GUST"]))
save("eccc_records_rosetown.json", features("eccc_ltce.json", [
    "LOCAL_MONTH", "LOCAL_DAY", "RECORD_HIGH_MAX_TEMP", "RECORD_HIGH_MAX_TEMP_YR", "RECORD_LOW_MIN_TEMP", "RECORD_LOW_MIN_TEMP_YR"]))

for model in ["gem_global", "gfs_seamless", "ecmwf_ifs025", "cma_grapes_global"]:
    answer = load(f"prev_regina_{model}.json")
    hourly = answer["hourly"]
    save(f"previous_regina_{model}.json", {
        "utc_offset_seconds": answer["utc_offset_seconds"],
        "hourly": {k: hourly[k] for k in ["time", "temperature_2m_previous_day1", "precipitation_previous_day1",
                                          "wind_speed_10m_previous_day1"]}})
shutil.copyfile(f"{source}/past_regina.json", f"{target}/model_regina.json")


def save_small(name, text):
    """Gzipped with no time or name in the header, so that the same input gives the same file."""
    with open(f"{target}/{name}.gz", "wb") as file:
        with gzip.GzipFile(filename="", mode="wb", fileobj=file, mtime=0) as packed:
            packed.write(text.encode("utf-8"))


def whole(name):
    with open(f"{source}/{name}", encoding="utf-8") as file:
        return file.read()


for name in ["seamless_regina.json", "seamless_berlin.json", "acis_kbis.json", "acis_kbis_records.json"]:
    save_small(name, whole(name))
history = [f for part in ["eccc_daily_2013_2019.json", "eccc_daily_2020_2026.json"]
           for f in features(part, ["LOCAL_DATE", "MAX_TEMPERATURE", "MIN_TEMPERATURE"])["features"]]
save_small("eccc_history_regina.json", json.dumps({"features": history}, separators=(",", ":")))
normals = features("eccc_normals_4016560.json", ["NORMAL_ID", "MONTH", "VALUE"], lambda p: p["NORMAL_ID"] in (5, 8))
save("eccc_normals_4016560.json", normals)

# For the check of the normal range: the archive over the years of the official normals, as monthly means only.
daily = load("seamless_regina_1981_2010.json")["daily"]


def monthly(name):
    of_month = [[v for d, v in zip(daily["time"], daily[name]) if int(d[5:7]) == month and v is not None]
                for month in range(1, 13)]
    return [round(sum(values) / len(values), 6) for values in of_month]


save("archive_monthly_regina_1981_2010.json",
     {"high": monthly("temperature_2m_max"), "low": monthly("temperature_2m_min")})

for airport in ["CYQR", "EDDB", "KBIS", "YSSY"]:
    readings = json.loads(whole(f"air/metar_{airport}.json"))
    fields = ["obsTime", "metarType", "temp", "wdir", "wspd", "wgst", "visib", "precip", "rawOb"]
    cut = [{k: r[k] for k in fields if k in r} for r in readings]
    save_small(f"metar_{airport}.json", json.dumps(cut, separators=(",", ":")))
