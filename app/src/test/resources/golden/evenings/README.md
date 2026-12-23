# Sun times by solar noon, from the independent model
`evenings.txt` was made on 2026-12-21 for gate R2.12 with `docs/sources/r2-reference/oracle/oracle.py`, the independent Python model of the Sun (not app code; within 31 s of the U.S. Naval Observatory on 28 files). Never edit it by hand and never compute a value with the app.

One line per place and date. Times are UTC, `-` means that the event does not happen. Every dawn and sunrise is the last one before that date's solar noon, every sunset and dusk the first one after it (at most 24 h away, and only when the Sun is above the limit at noon). 6, 12 and 18 are the civil, nautical and astronomical limits. `noonAlt` is the Sun's true altitude in degrees at solar noon.

Made from the root of the repository with
`sed -n '/^~~~python/,/^~~~$/p' app/src/test/resources/golden/evenings/README.md | grep -v '^~~~' | (cd docs/sources/r2-reference/oracle && python3 -B -)`

~~~python
from oracle import *
from zoneinfo import ZoneInfo
UTC = dt.timezone.utc
PLACES = [
    ('london', 51.5074, -0.1278, 'Europe/London', [('2026-05-15', 12), ('2026-07-20', 13)]),
    ('reykjavik', 64.1466, -21.9426, 'Atlantic/Reykjavik', [('2026-06-13', 18)]),
    ('utqiagvik', 71.2906, -156.7886, 'America/Anchorage', [('2026-05-08', 5), ('2026-07-30', 9), ('2026-12-20', 2)]),
    ('stjohns', 47.5615, -52.7126, 'America/St_Johns', [('2026-06-19', 4)]),
    ('urumqi', 43.8256, 87.6168, 'Asia/Shanghai', [('2026-06-20', 3)]),
    ('heihe', 50.2446, 127.5284, 'Asia/Shanghai', [('2026-05-26', 6)]),
    ('toronto', 43.6532, -79.3832, 'America/Toronto', [('2026-03-07', 3), ('2026-10-31', 3)]),
]
def midnight(date, zone):
    return jd(dt.datetime(date.year, date.month, date.day, tzinfo=ZoneInfo(zone)).astimezone(UTC))
def noon(alt, start, end):
    steps = int(round((end - start) * 288))
    best = max((start + i / 288 for i in range(steps + 1)), key=alt)
    a, b = best - 1 / 144, best + 1 / 144
    while b - a > 1 / 86400:
        c, d = a + (b - a) / 3, b - (b - a) / 3
        if alt(c) < alt(d): a = c
        else: b = d
    return (a + b) / 2
def text(j):
    return '-' if j is None else (todt(j) + dt.timedelta(seconds=0.5)).strftime('%Y-%m-%dT%H:%M:%SZ')
print('# city lat lon zone date noonAlt noon sunrise sunset dawn6 dusk6 dawn12 dusk12 dawn18 dusk18')
for city, lat, lon, zone, spans in PLACES:
    alt = lambda j: sunalt(j, lat, lon)
    for first, days in spans:
        for i in range(days):
            date = dt.date.fromisoformat(first) + dt.timedelta(days=i)
            start = midnight(date, zone)
            n = noon(alt, start, midnight(date + dt.timedelta(days=1), zone))
            cells = []
            for limit in (-0.8333, -6, -12, -18):
                found = cross(lambda j: alt(j) - limit, n - 1, n + 1, 1 / 1440) if alt(n) > limit else []
                cells.append(text(max((x for x, rising in found if rising and x < n), default=None)))
                cells.append(text(min((x for x, rising in found if not rising and x > n), default=None)))
            print(city, lat, lon, zone, date, '%.2f' % alt(n), text(n), *cells)
~~~
