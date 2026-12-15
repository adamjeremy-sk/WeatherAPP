# Independent expectation: which ECCC alerts are active now for each test point. Shares no code with the app.
import re,subprocess,json,datetime as D,concurrent.futures as cf,os,time,sys
B='https://dd.weather.gc.ca'
def get(u):
    for i in range(3):
        r=subprocess.run(['curl','-s','-m','40','-w','\n%{http_code}',u],capture_output=True); b,_,c=r.stdout.rpartition(b'\n')
        if c==b'200': return b.decode('utf-8','replace')
        if c==b'404': return ''
        time.sleep(2)
    raise SystemExit('cannot read '+u)
hr=lambda h:[x for x in re.findall(r'href="([^"?]+)"',h) if not x.startswith('/')]
now=D.datetime.fromisoformat(sys.argv[1]).replace(tzinfo=D.timezone.utc) if len(sys.argv)>1 else D.datetime.now(D.timezone.utc); os.makedirs('caps',exist_ok=True)
files=[]
for d in (now.date(),now.date()-D.timedelta(days=1)):
    day=d.strftime('%Y%m%d'); base=f'{B}/{day}/WXO-DD/alerts/cap/{day}/'
    for o in hr(get(base)):
        for h in hr(get(base+o)):
            t=D.datetime(d.year,d.month,d.day,int(h[:2]),tzinfo=D.timezone.utc)
            if t+D.timedelta(hours=1)<now-D.timedelta(hours=24) or t>now: continue
            for f in hr(get(base+o+h)):
                if f.endswith('.cap') and D.datetime.strptime(f.split('_')[4],'%Y%m%d%H%M').replace(tzinfo=D.timezone.utc)<=now: files.append((o.strip('/'),base+o+h+f,f))
def dl(x):
    p='caps/'+x[2]
    if not os.path.exists(p): open(p,'w').write(get(x[1]))
with cf.ThreadPoolExecutor(4) as ex: list(ex.map(dl,files))
def pip(lat,lon,poly):
    ins=False
    for i in range(len(poly)):
        (a,b),(c,d)=poly[i],poly[i-1]
        if (b>lon)!=(d>lon) and lat<(c-a)*(lon-b)/(d-b)+a: ins=not ins
    return ins
T=lambda s:D.datetime.fromisoformat(s.replace('Z','+00:00'))
SEV={'Extreme':4,'Severe':3,'Moderate':2,'Minor':1}
msgs=[]
for o,u,f in files:
    s=open('caps/'+f).read(); g=lambda k,x=s:(re.search(f'<{k}>([^<]*)',x) or [0,''])[1]
    infos=[]
    for i in re.findall(r'<info>.*?</info>',s,re.S):
        if '<language>en' not in i: continue
        infos.append(dict(ended='AllClear' in i,sev=SEV.get(g('severity',i),0),head=g('headline',i),exp=T(g('expires',i)),polys=[[tuple(map(float,q.split(','))) for q in p.split()] for p in re.findall(r'<polygon>([^<]+)',i)],desc=re.findall(r'<areaDesc>([^<]+)',i)))
    msgs.append(dict(id=g('identifier'),sent=T(g('sent')),refs=[r.split(',')[1] for r in g('references').split()],infos=infos,office=o,file=f))
P='''Regina|Saskatchewan|50.45|-104.617;Saskatoon|Saskatchewan|52.133|-106.67;Edmonton|Alberta|53.546|-113.494;Calgary|Alberta|51.045|-114.072;Fort McMurray|Alberta|56.727|-111.381;Winnipeg|Manitoba|49.895|-97.138;Churchill|Manitoba|58.769|-94.165;Toronto|Ontario|43.653|-79.383;Ottawa|Ontario|45.421|-75.697;Thunder Bay|Ontario|48.382|-89.246;Montreal|Quebec|45.509|-73.588;Quebec|Quebec|46.812|-71.215;Kuujjuaq|Quebec|58.107|-68.419;Halifax|Nova Scotia|44.645|-63.573;Sydney|Nova Scotia|46.135|-60.183;Fredericton|New Brunswick|45.964|-66.643;Moncton|New Brunswick|46.088|-64.778;Charlottetown|Prince Edward Island|46.238|-63.131;St. John's|Newfoundland and Labrador|47.561|-52.713;Gander|Newfoundland and Labrador|48.957|-54.609;Happy Valley-Goose Bay|Newfoundland and Labrador|53.302|-60.326;Vancouver|British Columbia|49.261|-123.114;Victoria|British Columbia|48.428|-123.366;Prince George|British Columbia|53.917|-122.75;Whitehorse|Yukon|60.721|-135.057;Yellowknife|Northwest Territories|62.454|-114.372;Inuvik|Northwest Territories|68.361|-133.73;Iqaluit|Nunavut|63.747|-68.517;Rankin Inlet|Nunavut|62.809|-92.085;Banff|Alberta|51.176|-115.57'''
pts=[(n,a,float(y),float(x)) for n,a,y,x in (l.split('|') for l in P.split(';'))]
# plus one point inside every area that is named in the last day, so that active and ended areas are both hit
prov={'CWTO':'Ontario','CWUL':'Quebec','CWNT':None,'CWVR':None,'CWHX':None,'CWWG':None,'CYQX':'Newfoundland and Labrador'}
SG={'10':'Newfoundland and Labrador','11':'Prince Edward Island','12':'Nova Scotia','13':'New Brunswick','24':'Quebec','35':'Ontario','46':'Manitoba','47':'Saskatchewan','48':'Alberta','59':'British Columbia','60':'Yukon','61':'Northwest Territories','62':'Nunavut'}
seen=set()
for o,u,f in files:
    s=open('caps/'+f).read()
    for a in re.findall(r'<area>.*?</area>',s,re.S):
        d=re.search(r'<areaDesc>([^<]+)',a)[1]; c=re.search(r'Location:[\d.]+</valueName>\s*<value>(\d\d)\d*',a); poly=re.search(r'<polygon>([^<]+)',a)
        if not c or not poly or d in seen or sum(1 for p in pts[30:] if p[1]==SG[c[1]])>=35: continue
        pl=[tuple(map(float,q.split(','))) for q in poly[1].split()]
        la=[p[0] for p in pl]; lo=[p[1] for p in pl]
        best=None
        for i in range(1,12):
            for j in range(1,12):
                y=min(la)+(max(la)-min(la))*i/12; x=min(lo)+(max(lo)-min(lo))*j/12
                if all(pip(y+e,x+g,pl) for e in(-.01,0,.01) for g in(-.01,0,.01)):
                    k=abs(i-6)+abs(j-6)
                    if best is None or k<best[0]: best=(k,round(y,4),round(x,4))
        if best: seen.add(d); pts.append((d[:60],SG[c[1]],best[1],best[2]))
out=[]
for n,a,y,x in pts:
    m=[]
    for q in msgs:
        hit=[i for i in q['infos'] if any(pip(y,x,p) for p in i['polys'])]
        if hit: m.append((q,max(hit,key=lambda i:(not i['ended'],i['sev']))))
    par={}
    def find(k):
        par.setdefault(k,k)
        while par[k]!=k: k=par[k]
        return k
    for q,_ in m:
        find(q['id'])
        for r in q['refs']: par[find(q['id'])]=find(r)
    ch={}
    for q,i in m: ch.setdefault(find(q['id']),[]).append((q,i))
    act=[]; ended=0
    for c in ch.values():
        q,i=max(c,key=lambda z:z[0]['sent'])
        if i['ended']: ended+=1
        elif i['exp']>now+D.timedelta(minutes=20): act.append(dict(id=q['id'],sev=i['sev'],head=i['head'],office=q['office']))
        elif i['exp']>now: act.append(dict(id=q['id'],sev=i['sev'],head=i['head'],office=q['office'],soon=True))
    out.append(dict(name=n,admin1=a,lat=y,lon=x,expected=act,ended=ended))
json.dump(out,open(sys.argv[2] if len(sys.argv)>2 else 'expected.json','w'),indent=0)
print('time',now.isoformat()[:19],'files',len(files),'points',len(out),'with active alerts',sum(bool(o['expected']) for o in out),'with only ended chains',sum(bool(o['ended']) and not o['expected'] for o in out))
import collections; print(collections.Counter(o['admin1'] for o in out if o['expected']))
for o in out[:30]:
    if o['expected']: print(o['name'],[e['head'] for e in o['expected']])
