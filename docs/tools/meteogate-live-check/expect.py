# Independent of the app: lists whole countries without any level filter and works out which warnings hold each place.
import sys,json,urllib.request,urllib.error,datetime as d,random,time,os,concurrent.futures as cf
random.seed(5); now=d.datetime.now(d.timezone.utc).replace(microsecond=0)
F=lambda t:t.strftime('%Y-%m-%dT%H:%M:%SZ'); n=0
def get(u):
    global n
    for k in range(12):
        try:
            n+=1; r=urllib.request.urlopen(u,timeout=60); b=r.read(); return json.loads(b) if b else None
        except urllib.error.HTTPError as e:
            if e.code!=429 and e.code<500: raise
            time.sleep(2)   # another exit address of this network may still have allowance
        except Exception: time.sleep(2)
    raise SystemExit('gave up '+u.split('?')[0])
def ring(x,y,r):
    c=False
    for a,b in zip(r,r[1:]+r[:1]):
        if (a[1]>y)!=(b[1]>y) and x<(b[0]-a[0])*(y-a[1])/(b[1]-a[1])+a[0]: c=not c
    return c
def polys(g): return g['coordinates'] if g['type']=='MultiPolygon' else [g['coordinates']]
def inside(x,y,g): return any(ring(x,y,p[0]) and not any(ring(x,y,h) for h in p[1:]) for p in polys(g))
def point(g):
    p=max(polys(g),key=lambda p:len(p[0]))[0]; xs=[a[0] for a in p]; ys=[a[1] for a in p]
    for _ in range(400):
        x,y=random.uniform(min(xs),max(xs)),random.uniform(min(ys),max(ys))
        if inside(x,y,g): return y,x
CAP={'UK':(51.51,-0.13),'DE':(52.52,13.405),'BE':(50.85,4.35),'NL':(52.37,4.9),'IE':(53.35,-6.26),'IT':(41.9,12.5),'ES':(40.4168,-3.7038),'FR':(48.8566,2.3522),'GR':(37.98,23.73),'NO':(59.91,10.75),'PL':(52.23,21.01),'RO':(44.43,26.1),'CZ':(50.08,14.43),'AT':(48.2,16.37),'PT':(38.72,-9.14),'HR':(45.81,15.98),'SE':(59.33,18.07)}
out=[]
for cc in sys.argv[2:]:
    n=0; feats=[]; W=d.timedelta(minutes=1439); to=now+d.timedelta(minutes=2); act=f'{F(now)}/{F(now+d.timedelta(hours=23))}'
    OLD=json.load(open(os.environ['REUSE']))['places'] if os.environ.get('REUSE') else None
    lang='&language=de-DE' if cc=='DE' else ''
    for i in range(5):
        base=f'https://api.meteogate.eu/warnings/collections/warnings/locations/{cc}?datetime={F(to-W)}/{F(to)}&active={act}{lang}&page='
        j=get(base+'1'); to-=W
        if not j: continue
        mark=len(feats); feats+=j['features']; P=j['metadata']['total_pages']
        with cf.ThreadPoolExecutor(6) as ex:
            for q in ex.map(lambda p:get(base+str(p)),range(2,P+1)): feats+=(q or {'features':[]})['features']
        key=lambda f:tuple(f['properties'].get(k) for k in('alertId','indexInfo','indexArea','indexFeature','hubLanguage'))
        W_=len({key(f) for f in feats[mark:]})
        if W_!=j['metadata']['total_count']: print(cc,'window',i,'INCOMPLETE',W_,'of',j['metadata']['total_count'],'(pages moved while they were read): run again',flush=True)
        print(cc,'window',i,'pages',P,'total',j['metadata']['total_count'],flush=True)
    live=[f for f in feats if not f['properties'].get('supersededAt')]
    shape,msg={},{}
    def link(f,rel,typ=None):
        for l in f['links']:
            if l.get('rel')==rel or (typ and l.get('type')==typ): return l['href']
    def exact(f):
        if f['properties']['geometryType']!='bbox': return f['geometry']
        u=link(f,'geometry'); k=u.split('?')[0]
        if k not in shape: shape[k]=get(u)['geometry']
        return shape[k]
    def cap(f):
        u=link(f,'json','application/json'); k=u.split('?')[0]
        if k not in msg: msg[k]=get(u)
        return msg[k]
    lev=lambda f:json.dumps(f['properties'].get('awareness_level') or f['properties'].get('awarenessLevel') or '')
    warn=[f for f in live if '1; ' not in lev(f)]
    pts=[(f'{cc}-capital',*CAP[cc])]
    seen=set(); random.shuffle(warn)
    # one place in each of up to 14 different warnings, the severe ones first
    for f in sorted(warn,key=lambda f:('4;' not in lev(f),'3;' not in lev(f))):
        if len(pts)>=15: break
        a=f['properties']['alertId']
        if a in seen: continue
        seen.add(a); p=point(exact(f))
        if p: pts.append((f'{cc}-{len(pts)}',*p))
    if OLD: pts=[(o['name'],o['lat'],o['lon']) for o in OLD if o['cc']==cc]
    for name,la,lo in pts:
        hit={}
        for f in live:
            if not inside(lo,la,f['geometry']): continue
            if not inside(lo,la,exact(f)): continue
            hit.setdefault(f['properties']['alertId'],[]).append(f)
        al=[]
        for a,fs in hit.items():
            c=cap(fs[0]); lv=0; ex=[]
            for f in fs:
                i=c['info'][f['properties']['indexInfo']]
                v=[q['value'] for q in i.get('parameter',[]) if q['valueName']=='awareness_level']
                if d.datetime.fromisoformat(i['expires'].replace('Z','+00:00'))>now: lv=max(lv,int(v[0][0]) if v else 9)
                ex.append(i['expires'])
            al.append(dict(id=c['identifier'],level=lv,msgType=c.get('msgType'),sent=c['sent'],expires=max(ex),refs=c.get('references'),event=c['info'][fs[0]['properties']['indexInfo']].get('event')))
        out.append(dict(name=name,cc=cc,lat=la,lon=lo,alerts=al))
    print(cc,'features',len(feats),'live',len(live),'not green',len(warn),'levels',sorted({lev(f) for f in live}),'requests',n,flush=True)
json.dump(dict(at=F(now),places=out),open(sys.argv[1],'w'),ensure_ascii=False,indent=1)
for o in out: print(o['name'],round(o['lat'],3),round(o['lon'],3),[(a['id'][-14:],a['level'],a['msgType'],a['event'][:30]) for a in o['alerts'] if a['level']!=1])
