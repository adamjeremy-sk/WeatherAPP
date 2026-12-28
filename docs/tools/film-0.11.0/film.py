import cv2,numpy as np,subprocess,sys,os,math
from PIL import Image,ImageDraw,ImageFont,ImageFilter
W,H,FPS=1920,1080,60; V='/home/claude/copies/shots2/evidence/shots/'; O='/home/claude/r7.12/website-originals/'
T=dict(title=0,globe=3.0,play=6.87,models=12.75,charts=18.0,receipts=20.23,storm=22.83,whoosh=24.71,quiet=27.0,gold=31.35,numbers=34.69,langs=37.47,fish=40.25,end=42.45,stop=47.0)
TAN=(208,166,124); INK=(12,12,14); ORANGE=(232,102,46); PHW=440; TOP=158
F=lambda w,s:ImageFont.truetype(f'/home/claude/out/video/o{w}.ttf',s)
def FR(s):
    f=ImageFont.truetype('/usr/share/fonts/truetype/google-fonts/ofl/opensans/OpenSans[wdth,wght].ttf',s); f.set_variation_by_axes([800,100] if f.get_variation_axes()[0]['name'] in (b'Weight','Weight') else [100,800]); return f
cl=lambda x,a=0.,b=1.:max(a,min(b,x)); ease=lambda t:(lambda t:t*t*(3-2*t))(cl(t)); outc=lambda t:1-(1-cl(t))**3
def pop(t): t=cl(t); return 1+2.2*(t-1)**3+1.2*(t-1)**2  # overshoots a little
def rgb(p,w=None):
    a=np.array(Image.open(p).convert('RGB')); return a if w is None else cv2.resize(a,(w,round(a.shape[0]*w/a.shape[1])),interpolation=cv2.INTER_AREA)
def rr(w,h,r):
    s=4; m=Image.new('L',(w*s,h*s),0); ImageDraw.Draw(m).rounded_rectangle((0,0,w*s-1,h*s-1),r*s,fill=255); return np.array(m.resize((w,h),Image.LANCZOS))
def blend(o,im,a,x,y,k=1.):
    """im with alpha a (uint8) onto o at x, y; parts outside are left out"""
    h,w=a.shape; x0,y0=max(0,x),max(0,y); x1,y1=min(W,x+w),min(H,y+h)
    if x1<=x0 or y1<=y0 or k<=0: return
    s=(slice(y0-y,y1-y),slice(x0-x,x1-x)); q=o[y0:y1,x0:x1]; m=a[s].astype(np.uint16)
    if k<1: m=(m*int(k*256))>>8
    m=m[...,None]; q[:]=((im[s].astype(np.uint16)*m+q.astype(np.uint16)*(255-m)+127)//255).astype(np.uint8)
def warp(o,im,a,cx,cy,s,ang,k=1.):
    """im and alpha, scaled and turned about their middle, put with the middle at cx, cy"""
    h,w=a.shape; r=math.radians(ang); bw=int((abs(w*math.cos(r))+abs(h*math.sin(r)))*s)+4; bh=int((abs(h*math.cos(r))+abs(w*math.sin(r)))*s)+4
    if bw<4 or bh<4: return
    x0=int(math.floor(cx-bw/2)); y0=int(math.floor(cy-bh/2)); M=cv2.getRotationMatrix2D((w/2,h/2),-ang,s); M[0,2]+=cx-x0-w/2; M[1,2]+=cy-y0-h/2
    fl=cv2.INTER_AREA if s<.6 and ang==0 else cv2.INTER_LINEAR
    blend(o,cv2.warpAffine(im,M,(bw,bh),flags=fl),cv2.warpAffine(a,M,(bw,bh),flags=fl),x0,y0,k)
EDGE=.028
def device(im,w,land=False):
    """a picture of the app of width w in a phone: (rgb, alpha)"""
    im=cv2.resize(im,(w,round(im.shape[0]*w/im.shape[1])),interpolation=cv2.INTER_AREA) if im.shape[1]!=w else im
    h=im.shape[0]; b=min(w,h); e=max(5,round(b*EDGE)); o=np.empty((h+2*e,w+2*e,3),np.uint8); o[:]=(20,24,34); r=round(b*.1); m=rr(w,h,r)[...,None]/255.
    ring=rr(w+2*e-4,h+2*e-4,r+e-2); o[2:-2,2:-2][ring<128]=(120,130,150); o[e:e+h,e:e+w]=(im*m+o[e:e+h,e:e+w]*(1-m)).astype(np.uint8); return o,rr(w+2*e,h+2*e,r+e)
SH={}
def shadow(o,a,x,y,k=1.,r=26,d=16):
    key=(a.shape,r)
    if key not in SH: SH[key]=cv2.GaussianBlur(cv2.copyMakeBorder(a,2*r,2*r,2*r,2*r,cv2.BORDER_CONSTANT),(0,0),r)
    s=SH[key]; blend(o,np.zeros((*s.shape,3),np.uint8),s,x-2*r,y-2*r+d,.5*k)
def put(o,dev,cx,top,k=1.):
    im,a=dev; x=round(cx-a.shape[1]/2); y=round(top); shadow(o,a,x,y,k); blend(o,im,a,x,y,k)
CAP={}
def cap(o,text,k=1.,y=44,size=76,fill=(255,255,255),dark=True,font=None):
    if k<=0: return
    key=(text,size,fill)
    if key not in CAP:
        f=font or F(800,size); ls=text.split('\n'); w=int(max(f.getlength(l) for l in ls))+120; h=int(len(ls)*size*1.2)+90
        t=Image.new('L',(w,h),0); d=ImageDraw.Draw(t)
        for i,l in enumerate(ls): d.text((w/2,40+i*size*1.2),l,font=f,fill=255,anchor='ma')
        t=np.array(t); s=np.clip(cv2.GaussianBlur(t,(0,0),9).astype(float)*1.5+cv2.GaussianBlur(t,(0,0),2.5)*.55,0,205) if dark else t*0.
        a=np.maximum(s,t).astype(np.uint8); c=np.empty((h,w,3)); z=(t/255.)[...,None]; c[:]=np.array(fill)*z+np.array((6,12,34))*(1-z); CAP[key]=(c.astype(np.uint8),a)
    c,a=CAP[key]; blend(o,c,a,(W-a.shape[1])//2,y-40,k)
def caps(o,t,items,**kw):
    """one line after the other: (from, text)"""
    for i,(a,x) in enumerate(items):
        e=items[i+1][0] if i+1<len(items) else 1e9; cap(o,x,min(cl((t-a)/.13),cl((e-t)/.1)),**kw)
BG={}
def bg(name,i):
    i=max(0,int(i)); k=(name,i)
    if k not in BG:
        if len(BG)>12: BG.clear()
        BG[k]=cv2.cvtColor(cv2.imread(f'bg/{name}-{int(i):03d}.jpg'),cv2.COLOR_BGR2RGB)
    return BG[k].copy()
memo={}
def once(k,f):
    if k not in memo: memo[k]=f()
    return memo[k]
# --- the icon with its turning point
def icon_layers(s):
    from playwright.sync_api import sync_playwright
    svg=open('/home/claude/weatherapp/website/images/mark.svg').read(); i=svg.index('<path d="M26'); j=svg.index('<g transform'); k=svg.index('</g>')+4
    ring=svg[i:j]+svg[k:].replace('</svg>',''); core=svg[j:k]; out=[]
    if not os.path.exists(f'icon{s}-1.png'):
        with sync_playwright() as p:
            b=p.chromium.launch(); g=b.new_page(viewport={'width':s,'height':s})
            for n,c in enumerate((core,ring)): g.set_content(f'<body style="margin:0;background:transparent"><svg xmlns="http://www.w3.org/2000/svg" width="{s}" height="{s}" viewBox="18 18 72 72">{c}</svg>'); g.screenshot(path=f'icon{s}-{n}.png',omit_background=True)
            b.close()
    for n in (0,1): a=np.array(Image.open(f'icon{s}-{n}.png').convert('RGBA')); out.append((a[...,:3].copy(),a[...,3].copy()))
    return out
def icon(o,cx,cy,s,ang):
    c,r=once(('icon',s),lambda:icon_layers(s)); blend(o,*c,cx-s//2,cy-s//2); warp(o,*r,cx,cy,1,ang)
def card(): return np.full((H,W,3),TAN,np.uint8)
def line(o,text,cy,size,w,k=1.,fill=INK,x=W/2,anchor='mm'):
    key=('l',text,size,w,fill)
    def mk():
        f=F(w,size); t=Image.new('L',(int(f.getlength(text))+20,int(size*1.5)),0); ImageDraw.Draw(t).text((10,size*.75),text,font=f,fill=255,anchor='lm'); return np.array(t)
    a=once(key,mk); c=once((key,a.shape),lambda:np.full((*a.shape,3),fill,np.uint8)); blend(o,c,a,int(x-a.shape[1]/2) if anchor=='mm' else int(x-a.shape[1]+10) if anchor=='rm' else int(x-10),int(cy-a.shape[0]/2),k)
# --- snow and wind
rng=np.random.default_rng(4); N=1500; SX,SY,SZ=rng.random(N)*2400,rng.random(N)*1300,rng.random(N)**1.6
TT=np.arange(0,50,1/240); wind=np.interp(TT,[0,22.8,24.6,24.75,26.4,27.3,50],[0,40,1500,5200,3600,60,40]); fall=np.interp(TT,[0,24,26.4,27.3,50],[260,320,420,120,120]); DX=np.cumsum(wind)/240; DY=np.cumsum(fall)/240
def snow(o,t,amount,k=1.):
    n=int(N*amount)
    if n<=0: return
    i=min(int(t*240),len(TT)-1); z=.35+SZ[:n]; x=(SX[:n]+DX[i]*z)%2400-240; y=(SY[:n]+DY[i]*z)%1300-110; m=np.zeros((H,W),np.uint8); vx,vy=wind[i]*z/75,fall[i]*z/75; r=1.4+SZ[:n]*4.2; fast=wind[i]>500
    for a,b,c,d,e,f in zip(x,y,vx,vy,r,SZ[:n]):
        g=int(150+100*f)
        if fast: cv2.line(m,(int(a*8),int(b*8)),(int((a-c)*8),int((b-d)*8)),g,max(1,int(e*.75)),cv2.LINE_AA,3)
        else: cv2.circle(m,(int(a*8),int(b*8)),int(e*8),g,-1,cv2.LINE_AA,3)
    blend(o,np.full((H,W,3),255,np.uint8),m,0,0,k)
yy=np.arange(H)[:,None].astype(np.float32)
def winter(im,s,gray=0.):
    """snow on the field (s) and a grey sky (gray)"""
    f=im.astype(np.float32); l=f.mean(2,keepdims=True)
    if gray: f=f*(1-gray)+(l*.42+np.array([70,80,96],np.float32))*gray
    g=np.clip((yy-795)/30,0,1)[...,None]*s; l2=f.mean(2,keepdims=True); hi=l2.max(); white=np.clip(l2/max(1,np.percentile(l2[900:],80)),.5,1.08)*np.array([.97,1.,1.06],np.float32)*(120+80*(1 if gray else .25)); return np.clip(f*(1-g)+white*g,0,255).astype(np.uint8)
def burst():
    s=2; w,h=1240,800; im=Image.new('RGBA',(w*s,h*s),(0,0,0,0)); d=ImageDraw.Draw(im); r=np.random.default_rng(11); p=[]; n=17
    for i in range(2*n):
        a=math.pi*i/n+.05; q=(1+.13*r.uniform(-1,1)) if i%2==0 else .67+.05*r.uniform(-1,1); p.append((w*s/2+math.cos(a)*q*w*s*.43,h*s/2+math.sin(a)*q*h*s*.43))
    d.polygon([(x+22*s,y+24*s) for x,y in p],fill=(18,28,52,255)); d.polygon(p,fill=(216,240,255,255)); d.line(p+p[:2],fill=(18,22,36,255),width=9*s,joint='curve')
    c=[(w*s/2+(x-w*s/2)*.86,h*s/2+(y-h*s/2)*.86) for x,y in p]; d.polygon(c,fill=(255,255,255,255))
    t=Image.new('RGBA',im.size,(0,0,0,0)); e=ImageDraw.Draw(t); f=F(800,178*s); e.text((w*s/2+9*s,h*s/2+10*s),'WHOOSH!',font=f,fill=(18,22,36,255),anchor='mm',stroke_width=7*s,stroke_fill=(18,22,36,255)); e.text((w*s/2,h*s/2),'WHOOSH!',font=f,fill=(*ORANGE,255),anchor='mm',stroke_width=7*s,stroke_fill=(18,22,36,255)); im.alpha_composite(t.rotate(7,Image.BICUBIC))
    a=np.array(im.resize((w,h),Image.LANCZOS)); return a[...,:3].copy(),a[...,3].copy()
def frost():
    h,w=2340,1080; r=np.random.default_rng(3); n=sum(cv2.resize(r.random((max(2,h//s),max(2,w//s))).astype(np.float32),(w,h),interpolation=cv2.INTER_CUBIC)*k for s,k in ((160,.45),(50,.3),(14,.17),(4,.12)))
    x=np.minimum(np.arange(w),np.arange(w)[::-1])/w; y=np.minimum(np.arange(h),np.arange(h)[::-1])/w; return np.minimum(x[None],y[:,None]).astype(np.float32)*1.25+n*.55
def frosted(im,g):
    f=once('frost',frost); a=np.clip((g-f)*4.5,0,.9)[...,None]; return (im*(1-a)+np.array([232,244,255],np.float32)*a).astype(np.uint8)
# --- scenes: each gives a whole picture for a time
def s_title(t):
    o=card(); icon(o,W//2,372,470,-90*(1-outc(t/2.4))*3+0); line(o,'WeatherAPP Libre',735,124,800,cl((t-.15)/.25)); line(o,'Weather, and the light it comes in.',862,54,400,cl((t-.95)/.35)); return o
APP={}
def app(p): return once(('app',p),lambda:rgb(p))
def film():
    fr=[]; w=640; h=round(2340*w/1080)//2*2; p=subprocess.Popen(['ffmpeg','-v','error','-i','/home/claude/r7.12/film/play-the-day-regina.mp4','-vf',f'scale={w}:{h}:flags=area','-f','rawvideo','-pix_fmt','rgb24','-'],stdout=subprocess.PIPE)
    while True:
        b=p.stdout.read(w*h*3)
        if len(b)<w*h*3: break
        fr.append(np.frombuffer(b,np.uint8).reshape(h,w,3))
    return fr
def s_globe(t):
    """near the globe, then back until the whole phone stands before the sky; the day begins"""
    p=t-T['play']; o=bg('night',min(117,(t-T['globe']+.4)*30)) if p<0 else bg('play',min(352,p*60))
    if p<0: src=app(O+'globe.png')
    else:
        fr=once('film',film); src=fr[min(len(fr)-1,int(30+p/5.88*600))]
    z=ease((t-(T['play']-.45))/.95); w=1000*(1+.04*cl((t-3)/3.4)); w=math.exp(math.log(w)*(1-z)+math.log(PHW)*z); u=w/1080
    if z>=1: put(o,device(src,PHW),W/2,TOP)
    else:
        gy=1030*u; top=(612-gy)*(1-z)+TOP*z; d=once(('devbig',src.shape[1]),lambda:device(src,src.shape[1])) if p<0 else device(src,src.shape[1]); s=w/src.shape[1]; al=d[1]
        if z<.98: # the globe alone in the night; the phone grows around it
            h2,w2=al.shape; q=w2/1110; vy,vx=np.mgrid[0:h2,0:w2].astype(np.float32); v=once(('v',w2),lambda:np.sqrt(((vx-w2/2)/(505*q))**2+((vy-(1030*w2/1110+30*q))/(470*q))**2)); al=(al*np.clip((1.02+4.2*ease(z*1.15)-v)/(.16+.5*z),0,1)).astype(np.uint8)
        keep=o[:190].copy(); warp(o,d[0],al,W/2,top+d[1].shape[0]*s/2-EDGE*w,s,0); a=(np.clip((172-yy[:190])/45,0,1)*(1-ease((z-.8)/.2)))[...,None]; o[:190]=(o[:190]*(1-a)+keep*a).astype(np.uint8)
    caps(o,t,[(T['globe']+.25,'This is your place.'),(T['play'],'This is your place on fast-forward.')]); return o
MOD=[('GEM','GEM','−7.4°','clear'),('GFS','GFS','−7.4°','overcast'),('GEFS','GEFS','−5.5°','clear'),('ECMWF','ECMWF','−6.7°','clear'),('CMA_GFS','CMA-GFS','−3.6°','clear')]
def bubble(n,v,c):
    s=3; w,h=300,212; im=Image.new('RGBA',(w*s,h*s),(0,0,0,0)); d=ImageDraw.Draw(im); d.rounded_rectangle((6*s,6*s,(w-6)*s,(h-36)*s),30*s,fill=(255,255,255,255)); d.polygon([(118*s,(h-40)*s),(150*s,(h-4)*s),(172*s,(h-40)*s)],fill=(255,255,255,255)); im=im.resize((w,h),Image.LANCZOS); d=ImageDraw.Draw(im)
    d.text((w/2,30),n,font=F(600,30),fill=(84,92,112),anchor='mm'); d.text((w/2,89),v,font=F(800,78),fill=INK,anchor='mm'); d.text((w/2,148),c,font=F(600,30),fill=ORANGE if c=='overcast' else (84,92,112),anchor='mm'); a=np.array(im); return a[...,:3].copy(),a[...,3].copy()
def s_models(t):
    o=bg('dusk',min(159,(t-T['models']+.3)*30))
    for i,(f,n,v,c) in enumerate(MOD):
        cx=212+i*374; a=T['models']+.12+i*.139; k=pop((t-a)/.34) if t>a else 0
        if k<=0: continue
        d=once(('m',i),lambda:device(app(V+f'video/model-{f}.png'),296)); y=404+(1-k)*760; put(o,d,cx,y)
        a=T['models']+1.25+i*.278
        if t>a:
            k=pop((t-a)/.28); b=once(('b',i),lambda:bubble(n,v,c)); wob=5*math.sin((t-15.6)*17+i*1.9)*cl((t-15.6)/.1)*cl((16.7-t)/.6); warp(o,*b,cx,298+12*(1-k)+(-6*abs(wob)/5),max(.05,k),wob)
    caps(o,t,[(T['models']+.1,'Five forecasts. One afternoon.'),(15.6,'They’ve agreed to disagree.')]); return o
def s_charts(t):
    o=bg('blue',min(147,(t-T['charts']+.3)*30)); w=1420
    if t<T['receipts']:
        im=app(V+'charts/forecasts.png').copy(); p=t-T['charts']-.35; back=im[1000//2+230,1700].tolist()
        for x0,x1,end in ((224,1024,935),(1053,1650,1550)):
            for r,(a,b) in enumerate(((276,370),(392,484),(508,600),(622,714))):
                e=outc((p-r*.139)/.75); full=im[(a+b)//2,x0:x1]; 
                if e<1: im[a:b,int(x0+e*(end-x0)*.98):x1]=back
        d=device(im,w)
    else: d=once('days',lambda:device(app(V+'charts/days.png'),w))
    y=176+(1-outc((t-T['charts']+.05)/.45))*900 if t<T['receipts'] else 176-16*math.exp(-(t-T['receipts'])*9)*math.cos((t-T['receipts'])*30); put(o,d,W/2,y)
    caps(o,t,[(T['charts']+.05,'So who was right?'),(T['receipts'],'We kept the receipts.')]); return o
def s_storm(t):
    g=cl((t-T['storm'])/(T['whoosh']-T['storm'])); after=t>=T['whoosh']; dt=t-T['whoosh']; k=ease(g*1.25)
    o=winter(once('dayimg',lambda:bg('day',0)),ease((g-.15)*1.2),max(.35,k)) if not after else once('white',lambda:winter(bg('day',0),1.,1.)).copy()
    if after: # driven snow over everything
        o=cv2.addWeighted(o,1-.35*math.exp(-dt*1.2),np.full_like(o,238),.35*math.exp(-dt*1.2),0)
    sh=(0,0) if g<.2 else tuple(int(round((3+22*g**3)*f(t*q))) for f,q in ((math.sin,71),(math.cos,57)))
    if after: sh=tuple(int(round(26*math.exp(-dt*3)*f(t*q))) for f,q in ((math.sin,83),(math.cos,67)))
    if not after: snow(o,t,.15+.5*g)
    src=app(V+'video/model-GFS.png')
    if not after:
        d=device(frosted(src,.12+1.2*g**1.6),PHW); warp(o,*d,W/2+sh[0]*.8+26*g**3,TOP+d[1].shape[0]/2,1,g**3*7+math.sin(t*43)*2.2*g**2)
    elif dt<1.2:
        d=once('frozen',lambda:device(frosted(src,1.32),PHW)); warp(o,*d,W/2+26+900*dt+3600*dt*dt,TOP+d[1].shape[0]/2-700*dt+1300*dt*dt,1+dt*.25,7+dt*520)
    if after:
        snow(o,t,1.); out=ease((t-26.62)/.36)
        if out<1: b=once('burst',burst); z=pop(dt/.2)*(1+.03*math.sin(dt*23)*math.exp(-dt*2)); warp(o,*b,W/2+2300*out**2,H/2+30-120*out,max(.05,z),-3+3*math.sin(dt*13)*math.exp(-dt*2.2)+40*out)
        if dt<.09: o=cv2.addWeighted(o,dt/.09*.8+.2,np.full_like(o,255),.8-dt/.09*.8,0)
    if any(sh): o=cv2.warpAffine(o,np.float32([[1,0,sh[0]],[0,1,sh[1]]]),(W,H),borderMode=cv2.BORDER_REFLECT)
    if not after: caps(o,t,[(T['storm']+.05,'Then the weather changes its mind.')])
    return o
def s_quiet(t):
    o=once('snowy',lambda:winter(bg('eve',0),.95)).copy(); snow(o,t,.16,.85); k=outc((t-27.75)/.9); d=once('warn',lambda:device(app(O+'warning.png'),820)); put(o,d,W/2,190+(1-k)*930)
    if t<27.75: pass
    snow(o,t+11,.035,.9); caps(o,t,[(27.45,'Official warnings.'),(29.2,'Official warnings, from people who’d know.')]); return o
def s_gold(t):
    o=bg('gold',min(103,(t-T['gold']+.0)*30)); g=app(V+'video/golden.png'); p=t-T['gold']; d=once('g',lambda:device(g,PHW)); put(o,d,W/2,TOP)
    y0,y1=ROW; row=once('row',lambda:(lambda c:(c,rr(c.shape[1],c.shape[0],34)))(cv2.resize(g[y0:y1,ROWX[0]:ROWX[1]],(1240,round((y1-y0)*1240/(ROWX[1]-ROWX[0]))),interpolation=cv2.INTER_CUBIC))); k=pop((p-.45)/.4) if p>.45 else 0
    if k>0:
        s=.33+.67*k; fy=TOP+(y0+y1)/2*PHW/1080; cy=fy+(600-fy)*k; a=row[1]; sh=once('rs',lambda:cv2.GaussianBlur(cv2.copyMakeBorder(a,60,60,60,60,cv2.BORDER_CONSTANT),(0,0),24)); warp(o,once('rz',lambda:np.zeros((*sh.shape,3),np.uint8)),sh,W/2,cy+20,s,0,.55); warp(o,*row,W/2,cy,s,0)
    f=.55*math.exp(-p*5); o=cv2.addWeighted(o,1-f,np.full_like(o,255)*0+np.array([255,226,160],np.uint8),f,0) if f>.01 else o
    caps(o,t,[(T['gold']+.0,'Golden hour, to the minute.')]); return o
def s_numbers(t):
    o=card()
    for i,x in enumerate(('ads','accounts','times it asks where you are')):
        a=T['numbers']+.02+i*.556; k=cl((t-a)/.1)
        if k>0: y=300+i*240; dx=int(40*(1-outc((t-a)/.25))); line(o,'0',y,230,800,k,x=640-dx,anchor='rm'); line(o,x,y+22,82,600,k,x=700+dx,anchor='lm')
    return o
LANG=[('ru','Говорит на семи языках.'),('id','Tersedia dalam tujuh bahasa.'),('es','Habla siete idiomas.'),('pt','Fala sete idiomas.'),('de','Spricht sieben Sprachen.'),('fr','Parle sept langues.'),('en','It speaks seven languages.')]
def s_langs(t):
    p=t-T['langs']; o=bg('dawn',min(85,(p+.02)*30)); STEP=.37; i=min(6,max(0,int(p/STEP))); l,x=LANG[i]; d=once(('L',l),lambda:device(app(V+f'video/lang-{l}.png'),PHW)); put(o,d,W/2,TOP-10*math.exp(-(p-i*STEP)*14)); cap(o,x,1,font=FR(72) if l=='ru' else None); return o
def s_fish(t):
    o=bg('lake',min(67,(t-T['fish'])*30)); d=once('fish',lambda:device(app(O+'solunar.png'),820)); put(o,d,W/2,190); caps(o,t,[(T['fish']+.02,'It even rates the fishing.'),(41.25,'The fish were not consulted.')]); return o
def s_end(t):
    p=t-T['end']; o=card(); icon(o,W//2,318,380,-150*math.exp(-p*1.6)+(0)); line(o,'WeatherAPP Libre',606,118,800,cl(p/.12)); line(o,'On Google Play.',716,52,400,cl((p-.5)/.25))
    k=cl((p-.95)/.25)
    if k>0: a=once('pill',lambda:rr(640,96,24)); blend(o,once('pc',lambda:np.full((96,640,3),INK,np.uint8)),a,W//2-320,808,k); line(o,'www.weatherapplibre.ca',857,46,600,k,fill=(246,232,212))
    return o
SC=[('title',s_title,0),('globe',s_globe,.4),('models',s_models,.25),('charts',s_charts,.25),('storm',s_storm,.2),('quiet',s_quiet,.3),('gold',s_gold,0),('numbers',s_numbers,0),('langs',s_langs,0),('fish',s_fish,.12),('end',s_end,0)]
ROW=(0,1); ROWX=(0,1)
def findrow():
    global ROW,ROWX
    g=app(V+'video/golden.png'); ROW=(2037,2199); ROWX=(41,1040)
findrow()
def frame(t):
    i=max(k for k,s in enumerate(SC) if T[s[0]]<=t+1e-6); o=SC[i][1](t)
    if i+1<len(SC):
        x=SC[i+1][2]; a=T[SC[i+1][0]]-x
        if x and t>=a: o=cv2.addWeighted(o,1-ease((t-a)/x),SC[i+1][1](t),ease((t-a)/x),0)
    if t<.15: o=cv2.convertScaleAbs(o,alpha=.3+.7*t/.15)
    return o
def render(a,b,out):
    p=subprocess.Popen(['ffmpeg','-v','error','-y','-f','rawvideo','-pix_fmt','rgb24','-s',f'{W}x{H}','-r',str(FPS),'-i','-','-vf','scale=out_color_matrix=bt709:out_range=tv','-c:v','libx264','-preset','medium','-crf','17','-threads','1','-pix_fmt','yuv420p','-color_primaries','bt709','-color_trc','bt709','-colorspace','bt709','-video_track_timescale','15360','tmp-'+out],stdin=subprocess.PIPE)
    for n in range(round(a*FPS),round(b*FPS)): p.stdin.write(np.ascontiguousarray(frame(n/FPS)).tobytes())
    p.stdin.close(); assert p.wait()==0; os.replace('tmp-'+out,out); print(out,flush=True)
if __name__=='__main__':
    if sys.argv[1]=='still':
        for x in sys.argv[2:]: Image.fromarray(frame(float(x))).save(f'chk/{float(x):05.2f}.png')
    else: render(float(sys.argv[1]),float(sys.argv[2]),sys.argv[3])
