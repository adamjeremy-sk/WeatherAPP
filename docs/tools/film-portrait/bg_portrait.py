import sys
S='/home/claude/personal-site/'; j=open(S+'sky.js').read()
def r(a,b):
    global j; assert j.count(a)==1,(a[:60],j.count(a)); j=j.replace(a,b)
r('const horizon = () => H * (lifted ? 0.355 : W < 700 ? 0.66 : 0.6);','const horizon = () => 1400;')
r('W = innerWidth; H = innerHeight; scale = Math.min(devicePixelRatio || 1, 2);','W = 1080; H = 1920; scale = 1;')
r('back.width = Math.min(360, W);','back.width = 540;')
r('const u = Math.min(H * 0.05, W * 0.075), x = W * (W < 700 ? 0.62 : 0.78)','const u = 56, x = 850')
r('l.fillText("GPL", x + 1.1 * u, f - 3.35 * u);','')
r('x = W * 0.42 - (W * 0.42 + 60) * f','x = 420 - (420 + 60) * f')
r('for (let i = 0; i < W / 7; i++) {','for (const [base, big] of [[1560, 1.1], [1730, 1.7], [1925, 2.4]]) for (let i = 0; i < W / (7 * big); i++) {')
r('const x = i * 7 + rnd() * 7, h = 26 + rnd() * 44, lean = (rnd() - 0.4) * 14, top = H - h;','const x = i * 7 * big + rnd() * 7, h = (26 + rnd() * 44) * big, lean = (rnd() - 0.4) * 14 * big, top = base - h;')
r('l.lineWidth = 1.6; l.beginPath(); l.moveTo(x, H);','l.lineWidth = 1.6 * big; l.beginPath(); l.moveTo(x, base + 140);')
r('l.ellipse(x + lean * (1 - e * 0.13) + (e % 2 ? 2.4 : -2.4), top + e * 4, 2, 4,','l.ellipse(x + lean * (1 - e * 0.13) + (e % 2 ? 2.4 : -2.4) * big, top + e * 4 * big, 2 * big, 4 * big,')
r('live: true, set,','live: true, raw: (m, t) => { minute = m; now = at(m); tick = t; drawSky(t); drawLand(); }, set,')
r('requestAnimationFrame(loop);\n    if (calm','return;\n    if (calm')
r('setInterval(() => { if (api.live && nowMinute() !== minute) api.now(); }, 5000);','') # the clock of the site would draw the sky of now between two pictures
r('const tint = s.sun.alt > 8 ? "255 255 255" : s.sun.alt > 0 ? "255 226 196" : "240 150 140", u','const mix = (a, c, k) => a.map((v, i) => Math.round(v + (c[i] - v) * Math.max(0, Math.min(1, k)))), tint = mix(mix([240, 150, 140], [255, 226, 196], (s.sun.alt + 1.5) / 4), [255, 255, 255], (s.sun.alt - 4) / 7).join(" "), u')
r('`rgb(255 190 110 / ${0.75 * a + 0.1})`','`rgb(255 190 110 / ${(0.75 * a + 0.1) * Math.max(0, Math.min(1, (s.sun.alt + 14) / 7))})`')
open('bg.html','w').write('<!doctype html><meta charset=utf-8><style>body{margin:0;overflow:hidden}canvas{position:absolute;left:0;top:0;width:1080px;height:1920px}</style><canvas id=sky></canvas><canvas id=land></canvas><script>'+j+'</script><script>Sky.start()</script>')
SETS={'night':(lambda i:(81,i*.0035),118),'play':(lambda i:(81+i*1440/352,i*.0016),353),'dusk':(lambda i:(1031+i*.05,i*.0009),160),'blue':(lambda i:(1052+i*.06,i*.0009),148),'gold':(lambda i:(986+i*.16,.05+i*.0009),104),
 'day':(lambda i:(900,.02),1),'eve':(lambda i:(1086,.1),1),'dawn':(lambda i:(515+i*.12,.08+i*.0009),86),'lake':(lambda i:(1066+i*.05,.15+i*.0009),68)}
from playwright.sync_api import sync_playwright
import time
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); g=b.new_page(viewport={'width':1080,'height':1920}); g.goto('file:///home/claude/filmp/bg.html'); g.wait_for_timeout(500); t0=time.time()
    for n in (sys.argv[1:] or SETS):
        f,c=SETS[n]
        for i in range(c if not n.startswith('-') else 1):
            m,t=f(i); g.evaluate(f'Sky.raw({m},{t})'); g.screenshot(path=f'bg/{n}-{i:03d}.jpg',type='jpeg',quality=93)
        print(n,c,round(time.time()-t0,1),flush=True)
    m,t=SETS['lake'][0](34); g.evaluate("document.getElementById('land').style.display='none'"); g.evaluate(f'Sky.raw({m},{t})'); g.screenshot(path='bg/skyonly.png')
    b.close()
