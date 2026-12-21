from oracle import *
DTx=69.184
def g(j,b):
    jde=j+DTx/86400;l,be,r,_=moon(jde);s,_,R,_=sun(jde)
    pm=deg(asin(6378.14/r));sm=deg(asin(1737.4/r));ps=8.794/3600/R;ss=959.63/3600/R;e=1.01*pm+ps
    rad_={'P':e+ss+sm,'U':e-ss+sm,'I':e-ss-sm}[b]
    d=rad((l-s-180+180)%360-180);y=sqrt(sin(rad(be))**2+(cos(rad(be))*sin(d))**2);x=cos(rad(be))*cos(d)
    return deg(atan2(y,x))-rad_
E={'2025-03-14':dict(p1='03:57:28',u1='05:09:33',u2='06:26:00',u3='07:31:25',u4='08:47:52',p4='09:59:58'),
'2024-09-18':dict(p1='00:41:07',u1='02:12:48',u4='03:15:41',p4='04:47:27'),'2024-03-25':dict(p1='04:53:16',p4='09:32:18')}
for d,c in E.items():
    j0=jd(dt.datetime.fromisoformat(d+'T00:00:00+00:00'))
    for b,(a,z) in {'P':('p1','p4'),'U':('u1','u4'),'I':('u2','u3')}.items():
        x=cross(lambda j:g(j,b),j0,j0+.5,1/288)
        for n,v in zip((a,z),x):
            if n in c:
                h,m,s=map(int,c[n].split(':')); print(d,n,round((v[0]-j0)*86400-(h*3600+m*60+s)),'s')
