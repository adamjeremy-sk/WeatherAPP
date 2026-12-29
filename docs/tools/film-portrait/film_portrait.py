import cv2,numpy as np,subprocess,sys,os,math
from PIL import Image,ImageDraw,ImageFont,ImageFilter
W,H,FPS=1080,1920,60; V='/home/claude/shots/'; O='/home/claude/shots/website/'; HZ=1400; FILM=V+'film/play-the-day-regina.mp4'
T=dict(title=0,globe=3.0,play=6.87,models=12.75,charts=18.0,receipts=20.23,storm=22.83,whoosh=24.71,quiet=27.0,gold=31.35,numbers=34.69,langs=37.47,fish=40.25,end=42.45,stop=47.0)
TAN=(208,166,124); INK=(12,12,14); ORANGE=(232,102,46); PHW=800; TOP=350
F=lambda w,s:ImageFont.truetype(f'/home/claude/filmp/o{w}.ttf',s)
def FR(s):
    f=ImageFont.truetype('/usr/share/fonts/truetype/google-fonts/ofl/opensans/OpenSans[wdth,wght].ttf',s); f.set_variation_by_axes([800,100] if f.get_variation_axes()[0]['name'] in (b'Weight','Weight') else [100,800]); return f
cl=lambda x,a=0.,b=1.:max(a,min(b,x)); ease=lambda t:(lambda t:t*t*(3-2*t))(cl(t)); outc=lambda t:1-(1-cl(t))**3
pop=outc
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
    if s<.6 and ang: im,a=cv2.resize(im,(w//2,h//2),interpolation=cv2.INTER_AREA),cv2.resize(a,(w//2,h//2),interpolation=cv2.INTER_AREA); M=cv2.getRotationMatrix2D((w//2/2,h//2/2),-ang,s*2); M[0,2]+=cx-x0-w//2/2; M[1,2]+=cy-y0-h//2/2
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
def cap(o,text,k=1.,y=118,size=88,fill=(255,255,255),dark=True,font=None):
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
        e=items[i+1][0] if i+1<len(items) else 1e9; cap(o,x,min(ease((t-a)/.22),ease((e-t)/.16)),**kw)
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
            b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); g=b.new_page(viewport={'width':s,'height':s})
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
rng=np.random.default_rng(4); N=1500; SX,SY,SZ=rng.random(N)*1560,rng.random(N)*2140,rng.random(N)**1.6
TT=np.arange(0,50,1/240); wind=np.interp(TT,[0,22.8,24.6,24.75,26.4,27.3,50],[0,40,900,2500,2000,60,40]); fall=np.interp(TT,[0,24,26.4,27.3,50],[260,320,420,120,120]); DX=np.cumsum(wind)/240; DY=np.cumsum(fall)/240
def snow(o,t,amount,k=1.):
    n=int(N*amount)
    if n<=0: return
    i=min(int(t*240),len(TT)-1); z=.35+SZ[:n]; x=(SX[:n]+DX[i]*z)%1560-240; y=(SY[:n]+DY[i]*z)%2140-110; m=np.zeros((H,W),np.uint8); vx,vy=wind[i]*z/60,fall[i]*z/60; r=1.4+SZ[:n]*4.2; fast=wind[i]>300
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
    g=np.clip((yy-HZ+5)/30,0,1)[...,None]*s; l2=f.mean(2,keepdims=True); hi=l2.max(); white=np.clip(l2/max(1,np.percentile(l2[HZ+100:],80)),.5,1.08)*np.array([.97,1.,1.06],np.float32)*(120+80*(1 if gray else .25)); return np.clip(f*(1-g)+white*g,0,255).astype(np.uint8)
PIECES=[(150,30,870,205),(41,266,1040,390),(345,425,735,575),(105,640,975,1450),(100,1525,970,1590),(340,1612,740,1735),(325,1765,765,1905),(375,1910,755,2060),(245,2070,845,2160),(41,2185,372,2340),(376,2185,706,2340),(710,2185,1040,2340)]
def pieces():
    im=app(V+'video/model-GFS.png'); out=[]; u=PHW/1080
    for i,(a,b,c,d) in enumerate(PIECES):
        p=cv2.resize(im[b:d,a:c],(round((c-a)*u*1.5),round((d-b)*u*1.5)),interpolation=cv2.INTER_AREA); h,w=p.shape[:2]
        if i==3: m=Image.new('L',(w*3,h*3),0); ImageDraw.Draw(m).ellipse((0,h*3*.0,w*3-1,h*3-1),fill=255); m=np.array(m.resize((w,h),Image.LANCZOS))
        else: m=rr(w,h,14)
        out.append((p,m))
    return out
blank=lambda:np.full((2340,1080,3),app(V+'video/model-GFS.png')[600,20],np.uint8)
def screen(gone):
    """the app without the parts that the wind has"""
    im=app(V+'video/model-GFS.png').copy(); c=im[600,20].copy()
    if 0 in gone: im[:256]=c
    for i in gone: a,b,x,y=PIECES[i]; im[b-6:y+6,max(0,a-(60 if i==3 else 6)):x+(60 if i==3 else 6)]=c
    return im
rw=np.random.default_rng(21); PV=[(.02+.055*k+rw.uniform(0,.03),rw.uniform(1150,2100),rw.uniform(-620,-60),rw.uniform(-240,300),rw.uniform(4,9)) for k in range(12)]; ORDER=[6,5,4,7,8,2,3,9,10,11,1,0]
def letters(text,size=88,y=118):
    f=F(800,size); out=[]
    for n,l in enumerate(text.split('\n')):
        x=(W-f.getlength(l))/2
        for i,ch in enumerate(l):
            if ch!=' ':
                x0=x+f.getlength(l[:i]); w=int(f.getlength(ch))+44; q=Image.new('L',(w,150),0); ImageDraw.Draw(q).text((22,20),ch,font=f,fill=255,anchor='la'); q=np.array(q); a=np.maximum(np.clip(cv2.GaussianBlur(q,(0,0),7)*1.1,0,170),q).astype(np.uint8); z=(q/255.)[...,None]; out.append(((255*z+np.array((6,12,34))*(1-z)).astype(np.uint8),a,x0-22+w/2,y+n*size*1.2-20+75))
    return out
rl=np.random.default_rng(8); LV=[(rl.uniform(0,.05),rl.uniform(900,1900),rl.uniform(-260,420),rl.uniform(-420,420)) for _ in range(60)]
def wind_field(o,t,amp):
    """the wheat bends before the wind"""
    if amp<=.5: return o
    y=np.arange(HZ+60,H).astype(np.float32); x=np.arange(W).astype(np.float32); hgt=((H+40-y)/460)[:,None]; mx=x[None]-amp*hgt**1.3*(1+.45*np.sin(x[None]/170-t*9+y[:,None]/90)); my=np.repeat(y[:,None],W,1); o[HZ+60:]=cv2.remap(o,mx.astype(np.float32),my,cv2.INTER_LINEAR,borderMode=cv2.BORDER_REFLECT); return o
def snowcap(w,k):
    """snow that lies on the upper edge of a phone of width w"""
    h=int(w*.11); s=3; m=Image.new('L',(w*s,h*s),0); x=np.linspace(0,1,90); y=(np.sin(x*math.pi)**.35)*(.55+.18*np.sin(x*9+1)+.1*np.sin(x*23))*k; ImageDraw.Draw(m).polygon([(a*w*s,(h-6-b*(h-8))*s) for a,b in zip(x,y)]+[(w*s*.97,h*s-2),(w*s*.03,h*s-2)],fill=255); a=np.array(m.resize((w,h),Image.LANCZOS)); c=np.empty((h,w,3)); g=np.linspace(0,1,h)[:,None,None]; c[:]=np.array([250,252,255])*(1-g)+np.array([196,208,232])*g; return c.astype(np.uint8),a
def frost():
    h,w=2340,1080; r=np.random.default_rng(3); n=sum(cv2.resize(r.random((max(2,h//s),max(2,w//s))).astype(np.float32),(w,h),interpolation=cv2.INTER_CUBIC)*k for s,k in ((160,.45),(50,.3),(14,.17),(4,.12)))
    x=np.minimum(np.arange(w),np.arange(w)[::-1])/w; y=np.minimum(np.arange(h),np.arange(h)[::-1])/w; return np.minimum(x[None],y[:,None]).astype(np.float32)*1.25+n*.55
def frosted(im,g):
    f=once('frost',frost); a=(.8*np.clip((g-f)*2.1,0,1)**1.3)[...,None]; return (im*(1-a)+np.array([232,244,255],np.float32)*a).astype(np.uint8)
# --- scenes: each gives a whole picture for a time
def s_title(t):
    o=card(); icon(o,W//2,760,520,-200*(1-outc(t/2.8))); line(o,'WeatherAPP Libre',1190,108,800,cl((t-.15)/.25)); line(o,'Weather, and the light it comes in.',1310,54,400,cl((t-.95)/.35)); return o
APP={}
def app(p): return once(('app',p),lambda:rgb(p))
def film():
    """kept as JPEG: the whole would be some gigabytes"""
    fr=[]; w=PHW; h=round(2340*w/1080)//2*2; p=subprocess.Popen(['ffmpeg','-v','error','-i',FILM,'-vf',f'scale={w}:{h}:flags=area','-f','rawvideo','-pix_fmt','rgb24','-'],stdout=subprocess.PIPE)
    while True:
        b=p.stdout.read(w*h*3)
        if len(b)<w*h*3: break
        fr.append(cv2.imencode('.jpg',np.frombuffer(b,np.uint8).reshape(h,w,3),[cv2.IMWRITE_JPEG_QUALITY,96])[1])
    return fr
def s_globe(t):
    """near the globe, then back until the whole phone stands before the sky; the day begins"""
    p=t-T['play']; o=bg('night',min(117,(t-T['globe']+.4)*30)) if p<0 else bg('play',min(352,p*60))
    if p<0: src=app(O+'globe.png')
    else:
        fr=once('film',film); src=cv2.imdecode(fr[min(len(fr)-1,int(30+p/5.88*600))],cv2.IMREAD_UNCHANGED)
    z=ease((t-(T['play']-.45))/.95); w=1000*(1+.04*cl((t-3)/3.4)); w=math.exp(math.log(w)*(1-z)+math.log(PHW)*z); u=w/1080
    if z>=1: put(o,device(src,PHW),W/2,TOP)
    else:
        gy=1030*u; top=(980-gy)*(1-z)+TOP*z; d=once(('devbig',src.shape[1]),lambda:device(src,src.shape[1])) if p<0 else device(src,src.shape[1]); s=w/src.shape[1]; al=d[1]
        if z<.98: # the globe alone in the night; the phone grows around it
            h2,w2=al.shape; q=w2/1110; vy,vx=np.mgrid[0:h2,0:w2].astype(np.float32); v=once(('v',w2),lambda:np.sqrt(((vx-w2/2)/(505*q))**2+((vy-(1030*w2/1110+30*q))/(470*q))**2)); al=(al*np.clip((1.02+4.2*ease(z*1.15)-v)/(.16+.5*z),0,1)).astype(np.uint8)
        keep=o[:380].copy(); warp(o,d[0],al,W/2,top+d[1].shape[0]*s/2-EDGE*w,s,0); a=(np.clip((350-yy[:380])/45,0,1)*(1-ease((z-.8)/.2)))[...,None]; o[:380]=(o[:380]*(1-a)+keep*a).astype(np.uint8)
    caps(o,t,[(T['globe']+.25,'This is your place.'),(T['play'],'And these are your\nnext 24 hours.')]); return o
MOD=[('GEM','GEM','−7.4°','clear'),('GFS','GFS','−7.4°','overcast'),('GEFS','GEFS','−5.5°','clear'),('ECMWF','ECMWF','−6.7°','clear'),('CMA_GFS','CMA-GFS','−3.6°','clear')]
def number(n,v,c):
    w,h=360,220; t=Image.new('L',(w,h),0); d=ImageDraw.Draw(t); d.text((w/2,38),n,font=F(600,34),fill=255,anchor='mm'); d.text((w/2,104),v,font=F(800,92),fill=255,anchor='mm'); d.text((w/2,172),c,font=F(400,34),fill=255,anchor='mm'); t=np.array(t)
    a=np.maximum(np.clip(cv2.GaussianBlur(t,(0,0),9).astype(float)*1.4+cv2.GaussianBlur(t,(0,0),2.5)*.5,0,190),t).astype(np.uint8); z=(t/255.)[...,None]; return (255*z+np.array((14,16,44))*(1-z)).astype(np.uint8)*np.uint8(1),a
def s_models(t):
    o=bg('dusk',min(159,(t-T['models']+.3)*30))
    for i,(f,n,v,c) in enumerate(MOD):
        cx,yp=((190,560),(540,560),(890,560),(365,1335),(715,1335))[i]; a=T['models']+.12+i*.139; k=pop((t-a)/.34) if t>a else 0
        if k<=0: continue
        d=once(('m',i),lambda:device(app(V+f'video/model-{f}.png'),244)); y=yp+(1-k)*(H-yp+60); put(o,d,cx,y)
        a=T['models']+1.25+i*.278
        if t>a: k=ease((t-a)/.3); b=once(('b',i),lambda:number(n,v,c)); blend(o,*b,cx-180,int(yp-208+14*(1-k)),k)
    caps(o,t,[(T['models']+.1,'Five forecasts\nfor one afternoon.'),(15.6,'They don’t\nalways agree.')]); return o
def s_charts(t):
    o=bg('blue',min(147,(t-T['charts']+.3)*30)); w=1016
    p=t-T['charts']-.35
    def bars():
        im=app(V+'charts/forecasts.png').copy(); back=BACK(im)
        for x0,x1,end in BARX:
            for r,(a,b) in enumerate(BARY):
                e=outc((p-r*.139)/.75)
                if e<1: im[a:b,int(x0+e*(end-x0)*.98):x1]=back
        return device(im,w)
    d=bars() if p<1.6 else once('bars',bars)
    y=430+(1-outc((t-T['charts']+.05)/.6))*1500; put(o,d,W/2,y)
    q=outc((t-T['receipts']+.05)/.5)
    if q>0: put(o,once('days',lambda:device(app(V+'charts/days.png'),w)),W/2,1130+(1-q)*900)
    caps(o,t,[(T['charts']+.05,'So who was right?'),(T['receipts'],'See what was forecast,\nand what came.')]); return o
BARX=((224,1024,935),(1053,1650,1550)); BARY=((276,370),(392,484),(508,600),(622,714)); BACK=lambda im:im[1000//2+230,1700].tolist()
def s_storm(t):
    g=cl((t-T['storm'])/(T['whoosh']-T['storm'])); dt=t-T['whoosh']; after=dt>=0; k=ease(g*1.2)
    o=winter(once('dayimg',lambda:bg('day',0)),ease((g-.15)*1.2),max(.0,k)) if not after else once('white',lambda:winter(bg('day',0),1.,1.)).copy()
    o=wind_field(o,t,70*g**2 if not after else 70+55*math.exp(-dt*1.5)*min(1,dt*6)); snow(o,t,.08+.3*g if not after else .5)
    ang=g**3*4+math.sin(t*19)*1.1*g**2 if not after else 4*math.exp(-dt*.9)+7*math.exp(-dt*2.2)*math.sin(dt*8.5); px=W/2+(14*g**3 if not after else 14*math.exp(-dt)+46*math.exp(-dt*2.4)*math.sin(dt*8.5)); fr=.1+.56*g**1.6
    gone=[i for n,i in enumerate(ORDER) if after and dt>=PV[n][0]]; d=device(frosted(screen(gone),fr),PHW); py=TOP+d[1].shape[0]/2; warp(o,*d,px,py,1,ang)
    if after:
        cap_=once('cap',lambda:snowcap(PHW,1)); q=ease(dt/1.6)
        for n,i in enumerate(ORDER):
            t0,vx,vy,sp,fl=PV[n]; q=dt-t0
            if q<0: continue
            a,b,c,e=PIECES[i]; u=PHW/1080; rx=((a+c)/2-540)*u; ry=((b+e)/2-1170)*u; th=math.radians(ang); x=px+rx*math.cos(th)-ry*math.sin(th)+vx*q*(.35+1.3*q); y=py+rx*math.sin(th)+ry*math.cos(th)+vy*q+520*q*q+30*math.sin(q*9+n)
            if x>W+500: continue
            p,m=once('pieces',pieces)[i]; f=max(.12,abs(math.cos(q*fl*.6))); z=(1+.5*q)/1.5; h,w=m.shape; pw=max(4,int(w*f)); warp(o,cv2.resize(p,(pw,h),interpolation=cv2.INTER_AREA),cv2.resize(m,(pw,h),interpolation=cv2.INTER_AREA),x,y,z,ang+sp*q)
        for n,(c,a,x,y) in enumerate(once('letters',lambda:letters('When the weather\nturns,'))):
            l=LV[n]; q=dt-l[0]-.35*(x/W-.28)
            if q<=0: blend(o,c,a,int(x-a.shape[1]/2),int(y-75)); continue
            X=x+l[1]*q*(.3+1.6*q); Y=y+l[2]*q+430*q*q+22*math.sin(q*11+n)
            if X<W+90 and Y<H+90: warp(o,c,a,X,Y,1+.35*q,l[3]*q)
        # the gust: a wall of snow that runs through the picture
        c=-500+2900*(dt+.06)/.62
        if c<2700: a=(.8*np.exp(-((np.arange(W)-c+(yy-960)*.35)/330)**2)).astype(np.float32)[...,None]; o=(o*(1-a)+np.array([240,245,252],np.float32)*a).astype(np.uint8)
    else: caps(o,t,[(T['storm']+.05,'When the weather\nturns,')])
    snow(o,t+7,.05+.1*g,.9); return o
def s_quiet(t):
    """the empty phone in the snow wakes with the warning"""
    o=once('snowy',lambda:winter(bg('eve',0),.95)).copy(); snow(o,t,.16,.85); z=ease((t-28.05)/1.25); on=ease((t-27.75)/.55); w=int(round((PHW+(940-PHW)*z)/2))*2; e=blend_app(on)
    dt=t-T['whoosh']; ang=(4*math.exp(-dt*.9)+7*math.exp(-dt*2.2)*math.sin(dt*8.5))*(1-z); px=W/2+(14*math.exp(-dt)+46*math.exp(-dt*2.4)*math.sin(dt*8.5))*(1-z); top=TOP+(400-TOP)*z; d=once(('warnbig',),lambda:device(app(O+'warning.png'),940)) if z>=1 and on>=1 else device(e,w); c=once(('sc',w),lambda:snowcap(int(w*.86),1)); k=ease((t-26.75)/1.4)
    warp(o,*d,px,top+d[1].shape[0]/2,1,ang) if ang>.03 else put(o,d,px,top); blend(o,*c,int(px-c[1].shape[1]/2+math.sin(math.radians(ang))*d[1].shape[0]/2),int(top-c[1].shape[0]+7),k)
    snow(o,t+11,.035,.9); caps(o,t,[(28.0,'the warning comes from\nthose who issue it.')],size=84); return o
def blend_app(k):
    b=once('empty',lambda:frosted(screen(range(12)),.66))
    if k<=0: return b
    a=app(O+'warning.png'); return a if k>=1 else cv2.addWeighted(b,1-k,a,k,0)
def s_gold(t):
    o=bg('gold',min(103,(t-T['gold']+.0)*30)); g=app(V+'video/golden.png'); p=t-T['gold']; d=once('g',lambda:device(g,PHW)); put(o,d,W/2,TOP)
    y0,y1=ROW; row=once('row',lambda:(lambda c:(c,rr(c.shape[1],c.shape[0],34)))(cv2.resize(g[y0:y1,ROWX[0]:ROWX[1]],(1000,round((y1-y0)*1000/(ROWX[1]-ROWX[0]))),interpolation=cv2.INTER_CUBIC))); k=pop((p-.45)/.4) if p>.45 else 0
    if k>0:
        s=.74+.26*k; fy=TOP+(y0+y1)/2*PHW/1080; cy=fy+(1130-fy)*k; a=row[1]; sh=once('rs',lambda:cv2.GaussianBlur(cv2.copyMakeBorder(a,60,60,60,60,cv2.BORDER_CONSTANT),(0,0),24)); warp(o,once('rz',lambda:np.zeros((*sh.shape,3),np.uint8)),sh,W/2,cy+20,s,0,.55); warp(o,*row,W/2,cy,s,0)
    f=.55*math.exp(-p*5); o=cv2.addWeighted(o,1-f,np.full_like(o,255)*0+np.array([255,226,160],np.uint8),f,0) if f>.01 else o
    caps(o,t,[(T['gold']+.0,'Golden hour,\nto the minute.')]); return o
def s_numbers(t):
    o=card()
    for i,x in enumerate((('ads',),('accounts',),('times it asks','where you are'))):
        a=T['numbers']+.02+i*.556; k=cl((t-a)/.1)
        if k>0:
            y=600+i*330; dx=int(40*(1-outc((t-a)/.25))); line(o,'0',y,260,800,k,x=370-dx,anchor='rm')
            for j,l in enumerate(x): line(o,l,y+(22 if len(x)==1 else -22+j*92),84,600,k,x=430+dx,anchor='lm')
    return o
LANG=[('de','Spricht\nsieben Sprachen.'),('es','Habla\nsiete idiomas.'),('pt','Fala\nsete idiomas.'),('fr','Parle\nsept langues.'),('id','Tersedia dalam\ntujuh bahasa.'),('ru','Говорит\nна семи языках.'),('en','It speaks\nseven languages.')]
def s_langs(t):
    p=t-T['langs']; o=bg('dawn',min(85,(p+.02)*30)); STEP=.38; i=min(6,max(0,int(p/STEP))); dev=lambda l:once(('L',l),lambda:device(app(V+f'video/lang-{l}.png'),PHW)); word=lambda i,k:cap(o,LANG[i][1],k,font=FR(82) if LANG[i][0]=='ru' else None); q=ease((p-i*STEP)/.13) if i else 1
    if q<1: put(o,dev(LANG[i-1][0]),W/2,TOP); im,a=dev(LANG[i][0]); blend(o,im,a,round(W/2-a.shape[1]/2),TOP,q); word(i-1,1-q); word(i,q)
    else: put(o,dev(LANG[i][0]),W/2,TOP); word(i,1)
    return o
FISH='''<svg xmlns="http://www.w3.org/2000/svg" width="560" height="300" viewBox="-40 0 420 225"><defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#1c2c4a"/><stop offset=".48" stop-color="#4f6d8c"/><stop offset=".72" stop-color="#c9b9b4"/><stop offset="1" stop-color="#f3d9c2"/></linearGradient></defs>
<path d="M44 112C20 92 2 66-30 48c10 28 12 44 10 62-2 20-8 36-22 62 34-14 56-34 86-52z" fill="#22344f"/><path d="M150 62c16-26 46-40 84-40-6 18-4 28 6 44z" fill="#22344f"/><path d="M196 158c-4 20-18 34-40 42 0-18 0-32 8-46z" fill="#3a5069"/><path d="M96 146c-4 14-14 24-30 28 2-14 4-24 10-34z" fill="#3a5069"/>
<path d="M36 112C92 60 180 44 262 62c44 10 78 30 100 54-6 6-14 8-22 12-52 34-128 44-200 32-44-8-80-26-104-48z" fill="url(#g)"/><path d="M286 74c-14 20-14 48 2 72" fill="none" stroke="#1c2c4a" stroke-opacity=".5" stroke-width="4"/><g fill="#1c2c4a" fill-opacity=".34"><circle cx="120" cy="92" r="6"/><circle cx="150" cy="80" r="5"/><circle cx="182" cy="88" r="6"/><circle cx="214" cy="76" r="5"/><circle cx="244" cy="90" r="6"/><circle cx="166" cy="102" r="4"/><circle cx="228" cy="104" r="4"/></g><circle cx="318" cy="96" r="10" fill="#e9cf9a"/><circle cx="319" cy="96" r="7" fill="#0b1020"/><circle cx="321.500" cy="93" r="2" fill="#fff"/><path d="M360 116c-12 3-22 3-32 0" fill="none" stroke="#1c2c4a" stroke-width="3.500" stroke-linecap="round"/></svg>'''
def fish():
    if not os.path.exists('fish3.png'):
        from playwright.sync_api import sync_playwright
        with sync_playwright() as p: b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); g=b.new_page(viewport={'width':560,'height':300},device_scale_factor=2); g.set_content('<body style="margin:0;background:transparent">'+FISH); g.screenshot(path='fish3.png',omit_background=True); b.close()
    a=np.array(Image.open('fish3.png').convert('RGBA')); c,m=a[...,:3].copy(),a[...,3].copy()
    for _ in range(4): e=cv2.dilate(c,np.ones((3,3),np.uint8)); c[m==0]=e[m==0]
    return c,m
def slough():
    """the bank with its cattails (rgb, alpha) and the depth of the water at each place, 0 on land"""
    x=np.arange(W); shore=1500+7*np.sin(x/210+.6)+4*np.sin(x/71)+2*np.sin(x/23); k=3; m=Image.new('L',(W*k//2,H*k//2),0); d=ImageDraw.Draw(m); q=k/2; r=np.random.default_rng(12)
    d.polygon([(a*q,(b-5)*q) for a,b in zip(x[::6],shore[::6])]+[(a*q,(b+4)*q) for a,b in zip(x[::-6],shore[::-6])],fill=255)
    def reed(x0,y0,h,lean,w,tail):
        p=[(x0+lean*(u**2),y0-h*u) for u in np.linspace(0,1,12)]; d.line([(a*q,b*q) for a,b in p],fill=255,width=max(1,int(w*q)))
        if tail: a,b=p[9]; c,e=p[11]; d.line([(a*q,b*q),(c*q,e*q)],fill=255,width=int(w*4.2*q)); [d.ellipse(((u-w*2.1)*q,(v-w*2.1)*q,(u+w*2.1)*q,(v+w*2.1)*q),fill=255) for u,v in ((a,b),(c,e))]; d.line([(c*q,e*q),((c+lean*.06)*q,(e-h*.09)*q)],fill=255,width=max(1,int(w*q)))
    for _ in range(200): a=r.uniform(0,W); reed(a,shore[int(a)]+3,r.uniform(10,34)*(1.5 if r.random()<.15 else 1),r.uniform(-9,12),1.6,False)
    for c in (60,90,330,360,620,860,890,1010):
        for _ in range(4): a=np.clip(c+r.normal(0,16),0,W-1); reed(a,shore[int(a)]+4,r.uniform(46,82),r.uniform(-9,13),2.1,r.random()<.6)
    for c,n in ((10,8),(1060,8)):
        for _ in range(n): a=c+r.normal(0,48); reed(a,H+20,r.uniform(190,330),r.uniform(-34,40),5,r.random()<.55)
    return np.array(m.resize((W,H),Image.LANCZOS)),shore
def lake(i,t):
    """a slough in front of the field: the sky lies in it, with small waves that grow towards us"""
    o=bg('lake',i); reeds,shore=once('slough',slough); sky=once('skyonly',lambda:rgb('bg/skyonly.png')); y=np.arange(1484,H).astype(np.float32)[:,None]; x=np.arange(W).astype(np.float32)[None]; d=np.clip((y-shore[None])/(H-1499),0,1).astype(np.float32)
    my=1385-d*900+(1+12*d)*np.sin(y*(.9-.62*d)+t*3.1+2.2*np.sin(x/230+t*.8)); mx=x+(1+14*d)*np.sin(y*(.5-.3*d)-t*2.3+x/310)
    w=cv2.remap(sky,mx.astype(np.float32),my.astype(np.float32),cv2.INTER_LINEAR,borderMode=cv2.BORDER_REFLECT).astype(np.float32); bank=np.clip((y-shore[None]-2-5*np.sin(x/19+t*2)*np.sin(x/47))/20,0,1)[...,None]; w=w*(.9-.12*d[...,None])*(.42+.58*bank); a=np.clip(y-shore[None]+.5,0,1)[...,None]
    o[1484:]=(o[1484:]*(1-a)+w*a).astype(np.uint8); blend(o,once('ink',lambda:np.full((H,W,3),(20,18,34),np.uint8)),reeds,0,0); return o
def ring(o,cx,cy,p,k):
    if not 0<p<1: return
    m=np.zeros((H,W),np.uint8)
    for j in range(3):
        q=p-j*.16
        if q>0: cv2.ellipse(m,(int(cx*8),int(cy*8)),(int((30+330*q)*8),int((7+62*q)*8)),0,0,360,int(200*(1-q)*(1-p)),3,cv2.LINE_AA,3)
    blend(o,np.full((H,W,3),(255,226,214),np.uint8),m,0,0,k)
def drops(o,cx,cy,q,n,seed):
    if not 0<q<.9: return
    r=np.random.default_rng(seed); m=np.zeros((H,W),np.uint8)
    for vx,vy,s in zip(r.uniform(-230,230,n),r.uniform(-640,-200,n),r.uniform(2,6,n)):
        x,y=cx+vx*q,cy+vy*q+900*q*q
        if y<cy+14: cv2.circle(m,(int(x*8),int(y*8)),int(s*8*(1-q*.5)),215,-1,cv2.LINE_AA,3)
    blend(o,np.full((H,W,3),(255,236,226),np.uint8),m,0,0)
def s_fish(t):
    p=t-T['fish']; o=lake(min(67,p*30),t); cx=640
    d=once('fish',lambda:device(app(O+'solunar.png'),620)); put(o,d,W/2,TOP); r=.42+.0*p; a=(p-.42)/1.28; x0,x1=130,890
    for x,b in ((x0+30,.42),(x1-10,1.66)): ring(o,x,1752,(p-b)/1.5,1)
    if 0<a<1:
        x=x0+(x1-x0)*a; y=1790-2060*a*(1-a)*1.06; th=math.degrees(math.atan2(-2120*(1-2*a),(x1-x0)))*.8; lay=np.zeros((H,W),np.uint8); f=once('fishpic',fish); q=o.copy(); warp(o,f[0],f[1],x,y,.56,th); o[1754:]=q[1754:]
    drops(o,x0+30,1754,p-.5,26,3); drops(o,x1-10,1754,p-1.62,34,5)
    cap(o,'And when, by tradition,\nthe fish bite.',ease((p-.12)/.25),y=60,size=76) if False else caps(o,t,[(T['fish']+.1,'And when, by tradition,\nthe fish bite.')]); return o
def s_end(t):
    p=t-T['end']; o=card(); icon(o,W//2,690,460,-150*math.exp(-p*1.6)+(0)); line(o,'WeatherAPP Libre',1070,108,800,cl(p/.12)); line(o,'On Google Play.',1190,58,400,cl((p-.5)/.25))
    k=cl((p-.95)/.25)
    if k>0: a=once('pill',lambda:rr(640,96,24)); blend(o,once('pc',lambda:np.full((96,640,3),INK,np.uint8)),a,W//2-320,1310,k); line(o,'www.weatherapplibre.ca',1359,46,600,k,fill=(246,232,212))
    return o
SC=[('title',s_title,0),('globe',s_globe,.4),('models',s_models,.25),('charts',s_charts,.25),('storm',s_storm,.2),('quiet',s_quiet,.3),('gold',s_gold,.12),('numbers',s_numbers,.12),('langs',s_langs,.12),('fish',s_fish,.25),('end',s_end,.12)]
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
        for x in sys.argv[2:]: Image.fromarray(frame(float(x))).save(f'chk2/{float(x):05.2f}.png')
    else: render(float(sys.argv[1]),float(sys.argv[2]),sys.argv[3])
