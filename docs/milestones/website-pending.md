# Website changes waiting for Adam
Adam decided on 2026-12-15 that the root `*.html` pages (the live website) are not changed while he is away. Each gate that would change what a page says adds its wording here. At the next release Adam approves or edits it; then the Orchestrator applies it to the pages, together with the changelog for the new version.

Format: gate, page, then the proposed text (or the change in one line).

## Pending
- **R2.2, licenses.html** (required by the MIT licence of the source; new entry): "**Moon position tables.** The periodic terms of the Moon's longitude, latitude and distance come from Jean Meeus, *Astronomical Algorithms*, chapter 47, in the transcription of the astronomia package. Copyright (c) 2013 Sonia Keys, 2016 commenthol. MIT License: https://github.com/commenthol/astronomia"
- **R2 and R3.6, roadmap.html**: the lines "Astronomical Accuracy 10/10" and "all strings externalized" are true only once these gates are done. Leave them until the next release, then reword them to what the tests show (wording follows with R2.8).
- **R3.16, privacypolicy.html**: European alerts. The page should also say that the app downloads the shapes and texts of warnings from MeteoAlarm's own storage (meteo.fra1.digitaloceanspaces.com). That host sees the phone's IP address and which files were downloaded, not the coordinates (final wording follows with R3.16).
