# Website changes waiting for Adam
Adam decided on 2026-12-15 that the root `*.html` pages (the live website) are not changed while he is away. Each gate that would change what a page says adds its wording here. At the next release Adam approves or edits it; then the Orchestrator applies it to the pages, together with the changelog for the new version.

Format: gate, page, then the proposed text (or the change in one line).

## Pending
- **R2.2 and R3.12, licenses.html**: the entry "Moon position tables" with the MIT text, exactly as in `app/src/main/assets/pages/licenses.md`; and "(ΔT)" instead of the raw "($\Delta$T)" in two places.
- **R3.12 and R3.16, privacypolicy.html**: take over the four changed passages of `app/src/main/assets/pages/privacypolicy.md` (compare with `docs/sources/info-pages-md/privacypolicy.md`): the date, "at a glance" (MeteoGate and MeteoAlarm), section 6.1 (the storage host of the warnings), and the passage that the info screens are bundled with the app and make no network request. The website must keep a sentence for people who still run 0.9.0 or older ("Up to version 0.9.0 these screens load from weatherapplibre.ca").
- **Rule from now on (D9)**: when a root page changes, its page in `app/src/main/assets/pages/` changes in the same commit; `InfoPageSyncTest` checks headings and links only, not the body text.
- **R2 and R3.6, roadmap.html**: the lines "Astronomical Accuracy 10/10" and "all strings externalized" are true only once these gates are done. Leave them until the next release, then reword them to what the tests show (wording follows with R2.8).
- **R2.6, licenses.html** (~line 405): add the IERS leap-second list beside the ΔT polynomials, with the text of `app/src/main/assets/pages/licenses.md`.
- **R5.5, usermanual.html** ("Interacting with Forecasts"): the 7-day list has no hourly values. Take over the sentence of `app/src/main/assets/pages/usermanual.md`: "Tap any day in the 7-Day Forecast list to expand it and view detailed daily metrics for that date. The Hourly page shows the next 36 hours."
