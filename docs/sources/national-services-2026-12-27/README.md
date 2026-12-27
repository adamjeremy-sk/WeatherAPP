# Can the app ask the weather services directly, without Open-Meteo and without a server of our own?
Asked by Adam 2026-12-27 16:42. Tried live from his computer the same day, 16:43 to 16:46, for Regina (50.45, -104.62).

| Source | What a phone gets in one request | Limits seen or stated |
|---|---|---|
| MET Norway `api.met.no/weatherapi/locationforecast/2.0/complete` | Whole world: 4 KB, 0.8 s, 89 steps, 9 days; hourly to about 2.5 days, then every 6 hours; clear-sky UV index; no visibility, no gusts at Regina, no rain probability there | CC BY 4.0; 20 requests a second for ALL installations together; mobile apps "normally" through a proxy, low volume may ask directly; User-Agent with contact |
| U.S. NWS `api.weather.gov/gridpoints/…/forecast/hourly` | United States: 156 hours, 5 KB | User-Agent; no key |
| Environment Canada `citypageweather-realtime` | Its official forecast and current conditions for Canadian cities, 3 KB, English and French | no key |
| Environment Canada GeoMet, layers `GDPS_15km_*` (this IS the GEM model) | ONE value (one variable, one hour) a request; several layers or a span of time are refused. A week needs over a thousand requests | does not fit a phone |
| NOAA NOMADS grib filter (GFS, GEFS) | One hour a request, all variables, 2.4 KB, as GRIB2; the simpler OPeNDAP service ended in February 2026 | 120 hits a minute per address (2021 notice); a week of hours needs more |
| ECMWF open data | Whole globe per variable and step: about 6 MB for one step of what the app shows | does not fit a phone |
| CMA | nothing public found or tried | |
| DWD MOSMIX `opendata.dwd.de/…/single_stations/<id>` | About 5,600 stations worldwide: 247 hours, 114 values, 17 KB, KML in a zip; no UV index | CC BY 4.0; stations only, few in Asia, Africa, South America |
| NASA POWER `temporal/daily/point` | Whole world since 1981: 30 years of highs, lows and rain in one request, 146 KB, 0.8 s (model MERRA-2, coarse) | open data; terms to be read before use |
| Environment Canada AQHI | Air quality index for Canadian cities | other scale than the US AQI |
| GeoNames | City list for a search on the phone: 3.4 MB (over 15,000 people) to 11 MB (over 1,000), zipped; names in other languages come extra | CC BY 4.0 |

Result: the five models cannot be fetched by a phone; official forecasts of four services can. City search and the 30-year averages can leave Open-Meteo at once. Air quality outside Canada and what was forecast in the past have no direct replacement (the second can be kept by the app itself from its first day on).
