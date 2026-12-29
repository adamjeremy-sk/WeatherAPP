# The pictures of the ad: ten ideas, each laid out for 1200 x 628 and 1200 x 1500. Uses the parts of film_portrait.py and the app's pictures in /home/claude/shots.
import film_portrait as f,cv2,numpy as np,math,sys,subprocess
from PIL import Image,ImageDraw
S='/home/claude/shots/'; DARK='/mnt/user-data/uploads/WeatherAPP/evidence/google-play-0.11.0/8-dark-sky.png'; TAN=f.TAN; INK=f.INK
def size(land):
    f.W,f.H=(1200,628) if land else (1200,1500); f.SH.clear()
def back(land,name,up=.5):
    p={'land':f'bgl/{name}-000.jpg'}.get('land') if land else (f'bgp/{name}-000.jpg' if name in('day','dark') else f'bg/{name}-{ {"gold":40,"night":30,"dusk":20,"blue":20,"dawn":40}.get(name,0):03d}.jpg')
    a=cv2.cvtColor(cv2.imread(p),cv2.COLOR_BGR2RGB); s=f.W/a.shape[1]; a=cv2.resize(a,(f.W,round(a.shape[0]*s)),interpolation=cv2.INTER_AREA if s<1 else cv2.INTER_CUBIC); y=int((a.shape[0]-f.H)*up); return a[y:y+f.H].copy()
def words(o,lines,x,y,size,anchor='l',fill=(255,255,255),dark=True,lead=1.12):
    """[lines] with the top of the first at y; x is the left edge or the middle"""
    ft=f.F(800,size); t=Image.new('L',(f.W,f.H),0); d=ImageDraw.Draw(t)
    for i,l in enumerate(lines): d.text((x,y+i*size*lead),l,font=ft,fill=255,anchor=('l' if anchor=='l' else 'm')+'a')
    t=np.array(t); 
    if dark: s=np.clip(cv2.GaussianBlur(t,(0,0),12).astype(float)*1.3+cv2.GaussianBlur(t,(0,0),3)*.5,0,190).astype(np.uint8); f.blend(o,np.full((f.H,f.W,3),(6,12,34),np.uint8),s,0,0)
    f.blend(o,np.full((f.H,f.W,3),fill,np.uint8),t,0,0)
    w=max(ft.getlength(l) for l in lines); assert w<=(f.W*.92 if anchor!='l' else f.W-x),(lines,w)
def text(o,land,lines,ls=70,ps=104,top=96,x=70,**k):
    if land: h=len(lines)*ls*1.12; words(o,lines,x,(f.H-h)/2+4,ls,**k)
    else: words(o,lines,f.W/2,top,ps,anchor='m',**k)
def phone(o,p,cx,top,w,crop=None):
    im=f.rgb(p) if isinstance(p,str) else p
    if crop is not None: im=im[crop:]
    f.put(o,f.device(im,w),cx,top)
def played(sec):
    b=subprocess.run(['ffmpeg','-v','error','-ss',str(sec),'-i',S+'film/play-the-day-regina.mp4','-frames:v','1','-f','rawvideo','-pix_fmt','rgb24','-'],capture_output=True).stdout; return np.frombuffer(b,np.uint8).reshape(2340,1080,3)
def globe(o,cx,cy,w):
    im=f.rgb(S+'website/globe.png'); y,x=np.mgrid[0:2340,0:1080].astype(np.float32); v=np.sqrt(((x-540)/505)**2+((y-1030)/470)**2); a=(np.clip((1.02-v)/.16,0,1)*255).astype(np.uint8); s=w/1010; im,a=im[540:1520],a[540:1520]; h=round(980*s); q=round(1080*s); f.blend(o,cv2.resize(im,(q,h),interpolation=cv2.INTER_AREA),cv2.resize(a,(q,h),interpolation=cv2.INTER_AREA),round(cx-q/2),round(cy-490*s))
def a01(L): # no words: Google asks for one picture without them
    o=back(L,'night',.35 if L else .25); globe(o,600,300 if L else 720,620 if L else 1120); return o
def a02(L):
    o=back(L,'dawn',.5 if L else .8); phone(o,played(7.2),900 if L else 600,50 if L else 390,400 if L else 720); text(o,L,['Watch the next','24 hours go by.'],74,118,90); return o
def a03(L):
    o=back(L,'gold',.6 if L else .8); g=f.rgb(S+'video/golden.png'); w=400 if L else 700; cx=900 if L else 600; top=50 if L else 390; phone(o,g,cx,top,w); y0,y1=f.ROW; r=g[y0:y1,f.ROWX[0]:f.ROWX[1]]; rw=560 if L else 1040; r=cv2.resize(r,(rw,round(r.shape[0]*rw/r.shape[1])),interpolation=cv2.INTER_AREA if rw<999 else cv2.INTER_CUBIC); a=f.rr(rw,r.shape[0],22 if L else 34); X=round(cx-rw/2); X=min(X,f.W-rw-24); Y=400 if L else 1080; f.shadow(o,a,X,Y); f.blend(o,r,a,X,Y); text(o,L,['Golden hour,','to the minute.'],74,124,90,x=60); return o
def a04(L):
    o=back(L,'blue',.5 if L else .8); im=f.rgb(S+'charts/forecasts.png'); w=660 if L else 1090
    f.put(o,f.device(im,w),840 if L else 600,140 if L else 560); text(o,L,['How good','was the','forecast?'] if L else ['How good was','the forecast?'],78,132,140,x=56); return o
def a05(L):
    o=back(L,'dawn',.5 if L else .8); im=f.rgb(S+'charts/days.png'); w=680 if L else 1090
    f.put(o,f.device(im,w),830 if L else 600,130 if L else 560); text(o,L,['What was','forecast.','What came.'] if L else ['What was forecast.','What came.'],72,118,150,x=54); return o
def a06(L):
    o=back(L,'dusk',.5 if L else .8)
    for i,(m,n,v,c) in enumerate(f.MOD):
        if L: cx,y,w=160+i*220,300,190
        else: cx,y,w=((220,470,280),(600,470,280),(980,470,280),(410,1010,280),(790,1010,280))[i]
        phone(o,S+f'video/model-{m}.png',cx,y,w)
    if L: words(o,['Five forecasts. You pick.'],600,60,82,anchor='m'); [words(o,[v],160+i*220,196,64,anchor='m') for i,(m,n,v,c) in enumerate(f.MOD)]
    else: words(o,['Five forecasts.','You pick.'],600,90,128,anchor='m')
    return o
def a07(L):
    o=f.winter_(back(L,'eve',.5 if L else .8),L); phone(o,S+'website/warning.png',880 if L else 600,60 if L else 400,470 if L else 800); text(o,L,['Official','warnings,','straight from','the source.'] if L else ['Official warnings,','straight from the source.'],72,92,120,x=64); return o
def a08(L):
    o=back(L,'dark',.4 if L else .6); phone(o,DARK,900 if L else 600,50 if L else 390,430 if L else 720); text(o,L,['Know when it’s','truly dark.'],80,128,84); return o
def a09(L):
    o=np.full((f.H,f.W,3),TAN,np.uint8)
    for i,t in enumerate(('ads','accounts','subscriptions')):
        if L: y=95+i*150; words(o,['0'],150,y,150,fill=INK,dark=False); words(o,[t],290,y+58,82,fill=INK,dark=False)
        else: y=250+i*290; words(o,['0'],170,y,270,fill=INK,dark=False); words(o,[t],400,y+112,112,fill=INK,dark=False)
    f.memo.clear(); s=250 if L else 190; f.icon(o,1010 if L else 600,314 if L else 1290,s,-20); return o
def a10(L):
    o=back(L,'eve' if L else 'dusk',.5 if L else .8); phone(o,S+'website/solunar.png',930 if L else 600,60 if L else 390,380 if L else 700); c,m=f.fish(); (x,y,s,a)=(690,492,.40,-14) if L else (560,1130,.95,-14); f.warp(o,c,m,x,y,s,a); text(o,L,['When, by','tradition,','the fish bite.'] if L else ['When, by tradition,','the fish bite.'],70,116,96,x=60); return o
def winter_(a,L):
    r=np.random.default_rng(5); m=np.zeros((f.H,f.W),np.uint8)
    for x,y,s in zip(r.random(260)*f.W,r.random(260)*f.H,r.random(260)): cv2.circle(m,(int(x*8),int(y*8)),int((1.2+s*3.6)*8),int(120+110*s),-1,cv2.LINE_AA,3)
    f.blend(a,np.full((f.H,f.W,3),255,np.uint8),m,0,0); return a
f.winter_=winter_
N=['globe','next-24-hours','golden-hour','how-good-was-the-forecast','forecast-and-actual','five-forecasts','official-warnings','dark-sky','zero-ads','fish']
if __name__=='__main__':
    for i,n in enumerate(N):
        for L in (True,False):
            size(L); o=globals()[f'a{i+1:02d}'](L); Image.fromarray(o).save(f'ads/{"landscape" if L else "portrait"}-{i+1:02d}-{n}.png',optimize=True)
    from glob import glob
    for k,(w,h,c) in {'landscape':(620,324,3),'portrait':(400,500,5)}.items():
        q=sorted(glob(f'ads/{k}-*.png')); s=Image.new('RGB',(c*(w+8),math.ceil(len(q)/c)*(h+8)),(120,120,120))
        for i,p in enumerate(q): s.paste(Image.open(p).resize((w,h),Image.LANCZOS),((i%c)*(w+8),i//c*(h+8)))
        s.save(f'sheet-{k}.jpg',quality=90)
