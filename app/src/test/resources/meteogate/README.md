# Live MeteoGate responses, 2026-12-21 (gate R3.16)
Recorded by the Orchestrator from `https://api.meteogate.eu/warnings/collections/warnings/locations/{GR,NO,FR}?datetime=<23.9 h ago>/<now>&active=<now>/<+23 h>&page=<n>` without an API key; time in `RETRIEVED.json`. Data: MeteoAlarm (EUMETNET) and the national weather services, CC BY 4.0. The only change: the signed query (`?AWSAccessKeyId=…`) is cut from every link.
- `<CC>_page<n>.json`: the pages. `<CC>_<uuid>.json`: the CAP message behind a `json` link. `<CC>_<uuid>.geojson`: the exact shape behind a `geometry` link. Only those whose bounding box holds one of the places below are saved.
- `expected.py` (shares nothing with the app) writes `expected.json`: the warnings that cover Mytilene, Thessaloniki, Honningsvag, Oslo, Annecy and Paris.
The service (its OpenAPI file, `https://api.meteoalarm.org/edr/v1/docs/openapi.yaml`, and tests of 2026-12-21):
- `datetime` is required and means "sent within", less than 24 hours; `active` means "in force within"; `language` filters by exact tag; 100 features a page (`metadata.total_pages`); no result is HTTP 204 without a body; no compression.
- Measured the same day: a window that ends in the future is answered as any other; only a window longer than 24 hours, or with nothing in it, gives 204. `datetime` filters on the CAP `sent` time, not on `hubTime`, which can be 41 minutes later. Page order is stable, pages do not overlap, and the distinct (alertId, indexInfo, indexArea, indexFeature, hubLanguage) are `total_count`. A superseded feature has `supersededAt`, `supersedeType` ("update") and `supersededByAlertId`.
- One feature per area AND language of a warning. `geometry` is a bounding box when `geometryType` is `bbox`; the link with rel `geometry` has the exact shape. A warning replaced by a later one has `supersededAt`.
- Country ids are those of `/locations`: the United Kingdom is `UK`, Albania is not served.
- Links are signed: the query changes at every request, the path does not.
- Size that day, five 24-hour windows: Germany 5456 features (55 pages of about 210 kB; 682 per language), Spain 3402, Italy 772, France 140, Greece 66, Norway 34.
