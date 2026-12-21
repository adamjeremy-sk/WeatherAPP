# Independent model of the corrected astronomy (R2), compared with USNO data. Not app code.
import os,csv,math,json,glob,datetime as dt
from math import sin,cos,tan,asin,atan2,sqrt,radians as rad,degrees as deg
S=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../meeus-ch47/')
def load(p):
    return [[float(x) for x in r] for r in csv.reader(open(S+p)) if r and r[0].strip().lstrip('-').isdigit()]
A=load('table_47A_longitude_distance.csv'); B=load('table_47B_latitude.csv'); assert len(A)==60 and len(B)==60
DT=69.3 # s, IERS Bulletin A late 2026
def jd(t): return 2440587.5+t.timestamp()/86400
def todt(j): return dt.datetime(1970,1,1,tzinfo=dt.timezone.utc)+dt.timedelta(days=j-2440587.5)
def nut(T):
    om=rad(125.04452-1934.136261*T+0.0020708*T*T+T**3/450000); L=rad(280.4665+36000.7698*T); Lp=rad(218.3165+481267.8813*T)
    dpsi=-17.20*sin(om)-1.32*sin(2*L)-0.23*sin(2*Lp)+0.21*sin(2*om)
    deps=9.20*cos(om)+0.57*cos(2*L)+0.10*cos(2*Lp)-0.09*cos(2*om)
    e0=84381.448-46.8150*T-0.00059*T*T+0.001813*T**3
    return dpsi/3600,(e0+deps)/3600
def sun(jde):
    T=(jde-2451545)/36525
    L0=280.46646+36000.76983*T+0.0003032*T*T; M=rad(357.52911+35999.05029*T-0.0001537*T*T)
    C=(1.914602-0.004817*T-0.000014*T*T)*sin(M)+(0.019993-0.000101*T)*sin(2*M)+0.000289*sin(3*M)
    e=0.016708634-0.000042037*T-0.0000001267*T*T; v=M+rad(C); R=1.000001018*(1-e*e)/(1+e*cos(v))
    dp,eps=nut(T); return (L0+C+dp-0.00569)%360,0.0,R,eps
def moon(jde):
    T=(jde-2451545)/36525
    Lp=218.3164477+481267.88123421*T-0.0015786*T*T+T**3/538841-T**4/65194000
    D=297.8501921+445267.1114034*T-0.0018819*T*T+T**3/545868-T**4/113065000
    M=357.5291092+35999.0502909*T-0.0001536*T*T+T**3/24490000
    Mp=134.9633964+477198.8675055*T+0.0087414*T*T+T**3/69699-T**4/14712000
    F=93.2720950+483202.0175233*T-0.0036539*T*T-T**3/3526000+T**4/863310000
    A1,A2,A3=119.75+131.849*T,53.09+479264.290*T,313.45+481266.484*T; E=1-0.002516*T-0.0000074*T*T
    s=lambda x:sin(rad(x))
    f=lambda m:E**abs(m)
    sl=sum(r[4]*f(r[1])*s(r[0]*D+r[1]*M+r[2]*Mp+r[3]*F) for r in A)+3958*s(A1)+1962*s(Lp-F)+318*s(A2)
    sr=sum(r[5]*f(r[1])*cos(rad(r[0]*D+r[1]*M+r[2]*Mp+r[3]*F)) for r in A)
    sb=sum(r[4]*f(r[1])*s(r[0]*D+r[1]*M+r[2]*Mp+r[3]*F) for r in B)-2235*s(Lp)+382*s(A3)+175*s(A1-F)+175*s(A1+F)+127*s(Lp-Mp)-115*s(Lp+Mp)
    dp,eps=nut(T); return (Lp+sl/1e6+dp)%360,sb/1e6,385000.56+sr/1000,eps
def eq(l,b,e):
    l,b,e=map(rad,(l,b,e)); return deg(atan2(sin(l)*cos(e)-tan(b)*sin(e),cos(l)))%360,deg(asin(sin(b)*cos(e)+cos(b)*sin(e)*sin(l)))
def gast(j,jde):
    d=j-2451545; T=d/36525; g=280.46061837+360.98564736629*d+0.000387933*T*T-T**3/38710000
    dp,eps=nut((jde-2451545)/36525); return (g+dp*cos(rad(eps)))%360
def topo(ra,dec,pi,lat,lon,h,j,jde):
    a=6378.137;fl=1/298.257223563;e2=1-(1-fl)**2;ph=rad(lat);N=a/sqrt(1-e2*sin(ph)**2)
    rs=(N*(1-e2)+h/1000)*sin(ph)/a; rc=(N+h/1000)*cos(ph)/a
    H=rad((gast(j,jde)+lon-ra)%360); d=rad(dec); sp=sin(rad(pi))
    da=atan2(-rc*sp*sin(H),cos(d)-rc*sp*cos(H)); dd=atan2((sin(d)-rs*sp)*cos(da),cos(d)-rc*sp*cos(H)); H-=da
    return deg(asin(sin(ph)*sin(dd)+cos(ph)*cos(dd)*cos(H)))
def sunalt(j,lat,lon,h=0):
    jde=j+DT/86400; l,b,R,e=sun(jde); ra,dec=eq(l,b,e); return topo(ra,dec,0.0024428/R,lat,lon,h,j,jde)
def refr(t,p=1013.25,c=10.): return 0 if t<-1 else 1.02/tan(rad(t+10.3/(t+5.11)))*(p/1010)*(283/(273.15+c))/60
def moonf(j,lat,lon,mode,h=0):
    jde=j+DT/86400; l,b,r,e=moon(jde); ra,dec=eq(l,b,e); pi=deg(asin(6378.14/r)); sd=deg(asin(1737.4/r)); t=topo(ra,dec,pi,lat,lon,h,j,jde)
    return t+34/60+sd if mode=='std' else t+refr(t)+sd
def cross(f,j0,j1,step):
    out=[];n=int(round((j1-j0)/step));xs=[j0+i*step for i in range(n+1)];v=[f(x) for x in xs]
    for i in range(n):
        if (v[i]<0)!=(v[i+1]<0):
            a,b,fa=xs[i],xs[i+1],v[i]
            while b-a>0.1/86400:
                m=(a+b)/2;fm=f(m)
                if (fm<0)==(fa<0): a,fa=m,fm
                else: b=m
            out.append(((a+b)/2,v[i]<0))
    return out
