# Checking the app's European alerts against the live MeteoGate service
Used on 2026-12-22 for gate R3.16. Nothing here is part of the app or its tests. No API key is used.

1. `python3 -I expect.py e1.json GR NO FR` lists whole countries without a level filter, and works out, with code that shares nothing with the app, which warnings hold the capital and up to 14 places inside different warnings. Germany is read in one language only (`de-DE`).
2. Copy `MeteoGateLiveCheckTest.kt.txt` as `MeteoGateLiveCheckTest.kt` into `app/src/test/java/com/weatherapp/libre/alerts/` of a throwaway clone and run it alone, at once, with `LIVE_RUN=e1 LIVE_PLACES=e1.json LIVE_CACHE=c1` and `--rerun`. It runs the real provider and client; `e1.requests.txt` lists the requests. Never commit it: it uses the network.
3. `python3 cmp.py e1 e1` lists every difference.
4. For the second sync, 15 minutes later: `REUSE=e1.json python3 -I expect.py e4.json GR NO FR`, then step 2 with the same `LIVE_CACHE`.

The paths `/home/claude/live/` are the workspace folder of that day. The free allowance is 50 requests an hour for each address.

## Results of 2026-12-22, 02:43 to 03:17 UTC (code: R3.16 fix 4)
| Run | Countries | Places equal | Warnings | Requests of the app |
|---|---|---|---|---|
| First sync | GR, NO, FR | 29 of 29 | 36 | 18 |
| First sync | IT, ES, PL, RO, CZ, AT | 48 of 48 | 30 | 44 (Spain: 57 pages, 12 requests) |
| First sync | DE | 15 of 15 | 36 | 24 (137 pages; about 200 kB each) |
| Second sync, 22 to 33 minutes later | GR, NO, FR, IT, ES, PL | 74 of 74 | 65 | 6, one a country |

All warnings that evening were yellow. Do this again on a day with orange or red ones.

## Results of 2026-12-23, 10:50 to 11:12 UTC (code: R3.16 fix 8, as merged)
| Run | Countries | Places equal | Warnings | Remark |
|---|---|---|---|---|
| First sync | GR, NO, FR, ES, PL | 46 of 47 | 40 | the one difference is a real French flood warning that `expect.py` missed: pages move while they are read, it says "INCOMPLETE" then |
| First sync | DE | 15 of 15 | 29 | 45 requests in all |

At 09:00:26 UTC that day France replaced all its warnings, and listed the new ones only some minutes later. A check in such minutes finds nothing in France; that is the service.
