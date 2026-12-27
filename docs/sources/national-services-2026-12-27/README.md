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

## Second round, 16:48 to 16:56 (after Adam's decision: 0.12.0 goes directly to the sources)
| Source | What a phone gets in one request | Limits seen or stated |
|---|---|---|
| **FMI, Finland** `opendata.fmi.fi/wfs`, stored query `ecmwf::forecast::surface::point::multipointcoverage` | **The ECMWF model for any place**: Regina, Sydney, Jakarta, São Paulo each 241 hourly rows (10 days), 7 to 8 KB, 0.7 s: temperature, pressure, humidity, wind, rain. Empty: clouds, gusts, dew point, weather symbol | CC BY 4.0. Old slides (2017): 20,000 requests a day and 600 in 5 minutes per key; keys are no longer needed; today's limit NOT found |
| **dynamical.org**, a non-profit lab (USA), `api.dynamical.org/v1/forecasts` | GFS, GEFS, ECMWF ensemble, ICON-EU, HRDPS and others from their own copies. GFS for Regina: 14 variables, 145 steps, 8 days, 3.6 KB, 3.1 s. Has past runs too | CC BY 4.0; a beta. Headers: 3,600 work units an hour, 7,200 (second window); that one request cost 2,030. So about one full forecast an hour per client. Another middleman, not a weather service |
| Environment Canada GeoMet `RAQDPS.*` | Air quality model for North America: one value a request (PM2.5 at Regina: works); three requests make an index | under 86,400 requests a day for the whole application, otherwise contact them; profit-making use is allowed (their FAQ) |
| ECMWF charts `eccharts.ecmwf.int/wms/?token=public` | Lists air-composition layers for the world; whether it gives values for a place is NOT tried | |
| SMHI (Sweden) | Nordic area, point forecast, 5 KB | |
| INMET (Brazil) by city code | 5 days by half-days, 260 KB because pictures come along | no terms read |
| IPMA (Portugal) by city | daily, 0.3 KB | no terms read |
| JMA (Japan), HKO (Hong Kong), WMO worldweather | official city forecasts, daily | no terms read |
| BMKG (Indonesia) | the address tried moved (301); NOT tried further | |
| NASA POWER | no fixed limit; they watch the use | open data |

## Where 0.12.0 stood at 16:56 (replaced by the third round below)
| Piece | Candidate | Confidence |
|---|---|---|
| ECMWF | FMI, worldwide | good; clouds and symbol must come from elsewhere (MET Norway has clouds) |
| World forecast | MET Norway | good; ask them first (their terms want a proxy for busy apps; 20 requests a second for all users) |
| Canada, United States | Environment Canada city pages, NWS | good |
| Extra detail | DWD MOSMIX stations | good where a station is near |
| GFS, GEFS | dynamical.org only | weak: tight limit, a beta, a middleman |
| GEM as a model | none in one request; Environment Canada's own forecast takes its place | |
| CMA-GFS | none | |
| City search | GeoNames list in the app | good |
| 30-year averages | NASA POWER; United States ACIS | good |
| Forecast of yesterday | kept by the app itself | good, from the first day on |
| Air quality | North America GeoMet; Europe and the world open | open |
| UV index | MET Norway (clear sky); real one open | open |
| Visibility | NWS, DWD | gaps |

## Open questions for the next round
1. Letters to MET Norway and FMI: a sold app that asks directly from the phones, expected use.
2. FMI: today's limit; are the 241 hours real or filled in between; how old is the run.
3. Air quality for Europe and the world; UV with clouds.
4. BMKG, INMET, AEMET: terms, because the app now speaks Indonesian, Portuguese and Spanish.
5. The weather symbol: every service names it differently; one table for all.
6. What users lose who chose GEM, GFS, GEFS or CMA-GFS, and how the app tells them.

## Third round, 16:53 to 17:08: every feature of the app, free AND allowed in a paid app
Asked by Adam 16:53. All tried live from his computer unless it says so. "OK" = the licence allows commercial use with credit.

| Feature today | Source without Open-Meteo | Tried | May a paid app use it? | Left to solve |
|---|---|---|---|---|
| Current weather | Airport readings of the world, `aviationweather.gov/api/data/metar` (NOAA): temperature, dew point, wind, gusts, clouds, weather, visibility; 4,985 stations reporting, 4,590 with visibility | Regina, Sydney, Jakarta, São Paulo, Berlin | OK (U.S. government); 100 requests a minute | within 50 km of 99 % of people in towns of CA and US, 95 % DE and FR, 92 % ES and AU, 68 % RU, 57 % ID, 47 % BR, 46 % IN; elsewhere the forecast's present hour |
| What happened in the last days (charts) | The same, 7 days in one request (250 readings, 13 KB); the database holds 15 days | Regina | OK | could serve the WHOLE world, also in 0.11.0 |
| Forecast ECMWF | FMI | 4 places | OK (CC BY 4.0) | no clouds, gusts, dew point (empty also when asked for by name); today's limit unknown |
| Forecast GFS | PacIOOS, University of Hawaii, ERDDAP `ncep_global`: temperature, humidity, wind, rain, pressure, sunlight; every 3 hours, 8 days, one request, 2 KB, 0.7 s; runs since 2022 kept | Regina | OK ("may be used and redistributed for free") | half-degree grid; no gusts, clouds, visibility; one university server |
| Forecast GFS with everything | Unidata THREDDS (gusts, visibility, snow, clouds too) | Regina | **NO**: for education and research; commercial use may be restricted | |
| Forecast of Norway | MET Norway | Regina, Berlin | OK (CC BY 4.0), but their rules say apps SHOULD go through a proxy; "low-volume" apps may ask directly, no number given; above 20 requests a second over all installations an agreement | the one real house-rule risk |
| Canada | Environment Canada city pages | Regina | OK, commercial use named in the licence | cities only |
| United States | NWS | Bismarck | OK | |
| Station forecast | DWD MOSMIX | Regina | OK (CC BY 4.0) | few stations in Asia, Africa, South America |
| GEFS | dynamical.org | GFS only | OK (CC BY 4.0) | about one forecast an hour per address; a beta |
| GEM, CMA-GFS | none for a phone | | | go, or Environment Canada's own forecast |
| UV index | ECMWF/CAMS `eccharts.ecmwf.int/wms/?token=public`, GetFeatureInfo, `composition_uvindex` and `..._daily_max`, with clouds | Sydney 12.5, Regina 0.6 | charts and WMS are CC BY 4.0, commercial use allowed; BUT the service calls itself "Registered users only" and a service agreement exists | one value a request (now + today's highest = 2); second way: clear-sky UV of MET Norway lowered by the clouds |
| Air quality | SILAM (FMI), `thredds.silam.fmi.fi`, surface: PM2.5, PM10, O3, NO2, SO2, CO and an index 1 to 7, hourly, 5 days, whole world | Regina | OK (CC BY 4.0) | 16 s for all at once, 0.7 s for one value: ask for the present hour only; the U.S. index is then computed by the app from the published EPA tables |
| Visibility | airport readings; NWS; DWD | yes | OK | gaps outside towns |
| Chance of rain | NWS, DWD, Environment Canada | partly | OK | not from MET Norway outside the Nordic countries, FMI, PacIOOS |
| Weather words and icons | computed by the app from clouds, rain, temperature | | | one table for all sources |
| "Feels like" | computed by the app (published formulas) | | | |
| City search | GeoNames in the app | size only | OK (CC BY 4.0) | names in seven languages, size |
| Time zone of a place | GeoNames has it | | OK | N-60: Open-Meteo's offset now corrects phones with old zone data; a new way is needed |
| Elevation | GeoNames has it | | OK | |
| 30-year averages | NASA POWER; ACIS for the U.S. | Regina, Bismarck | OK | |
| Records | Environment Canada, ACIS | yes | OK | |
| What was forecast | kept by the app from the first day | | | PacIOOS keeps GFS runs |
| Warnings Canada, U.S. | as today | | OK | |
| Warnings Europe | as today | | OK with duties, see below | |
| Warnings Brazil | INMET, CAP feed | feed answers | OK with credit (its own notice) | an idea, not asked for |
| Indonesia (BMKG) | works to the village | Jakarta | **NO** without written permission: their terms of use, 4.2, name third-party apps and commercial use | |
| Sun, Moon, dark sky, solunar | computed in the app | | | nothing changes |

**Found for the app of today (N-81).** MeteoAlarm's terms (read in a browser, last updated 2024-03-15), section 5, ask of everyone who passes warnings on: the name of the issuing service (or "EUMETNET – MeteoAlarm" for several countries), the time of issue, a LINK to www.meteoalarm.org, and a disclaimer word for word: "Time delays between this website and the www.meteoalarm.org website are possible. For the most up-to-date awareness information as published by the participating National Meteorological and Hydrological Services, please refer to www.meteoalarm.org." The app has a sentence of its own on the licences page and no link. They also ask for a delay under five minutes on average and ten at most; the app asks every 15 minutes, which Android does not allow to be shorter.

**Answers to the open questions above.** 1: no letter is needed for the licence; MET Norway's proxy rule stays the one doubt. 3: solved (SILAM, ECMWF). 4: BMKG no; INMET warnings yes; AEMET (needs a key) not read.
**Still open:** FMI's limit today; ECMWF's "registered users only"; whether MET Norway sees a small paid app as low-volume; ACIS states free use for the public but no licence text was found; loads on the two university servers.
