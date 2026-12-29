# The two shapes Google Ads also asks for: square (1200 x 1200) and tall portrait (1080 x 1920).
import ads,film_portrait as f
from PIL import Image
import cv2,numpy as np
def make(W,H,up,y,size,top,w,name):
    f.W,f.H=W,H; f.SH.clear()
    o=ads.back(False,'dawn',up)
    if W==H: m=np.zeros((H,W),np.uint8); cv2.circle(m,(900,216),36,255,-1); o=cv2.inpaint(o,m,9,cv2.INPAINT_TELEA) # the moon would stand behind a letter
    ads.phone(o,ads.played(7.2),W/2,top,w)
    ads.words(o,['Watch the next','24 hours go by.'],W/2,y,size,anchor='m')
    i=Image.fromarray(o); assert i.size==(W,H); i.save(f'ads/{name}.png',optimize=True); return i
a=make(1200,1200,.72,62,112,345,600,'square-01-next-24-hours')
b=make(1080,1920,0,230,118,570,800,'tall-portrait-01-next-24-hours')
s=Image.new('RGB',(1290,960),(120,120,120)); s.paste(a.resize((740,740)),(0,0)); s.paste(b.resize((540,960)),(750,0)); s.save('t.jpg')
