# The pictures of the ad and the YouTube thumbnail
Made on 2026-12-29 for the Google Ads app campaign: ten ideas, each laid out for landscape (1200 x 628) and portrait (1200 x 1500), and one thumbnail (1080 x 1920) for the portrait film.

| File | What it is |
|---|---|
| `ads.py` | draws all twenty into `ads/`, and a sheet of each shape to look at (`sheet-*.jpg`) |
| `ads_extra.py` | one square (1200 x 1200) and one tall portrait (1080 x 1920), which Google Ads also asks for |
| `thumb.py` | the thumbnail |
| `bgl.py`, `bgp.py` | the landscape backgrounds, and two more tall ones |

## How to make them again, a few minutes
1. Set up `../film-portrait/` first (its steps 1, 5 and 6 up to the backgrounds): these scripts use its parts and lie in the same folder.
2. Landscape backgrounds `bgl/<name>-000.jpg` (1920 x 1080: blue, dark, dawn, day, dusk, eve, gold, night) and two more tall ones, `bgp/day` and `bgp/dark`, come from `bgl.py` and `bgp.py`, with the same `sky.js` as `bg_portrait.py`; make the folders `bgl/`, `bgp/` and `ads/` first.
3. The dark sky screen is `evidence/google-play-0.11.0/8-dark-sky.png` on Adam's computer.
4. `python3 ads.py`, look at the sheets, `python3 thumb.py`.

Finished pictures: `evidence/google-ads-1.0.0/` on Adam's computer. After 1.1.1 they need new app pictures: the header still names Open-Meteo.
The words must stay true to the store listing, in Canadian English.
