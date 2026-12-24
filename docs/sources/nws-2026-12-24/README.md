# U.S. National Weather Service: recorded answers, 2026-12-24 16:47 to 16:49 UTC
Source: `https://api.weather.gov/alerts/active` (GeoJSON), public domain (https://www.weather.gov/disclaimer). Never edit the files; tests read them.

- `point_*.json`: the whole answer of `alerts/active?point=<lat>,<lon>` for one place. `point_regina_out_of_bounds.json` is the answer 400 for a place outside the United States; Anchorage had no alert (200, no features).
- The others: single features picked from the full list of that minute (842 alerts), with the list's own frame around them.

What was seen in the full list, counted by event, urgency, `expires`, `ends` and the VTEC code in `parameters.VTEC`:
- 123 of 842 had an `expires` in the past. 26 of these were over; the other 97 were in force, with an `ends` in the future. `expires` is when the message is replaced, `ends` when the event ends.
- 61 had no `ends`: mostly flood warnings that hold until further notice.
- 26 were over but still listed, and one was about to run out: the VTEC action was `UPG` (replaced by another, 24), `CAN` (cancelled, 2) or `EXP` (1). The first two came with `urgency` Past. **`EXP` does not mean over:** it says that the event is about to run out and can come before its end (the last message of `tornado_whole_life.json`: 8 minutes before, urgency Immediate, severity Extreme). Such a message is in force until `ends`. None had `messageType` Cancel.
- No alert in the list names another one of the list in `references`; an update names messages that are gone.
- 119 of 585 VTEC events were spread over several messages, for different zones.
- All texts are English. One message had `status` Test.
- `point=`: 9 places inside the shape of a warning got it, 9 places just outside did not, also inside the same county. A request with 5 decimals was answered too (redirects followed). Without a User-Agent the answer is 403.

Added the same day at 13:05 (`/alerts?event=...`, the messages of the last seven days, over ones included):
- `tornado_whole_life.json`: every message of one Tornado Warning, from the first to its end, in the order in which they were sent. In `/alerts` the end has `messageType` Cancel.
- `emergency_without_code.json`: Local Area Emergency, severity Extreme, without a VTEC code. The texts name private persons and were taken out here; nothing else was changed. The list of events (`/alerts/types`, 111 names) has more of this kind: Civil Emergency Message, Evacuation Immediate, 911 Telephone Outage, Child Abduction Emergency, Blue Alert.
- The highest `tornadoDamageThreat` and `flashFloodDamageThreat` is CATASTROPHIC, the highest `thunderstormDamageThreat` DESTRUCTIVE (https://www.weather.gov/impacts/understanding). Of 60 Flash Flood Warnings and 60 Tornado Warnings of the week none had it.

The place search of the app (geocoding-api.open-meteo.com, same day): San Juan `PR`, Hagåtña and Tamuning `GU`, Charlotte Amalie `VI`, Pago Pago `AS`, Saipan `MP`, all without a country name; Honolulu `US`, "United States".
