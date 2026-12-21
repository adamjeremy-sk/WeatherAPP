from oracle import *
import re
src=open('../astronomia-tests/moonphase.src.js').read()
arr=lambda n:[float(x) for x in re.search(r'const %s = \[(.*?)\]'%n,src,re.S).group(1).replace('\n','').split(',') if x.strip()]
nc,fc,ac=arr('nc'),arr('fc'),arr('ac'); assert len(nc)==len(fc)==25 and len(ac)==14
def ph(k):
    T=k/1236.85;E=1-0.002516*T-0.0000074*T*T;r=rad
    M=r(2.5534+29.1053567*k-0.0000014*T*T-0.00000011*T**3);Mp=r(201.5643+385.81693528*k+0.0107582*T*T+0.00001238*T**3-0.000000058*T**4)
    F=r(160.7108+390.67050284*k-0.0016118*T*T-0.00000227*T**3+0.000000011*T**4);O=r(124.7746-1.56375588*k+0.0020672*T*T+0.00000215*T**3)
    j=2451550.09766+29.530588861*k+0.00015437*T*T-0.00000015*T**3+0.00000000073*T**4
    q=round((k-math.floor(k))*4)%4
    if q in(0,2):
        c=nc if q==0 else fc
        a=[sin(Mp),sin(M)*E,sin(2*Mp),sin(2*F),sin(Mp-M)*E,sin(Mp+M)*E,sin(2*M)*E*E,sin(Mp-2*F),sin(Mp+2*F),sin(2*Mp+M)*E,sin(3*Mp),sin(M+2*F)*E,sin(M-2*F)*E,sin(2*Mp-M)*E,sin(O),sin(Mp+2*M),sin(2*(Mp-F)),sin(3*M),sin(Mp+M-2*F),sin(2*(Mp+F)),sin(Mp+M+2*F),sin(Mp-M+2*F),sin(Mp-M-2*F),sin(3*Mp+M),sin(4*Mp)]
        j+=sum(x*y for x,y in zip(c,a))
    else:
        j+=(-0.62801*sin(Mp)+0.17172*sin(M)*E-0.01183*sin(Mp+M)*E+0.00862*sin(2*Mp)+0.00804*sin(2*F)+0.00454*sin(Mp-M)*E+0.00204*sin(2*M)*E*E-0.0018*sin(Mp-2*F)-0.0007*sin(Mp+2*F)-0.0004*sin(3*Mp)-0.00034*sin(2*Mp-M)*E+0.00032*sin(M+2*F)*E+0.00032*sin(M-2*F)*E-0.00028*sin(Mp+2*M)*E*E+0.00027*sin(2*Mp+M)*E-0.00017*sin(O)-0.00005*sin(Mp-M-2*F)+0.00004*sin(2*Mp+2*F)-0.00004*sin(Mp+M+2*F)+0.00004*sin(Mp-2*M)+0.00003*sin(Mp+M-2*F)+0.00003*sin(3*M)+0.00002*sin(2*Mp-2*F)+0.00002*sin(Mp-M+2*F)-0.00002*sin(3*Mp+M))
        W=0.00306-0.00038*E*cos(M)+0.00026*cos(Mp)-0.00002*(cos(Mp-M)-cos(Mp+M)-cos(2*F))
        j+= W if q==1 else -W
    A=[299.77+0.107408*k-0.009173*T*T,251.88+0.016321*k,251.83+26.651886*k,349.42+36.412478*k,84.66+18.206239*k,141.74+53.303771*k,207.17+2.453732*k,154.84+7.30686*k,34.52+27.261239*k,207.19+0.121824*k,291.34+1.844379*k,161.72+24.198154*k,239.56+25.513099*k,331.55+3.592518*k]
    return j+sum(c*sin(rad(a)) for c,a in zip(ac,A))
print('49.a',round(ph(-283),5),'book 2443192.65118;  49.b',round(ph(544.75),5),'book 2467636.49186')
Q={'New Moon':0,'First Quarter':.25,'Full Moon':.5,'Last Quarter':.75}
for y,DTy in ((2024,69.18),(2026,69.3)):
    P=json.load(open(f'../usno_moon_phases_{y}.json'))['phasedata'];w=[]
    for p in P:
        h,m=map(int,p['time'].split(':'));t=dt.datetime(p['year'],p['month'],p['day'],h,m,tzinfo=dt.timezone.utc)
        k0=round((jd(t)-2451550.09766)/29.530588861-Q[p['phase']])+Q[p['phase']]
        w.append((ph(k0)-DTy/86400-jd(t))*86400)
    print(y,len(w),'phases; max |diff| s',round(max(map(abs,w))),'mean',round(sum(w)/len(w)))
def sep(j,DTx):
    jde=j+DTx/86400;l,b,_,_=moon(jde);s=sun(jde)[0]
    d=(l-s-180+180)%360-180; return math.hypot(b,d*cos(rad(b)))
for t,DTx in (('2025-03-14T06:58:43',69.2),('2024-09-18T02:44:18',69.2),('2024-03-25T07:12:51',69.2)):
    j=jd(dt.datetime.fromisoformat(t+'+00:00'));xs=[j+i*5/86400 for i in range(-240,241)];b=min(xs,key=lambda x:sep(x,DTx)); print('eclipse',t,'model-NASA s',round((b-j)*86400))
