# Recorded Open-Meteo responses (test fixtures)
Byte-for-byte copies of `docs/sources/open-meteo-2026-12-16/`. Do not edit them.

- Retrieval time: 2026-12-16T02:18:43Z
- Source: https://api.open-meteo.com/v1/forecast (`GEM.json`, `ECMWF.json`, `CMA_GFS.json`) and https://ensemble-api.open-meteo.com/v1/ensemble (`GEFS.json`)
- Request: the URL built in `WeatherRepository.fetchForecastData` for Toronto (latitude=43.6532, longitude=-79.3832), with `current`, `daily` and `hourly` variables, `forecast_days=8`, `timeformat=iso8601`, `timezone=auto`, and `models=` `gem_global` (GEM), `ecmwf_ifs025` (ECMWF), `cma_grapes_global` (CMA_GFS), `gfs_seamless` (GEFS)
- Licence: CC BY 4.0. Weather data by Open-Meteo.com
