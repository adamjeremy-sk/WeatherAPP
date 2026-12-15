# ECCC CAP fixtures
Real alert files from the ECCC Datamart, copied byte for byte on 2026-12-15. Do not edit them.

Data Source: Environment and Climate Change Canada

The two `T_WSCN16` files are the same special weather statement for the City of Edmonton, office CWWG, 2026-12-11. The `T_WWCN12` file is one message with two parts, Manitoba, office CWWG, 2026-12-06. The `T_WZCN90` and `T_WWCN13` files are warnings for places in Quebec that another office files:

| File | Content | Source address |
|---|---|---|
| `T_WZCN90_C_CWTO_202611270508_2425770882.cap` | Gatineau: yellow freezing rain warning in effect, filed by Ontario's office. Sent 2026-11-27T05:12:38Z | `https://dd.weather.gc.ca/20261127/WXO-DD/alerts/cap/20261127/CWTO/05/T_WZCN90_C_CWTO_202611270508_2425770882.cap` |
| `T_WWCN13_C_CWHX_202612010848_3580549950.cap` | Îles-de-la-Madeleine: yellow wind warning in effect, filed by the Atlantic office. Sent 2026-12-01T08:51:25Z | `https://dd.weather.gc.ca/20261201/WXO-DD/alerts/cap/20261201/CWHX/08/T_WWCN13_C_CWHX_202612010848_3580549950.cap` |
| `T_WWCN12_C_CWWG_202612062011_3168462660.cap` | York: yellow blizzard warning in effect. Churchill: ended. Sent 20:15:53Z | `https://dd.weather.gc.ca/20261206/WXO-DD/alerts/cap/20261206/CWWG/20/T_WWCN12_C_CWWG_202612062011_3168462660.cap` |
| `T_WSCN16_C_CWWG_202612111101_1316540761.cap` | In effect, sent 11:02:59Z | `https://dd.weather.gc.ca/20261211/WXO-DD/alerts/cap/20261211/CWWG/11/T_WSCN16_C_CWWG_202612111101_1316540761.cap` |
| `T_WSCN16_C_CWWG_202612111207_2631549975.cap` | Ended, sent 12:07:55Z | `https://dd.weather.gc.ca/20261211/WXO-DD/alerts/cap/20261211/CWWG/12/T_WSCN16_C_CWWG_202612111207_2631549975.cap` |
