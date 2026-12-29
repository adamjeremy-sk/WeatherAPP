# The film in portrait (47 s, 1080 x 1920, 60 pictures a second)
Made on 2026-12-29 for YouTube and Google Ads. The scenes, their times and the music are those of `../film-0.11.0/`; the app's pictures are of version 1.0.0 ("30-year average"). Not a crop: every scene is laid out for the tall picture.

| File | What it is |
|---|---|
| `bg_portrait.py` | the prairie behind the phone, from `sky.js` of adamjeremy-sk.ca (94 s for all) |
| `film_portrait.py` | the film: `still <seconds> ...` draws single pictures, `<from> <to> <file>` a part |

## How to make it again, about 15 minutes
1. The app's pictures lie on Adam's computer, `evidence/film-app-pictures-1.0.0.tgz` (13 screens, globe, warning, solunar, charts, the played day). Unpack to `/home/claude/shots`. **With them steps 2 to 4 are not needed.**
2. Else draw them with `../website-screenshots/` in a throwaway clone: `VideoScreens` with the recordings `evidence/r7video.tgz` at 2026-12-28 17:10:50, and `WebsiteScreens.a .e .l`, `ChartScreens`, `Film.playTheDay` with `evidence/shots2-1.tgz` and `shots2-2.tgz` at 2026-12-28 01:15:00, both America/Regina (`gwtime`).
3. Since 1.0.0 the tool needs two changes there: leave `Wanted.kt` out (it calls code that is gone), and in `Screens.kt` replace the wait for `R.string.chart_loading` by `settle(80)`.
4. The charts ask for two more answers than were recorded, `climate-daily` and `metar`: fetch the lines that appear in `wanted.txt`.
5. Fonts: `o400.ttf`, `o600.ttf`, `o800.ttf` from `website/fonts/overpass.woff2` with fontTools' instancer (needs `brotli`).
6. `python3 bg_portrait.py`, stills, then two parts at once (0 to 21, 21 to 47), joined with `ffmpeg -f concat`; the sound is copied from the landscape film.
7. `flicker.py` with a small picture (90 x 160), else it runs out of memory.
