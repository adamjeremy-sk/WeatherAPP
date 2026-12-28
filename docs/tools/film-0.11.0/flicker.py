import subprocess,numpy as np,sys
f=sys.argv[1]; w,h=480,270
p=subprocess.Popen(['ffmpeg','-v','error','-i',f,'-vf',f'scale={w}:{h}:flags=area','-pix_fmt','rgb24','-f','rawvideo','-'],stdout=subprocess.PIPE); F=[]
while (b:=p.stdout.read(w*h*3)) and len(b)==w*h*3: F.append(np.frombuffer(b,np.uint8).reshape(h,w,3).astype(np.int16))
F=np.stack(F); m=F.mean((1,2,3)); n=len(F)
spike=np.array([0]+[np.minimum(np.abs(F[i]-F[i-1]),np.abs(F[i]-F[i+1])).mean() if i+1<n else 0 for i in range(1,n)])
flip=np.array([0]+[abs(m[i]-(m[i-1]+m[i+1])/2) if i+1<n else 0 for i in range(1,n)])
med=np.median(spike); print('frames',n)
b=[(round(i/60,2),round(float(spike[i]),2),round(float(flip[i]),2)) for i in range(n) if flip[i]>.6]; print('sudden brightness flips',len(b)); print(b[:70])
print('per second: mean spike'); print(' '.join(f'{s}:{spike[s*60:(s+1)*60].mean():.2f}' for s in range(n//60)))
