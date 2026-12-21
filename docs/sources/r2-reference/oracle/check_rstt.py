from oracle import *
C={'ottawa':(45.4215,-75.6972),'halifax':(44.6488,-63.5752),'vancouver':(49.2827,-123.1207),'calgary':(51.0447,-114.0719),'sydney':(-33.8688,151.2093),'quito':(-0.1807,-78.4678),'reykjavik':(64.1466,-21.9426)}
def cmp(found,day0,items,phen):
    o=[]
    for it in items:
        if it['phen'] in phen:
            h,m=map(int,it['time'][:5].split(':')); t=day0+(h*60+m)/1440
            o.append(min(((x-t)*86400 for x,r in found if r==phen[it['phen']]),key=abs,default=None))
    return o
mx={}
for p in sorted(glob.glob('../usno-rstt/usno_rstt_*.json')):
    _,_,c,d=os.path.basename(p)[:-5].split('_'); lat,lon=C[c]; j0=jd(dt.datetime.fromisoformat(d+'T00:00:00+00:00')); D=json.load(open(p))['properties']['data']
    s=cmp(cross(lambda j:sunalt(j,lat,lon)+0.8333,j0-.02,j0+1.02,1/144),j0,D['sundata'],{'Rise':True,'Set':False})
    tw=cmp(cross(lambda j:sunalt(j,lat,lon)+6,j0-.02,j0+1.02,1/144),j0,D['sundata'],{'Begin Civil Twilight':True,'End Civil Twilight':False})
    m1=cmp(cross(lambda j:moonf(j,lat,lon,'std'),j0-.02,j0+1.02,1/288),j0,D['moondata'],{'Rise':True,'Set':False})
    m2=cmp(cross(lambda j:moonf(j,lat,lon,'app'),j0-.02,j0+1.02,1/288),j0,D['moondata'],{'Rise':True,'Set':False})
    f=lambda L:[None if x is None else round(x) for x in L]
    print(f'{c:10}{d} sun {f(s)} civil {f(tw)} moon-std {f(m1)} moon-app {f(m2)}')
    for k,L in (('sun',s),('civil',tw),('std',m1),('app',m2)):
        mx[k]=max([mx.get(k,0)]+[abs(x) for x in L if x is not None])
print({k:round(v) for k,v in mx.items()},'max abs seconds; USNO rounds to the minute (30 s)')
