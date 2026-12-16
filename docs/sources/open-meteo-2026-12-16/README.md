# Open-Meteo responses, 2026-12-16 02:18:43 UTC — source data for gate R3.3
The app's exact forecast request (the URL built in `WeatherRepository.fetchForecastData`) for Toronto (43.6532, -79.3832), one file per model: GEM (`gem_global`), ECMWF (`ecmwf_ifs025`), CMA-GFS (`cma_grapes_global`) on api.open-meteo.com/v1/forecast, GEFS (`gfs_seamless`) on ensemble-api.open-meteo.com/v1/ensemble. Saved unchanged. `check_missing.py` is the script that fetched them and lists each null variable.
Weather data by Open-Meteo.com, licensed CC BY 4.0.

What they show: GEM and ECMWF give no UV index and no visibility (null throughout); CMA-GFS has no data from 2026-12-20 on and no precipitation probability; GEFS accepts the request (C-L14 answered) but has no precipitation probability. Today the app shows these as zeros (UV 0, 10 km visibility, 0° under a clear sky).
