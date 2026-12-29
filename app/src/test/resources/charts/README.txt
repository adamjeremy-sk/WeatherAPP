Real answers recorded on 2026-12-27 at 16:01 (Regina time), cut with cut.py; nothing in them is made up.
The addresses, as recorded:

eccc_hourly_regina.json    https://api.weather.gc.ca/collections/climate-hourly/items?f=json&limit=1000&CLIMATE_IDENTIFIER=4016566&datetime=2026-11-26/2026-12-28
eccc_daily_regina.json     https://api.weather.gc.ca/collections/climate-daily/items?f=json&limit=100&CLIMATE_IDENTIFIER=4016566&datetime=2026-11-26/2026-12-28
eccc_records_rosetown.json https://api.weather.gc.ca/collections/ltce-temperature/items?f=json&limit=400&VIRTUAL_CLIMATE_ID=VSSK23V
metar_CYQR, EDDB, KBIS, YSSY .json.gz  (every reading of the answer; YSSY's is cut by the service at 400)
    https://aviationweather.gov/api/data/metar?ids=<ICAO>&format=json&hours=192
previous_regina_<model>.json
    https://previous-runs-api.open-meteo.com/v1/forecast?latitude=50.45&longitude=-104.62&timezone=auto&hourly=temperature_2m,temperature_2m_previous_day1,temperature_2m_previous_day2,temperature_2m_previous_day3,temperature_2m_previous_day7,precipitation_previous_day1,wind_speed_10m_previous_day1&models=<model>&past_days=30&forecast_days=1
model_regina.json
    https://api.open-meteo.com/v1/forecast?latitude=50.45&longitude=-104.62&timezone=auto&hourly=temperature_2m,apparent_temperature,precipitation,precipitation_probability,rain,snowfall,wind_speed_10m,wind_gusts_10m,wind_direction_10m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min,precipitation_sum,snowfall_sum,wind_speed_10m_max,wind_gusts_10m_max&past_days=7&forecast_days=16&models=gem_global
seamless_regina.json.gz, seamless_berlin.json.gz  (the Regina recording has no precipitation)
    https://archive-api.open-meteo.com/v1/archive?latitude=50.45&longitude=-104.62&timezone=auto&start_date=1996-01-01&end_date=2025-12-31&daily=temperature_2m_max,temperature_2m_min&models=era5_seamless
    https://archive-api.open-meteo.com/v1/archive?latitude=52.52&longitude=13.41&timezone=auto&start_date=1996-01-01&end_date=2025-12-31&daily=temperature_2m_max,temperature_2m_min,precipitation_sum&models=era5_seamless
archive_monthly_regina_1981_2010.json  (for a check only: the monthly means that cut.py makes of this answer)
    https://archive-api.open-meteo.com/v1/archive?latitude=50.45&longitude=-104.62&timezone=auto&start_date=1981-01-01&end_date=2010-12-31&daily=temperature_2m_max,temperature_2m_min&models=era5_seamless
eccc_history_regina.json.gz
    https://api.weather.gc.ca/collections/climate-daily/items?f=json&limit=10000&CLIMATE_IDENTIFIER=4016566&datetime=<from>/<to>&properties=LOCAL_DATE,MAX_TEMPERATURE,MIN_TEMPERATURE&skipGeometry=true
eccc_normals_4016560.json  (official normals of 1981 to 2010, mean daily maximum and minimum, for a check only)
    https://api.weather.gc.ca/collections/climate-normals/items?f=json&limit=2000&CLIMATE_IDENTIFIER=4016560
acis_kbis.json.gz
    POST https://data.rcc-acis.org/StnData {"sid":"KBIS","sdate":"1996-01-01","edate":"2026-12-26","elems":[maxt, mint, pcpn, snow, {"name":"maxt","normal":"1"}, {"name":"mint","normal":"1"}]}
acis_kbis_records.json.gz
    POST the same with sdate and edate "por", the maximum and minimum of each day of the year with its date (groupby year)

Recorded on 2026-12-27 at 22:01 UTC (CYQR) and on 2026-12-29 at 03:30 UTC, whole and not cut:

swob_CYQR.json  (Regina: messages at full hours and between them, four corrections)
swob_CYHZ.json  (Halifax: automatic, manual and corrected messages of the same hours; only the automatic ones have precipitation)
swob_CYTZ.json  (Toronto Island: automatic messages alone)
swob_CXTO.json  (Toronto: the service has nothing of this airport)
    https://api.weather.gc.ca/collections/swob-realtime/items?f=json&limit=1500&skipGeometry=true&properties=obs_date_tm,air_temp,avg_wnd_spd_10m_pst2mts,avg_wnd_dir_10m_pst2mts,max_wnd_gst_spd_10m_pst10mts,pcpn_amt_pst1hr,url&datetime=<from>/<to>&icao_stn_id-value=<ICAO>
    <from>/<to>: CYQR 2026-12-20T06:00:00Z/2026-12-27T22:01:00Z, CYHZ 2026-12-28T04:00:00Z/2026-12-29T03:30:00Z, CYTZ and CXTO 2026-12-28T05:00:00Z/2026-12-29T03:30:00Z
