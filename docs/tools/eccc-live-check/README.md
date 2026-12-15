# Checking the app's alerts against the real ECCC server
Used on 2026-12-15 for gate R1.6. Nothing here is part of the app or its tests.

1. `python3 expect.py 2026-12-11T13:00:00 exp-2026-12-11T13:00:00Z.json` downloads the CAP files of the 24 hours before that moment (UTC, at most 30 days ago) and works out, with code that shares nothing with the app, which alerts are in force at 30 towns and at one point in every area named in those files.
2. Copy `LiveReplayTest.kt.txt` as `LiveReplayTest.kt` into `app/src/test/java/com/weatherapp/libre/alerts/` of a throwaway clone, and run it alone with `LIVE_AT=2026-12-11T13:00:00Z` (several moments: separate them with commas). It runs the real `EcccProvider` and `GlobalAlertCache` as if it were that moment. Never commit it: it uses the network.
3. `python3 cmp.py app-<moment>.tsv 10 exp-<moment>.json` lists every difference.

The paths `/home/claude/live/` in the scripts are the workspace folder used that day.
Do this again in summer. No `LAND` file (tornado, severe thunderstorm) existed in the 30 days checked, so that folder is covered only by ECCC's documentation and by a test with a renamed file.
