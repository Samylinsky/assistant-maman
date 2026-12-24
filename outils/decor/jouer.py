import sys, subprocess, math
from film import *
W,H,FPS=720,1544,30; DUR=30.; f=F(W,H); f.E['t']=3.
r=random.Random(4); mots=[]; x=7.4
while x<11.2: d=r.uniform(.10,.24); mots.append((x,d,r.uniform(.55,1.))); x+=d+r.uniform(.03,.13)+(.35 if r.random()<.14 else 0)
niv=lambda T: max([h*math.sin(math.pi*(T-a)/d)**.6 for a,d,h in mots if a<T<a+d] or [0.])
DM=13.2
C=[traverse(2.5,2.4,(-.1,.20),(.45,.05),(1.15,.10),0.,1.),traverse(3.1,2.6,(1.1,.07),(.75,.12),(.25,.26),1.,.85),orbite(4.3,-1,1.,1.,0),traverse(9.4,2.2,(.35,-.02),(.1,.10),(-.12,.30),0.,.8),traverse(11.2,2.4,(1.12,.22),(.6,.08),(-.15,.06),1.,1.),
   traverse(DM+6.0,1.7,(-.12,.238),(.5,.226),(1.2,.212),0.,.9),orbite(DM+7.7,1,0.,1.05,0),traverse(DM+14.6,2.4,(-.1,.05),(.5,.09),(1.1,.26),1.,.9)]
def une(T,dt):
    f.pas(dt,niv(T),6.4<T<7.4 or 11.6<T<12.6); a=min(1.,max(0.,(T-.6)/2.7)); a=a*(1.6-.6*a) if a<1 else 1.
    i=(math.sin((T-3.6)*1.25)*.9*math.exp(-((T-6)/2.4)**2),math.cos((T-3.6)*1.0)*.6*math.exp(-((T-6)/2.4)**2)); tm=T-DM
    return f.image(tm=tm if 0<=tm<17 else -1.,cometes=C,T=T,aube=min(1.,a) if T>.6 else 0.,incl=i)
if len(sys.argv)>1:
    I=[]; n=0
    for z in map(float,sys.argv[1:]):
        while n/FPS<z: f.pas(1/FPS,niv(n/FPS),6.4<n/FPS<7.4); n+=1
        I.append(une(z,1/FPS))
    cv2.imwrite('v.jpg',np.hstack(I)); sys.exit()
o=subprocess.Popen(f'ffmpeg -y -loglevel error -f rawvideo -pix_fmt bgr24 -s {W}x{H} -r {FPS} -i - -vf format=rgb24,format=yuv420p -c:v libx264 -crf 20 -preset medium -movflags +faststart ../apercu/Nour-decor-vivant.mp4'.split(),stdin=subprocess.PIPE)
t0=time.time()
for k in range(int(FPS*DUR)): o.stdin.write(une(k/FPS,1/FPS).tobytes())
o.stdin.close(); print(o.wait(),round(time.time()-t0),'s')
