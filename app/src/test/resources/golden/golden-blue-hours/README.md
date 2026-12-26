# Golden and blue hour where the Sun turns inside their limits, from an independent model
`hours.txt` was made on 2026-12-24 for gate R6.5 with the Python model below. It is not app code and shares none with it. Never edit the file by hand and never compute a value with the app.

Sources: the declination of the Sun and the equation of time are those of the NOAA Solar Calculator (https://gml.noaa.gov/grad/solcalc/calcdetails.html), which follows Jean Meeus, Astronomical Algorithms, chapters 25 and 28. The hour angle comes from the equation of time, not from the sidereal time as in the app. Added to NOAA's formulas: TT - UTC = 69.184 s (IERS), and the Sun's parallax of 8.794" times the cosine of the altitude. No refraction: the limits are true altitudes.

The limits are those of `LightingDefinitions`: golden hour above -4° to 6°, blue hour above -8° to -4°. The rule is the one of gate R6.5: the morning's period lies between the Sun's lower transit (hour angle 180°) before the date's noon and that noon, the evening's between the noon and the lower transit after it. Each is the time from the first to the last moment there at which the Sun is inside the limits.

Of nine places every 6th and 21st of a month of 2026 is in the file if at least one of its periods begins or ends at a transit: 77 dates. Columns: place, latitude, longitude, zone, date, then start and end in UTC of the golden hour of the morning, the golden hour of the evening, the blue hour of the morning and the blue hour of the evening. `-` means that the Sun is never inside the limits there.

Made from the root of the repository with
`sed -n '/^~~~python/,/^~~~$/p' app/src/test/resources/golden/golden-blue-hours/README.md | grep -v '^~~~' | python3 -I -B -`

~~~python
import datetime as dt
from math import sin, cos, tan, asin, radians as rad, degrees as deg, floor
from zoneinfo import ZoneInfo
UTC = dt.timezone.utc
TT_MINUS_UTC = 69.184
def sun(t):
    # declination in radians and equation of time in minutes, t in seconds since 1970
    jd = 2440587.5 + (t + TT_MINUS_UTC) / 86400
    T = (jd - 2451545) / 36525
    L0 = (280.46646 + T * (36000.76983 + T * 0.0003032)) % 360
    M = rad(357.52911 + T * (35999.05029 - 0.0001537 * T))
    e = 0.016708634 - T * (0.000042037 + 0.0000001267 * T)
    C = sin(M) * (1.914602 - T * (0.004817 + 0.000014 * T)) + sin(2 * M) * (0.019993 - 0.000101 * T) + sin(3 * M) * 0.000289
    om = rad(125.04 - 1934.136 * T)
    lam = rad(L0 + C - 0.00569 - 0.00478 * sin(om))
    eps = rad(23 + (26 + (21.448 - T * (46.815 + T * (0.00059 - T * 0.001813))) / 60) / 60 + 0.00256 * cos(om))
    dec = asin(sin(eps) * sin(lam))
    y = tan(eps / 2) ** 2; l = rad(L0)
    eot = 4 * deg(y * sin(2 * l) - 2 * e * sin(M) + 4 * e * y * sin(M) * cos(2 * l) - 0.5 * y * y * sin(4 * l) - 1.25 * e * e * sin(2 * M))
    return dec, eot
def hour_angle(t, lon):
    return ((t % 86400) / 240 + sun(t)[1] / 4 + lon) % 360 - 180
def altitude(t, lat, lon):
    dec = sun(t)[0]
    a = asin(sin(rad(lat)) * sin(dec) + cos(rad(lat)) * cos(dec) * cos(rad(hour_angle(t, lon))))
    return deg(a) - 8.794 / 3600 * cos(a)
def transit(t, lon, lower):
    for _ in range(8):
        h = hour_angle(t, lon)
        if lower: h = h % 360 - 180
        t -= h * 240
    return t
def bisect(inside, a, b):
    ia = inside(a)
    while b - a > 0.05:
        m = (a + b) / 2
        if inside(m) == ia: a = m
        else: b = m
    return (a + b) / 2
def period(lat, lon, a, b, lo, hi):
    inside = lambda t: lo < altitude(t, lat, lon) <= hi
    ts = [a + (b - a) * i / 1440 for i in range(1441)]
    ins = [inside(t) for t in ts]
    if not any(ins): return None
    i = ins.index(True); j = 1440 - ins[::-1].index(True)
    return (a if i == 0 else bisect(inside, ts[i - 1], ts[i]), i == 0, b if j == 1440 else bisect(inside, ts[j], ts[j + 1]), j == 1440)
PLACES = [
    ('reykjavik', 64.1466, -21.9426, 'Atlantic/Reykjavik'), ('whitehorse', 60.7212, -135.0568, 'America/Whitehorse'),
    ('yellowknife', 62.4540, -114.3718, 'America/Edmonton'), ('tromso', 69.6492, 18.9553, 'Europe/Oslo'),
    ('inuvik', 68.3607, -133.7230, 'America/Inuvik'), ('rovaniemi', 66.5039, 25.7294, 'Europe/Helsinki'),
    ('fairbanks', 64.8378, -147.7164, 'America/Anchorage'), ('helsinki', 60.1699, 24.9384, 'Europe/Helsinki'),
    ('anchorage', 61.2181, -149.9003, 'America/Anchorage')]
def fmt(t): return dt.datetime.fromtimestamp(floor(t + 0.5), UTC).strftime('%Y-%m-%dT%H:%M:%SZ')
print('# place lat lon zone date goldenMorningStart goldenMorningEnd goldenEveningStart goldenEveningEnd blueMorningStart blueMorningEnd blueEveningStart blueEveningEnd')
for name, lat, lon, zone in PLACES:
    for month in range(1, 13):
        for day in (6, 21):
            d = dt.date(2026, month, day); nx = d + dt.timedelta(1); z = ZoneInfo(zone)
            middle = sum(dt.datetime(x.year, x.month, x.day, tzinfo=z).timestamp() for x in (d, nx)) / 2
            noon = transit(middle, lon, False)
            before = transit(noon - 43200, lon, True); after = transit(noon + 43200, lon, True)
            cells = []; turns = 0
            for lo, hi in ((-4, 6), (-8, -4)):
                for a, b in ((before, noon), (noon, after)):
                    p = period(lat, lon, a, b, lo, hi)
                    if p: cells += [fmt(p[0]), fmt(p[2])]; turns += p[1] + p[3]
                    else: cells += ['-', '-']
            if turns: print(name, '%.4f' % lat, '%.4f' % lon, zone, d, *cells)
~~~
