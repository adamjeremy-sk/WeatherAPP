# U.S. Naval Observatory rise, set, transit and civil twilight times
Golden reference data: published values, never edited, never computed by the app (AGENTS.md rules 23 and 24).

- Source: U.S. Naval Observatory API, `https://aa.usno.navy.mil/api/rstt/oneday?date=<date>&coords=<lat,lon>&tz=0`. A U.S. government work.
- Retrieved: 2026-12-21. Each `usno_rstt_<city>_<date>.json` is saved unchanged; it is a byte-for-byte copy of the file of the same name in `docs/sources/r2-reference/usno-rstt/`.
- Content: rise, set, upper transit and civil twilight of the Sun and the Moon, in UT, rounded to the minute. The API takes no elevation.
- Places: Ottawa (45.4215, -75.6972), Halifax (44.6488, -63.5752), Vancouver (49.2827, -123.1207), Calgary (51.0447, -114.0719), Sydney (-33.8688, 151.2093), Quito (-0.1807, -78.4678), Reykjavik (64.1466, -21.9426).
- Dates (UT days): 2026-03-20, 2026-06-21, 2026-11-12, 2026-12-21.
- Reader: `UsnoRiseSet.kt` in the test package `com.weatherapp.libre.golden`.
