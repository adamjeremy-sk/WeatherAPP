# A server of our own with Open-Meteo's code: what is known before the rehearsal
Read on 2026-12-30 from web pages, through a tool that sums them up; **nothing has been run yet**. The rehearsal (ACTION_PLAN R8.3) checks each line. Adam's hardware and network are not written here, as this repo is public: see `orchestration/PRIVATE_NOTES.md` in the claude.ai Project.

## From Open-Meteo's own pages
| Point | What it says | Page |
|---|---|---|
| May a sold app use it? | Self-hosting is for non-commercial and commercial use. The data is CC BY 4.0 (credit). The code is AGPL-3.0: whoever runs a changed version as a service must offer its source, so run it unchanged | [getting-started](https://github.com/open-meteo/open-meteo/blob/main/docs/getting-started.md) |
| Computer | A processor with SIMD such as AVX2; 8 GB of memory, better 16; 100 GB or more, best NVMe | same |
| Start | `docker volume create --name open-meteo-data`, then `docker run -d --rm --name open-meteo -v open-meteo-data:/app/data -e REMOTE_DATA_DIRECTORY=https://openmeteo.s3.amazonaws.com/data/ -e CACHE_SIZE=8GB -p 127.0.0.1:8080:8080 ghcr.io/open-meteo/open-meteo` | same |
| Data | Fetched from their public storage when asked for, and kept in a cache; it looks for new runs about every two minutes. Copying whole models with `sync` is the other way | same, and `docs/sync-command.md` |
| Speed | Generally slower than their free service; worth it for many repeated requests | same |
| Models in the public storage | GFS, GEM, ECMWF IFS 0.25°, CMA GRAPES, CAMS air quality (world and Europe), ERA5 and ERA5-Land | [open-data](https://github.com/open-meteo/open-data) |
| Not in it | Ensemble models, so **not GEFS** | same |
| City search | The service's data is CC BY-NC (not for a sold app), its code AGPL, its source GeoNames (CC BY 4.0): build our own | [geocoding-api](https://github.com/open-meteo/geocoding-api) |

In QEMU use KVM and `-cpu host`: the default processor model has no AVX2.

## What the app asks for today (from the code, 2026-12-30)
| Service | For | On the server? |
|---|---|---|
| `api.open-meteo.com/v1/forecast` | the forecast (8 days), UV index and visibility from the best match, the charts (past days, 16 days) | to be tried; the pages do not name UV index or visibility |
| `ensemble-api…/v1/ensemble` | GEFS | no; fetch from NOAA ourselves, or drop it: **Adam decides** |
| `previous-runs-api…/v1/forecast` | the chart "How good was the forecast?" (`*_previous_day1`) | unknown, the pages do not say |
| `archive-api…/v1/archive` | 30-year averages (`era5_seamless`) | to be tried; ERA5 is there, 5 to 7 days late |
| `air-quality-api…/v1/air-quality` | `us_aqi` | to be tried; CAMS is there |
| `geocoding-api…/v1/search` | city search | our own from GeoNames |

## The rehearsal is done when
1. Every request above, with the app's exact parameters, is answered or has a decision; the answers are compared with Open-Meteo's for the same places and hours.
2. The time of a first and of a repeated request, the memory, the disk and the monthly download are measured.
3. It comes back by itself after a restart and a power cut, and says so when its data is old.
4. The recipe (commands, versions, settings) stands in this folder and a second, empty machine was set up from it alone.

## Before 1.1.1 is out
- An address on a domain of Adam's, so that the server can move without an update of the app. 1.0.0 and 1.1.0 go on asking Open-Meteo until people update.
- Way in from outside: Cloudflare Tunnel was proposed (free, no open ports; Cloudflare then sees the traffic). Its terms and those of the internet provider for a server at home are not read yet.
- What the app does when the server is down (a standby was proposed).
- The server receives people's places: privacy policy and Data safety form, with Adam's yes. Decide what is logged.
- The server's machine apart from any machine where agents work; no signing keys there.
