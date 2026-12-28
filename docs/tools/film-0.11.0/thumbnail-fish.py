import film as f,numpy as np
from PIL import Image,ImageDraw,ImageFilter
o=f.lake(20,41.2); im,a=f.fish(); f.ring(o,860,1006,.35,1); f.ring(o,860,1006,.2,1); f.drops(o,860,1006,.34,34,3)
i=Image.fromarray(o); t=Image.new('L',i.size,0); d=ImageDraw.Draw(t); F=f.F(800,150)
for k,l in enumerate(('Weather,','and the light','it comes in.')): d.text((96,84+k*160),l,font=F,fill=255)
s=t.filter(ImageFilter.GaussianBlur(16)); i=Image.composite(Image.new('RGB',i.size,(10,16,44)),i,s.point(lambda v:int(v*.6))); i.paste((255,255,255),(0,0),t)
o=np.array(i); f.warp(o,im,a,1190,690,.68,-24); Image.fromarray(o).save('thumbnail-fish.png')
