# Un poisson vu d'en haut, peint une fois : corps et écailles (rouge), voiles des nageoires (vert), taches (bleu)
import numpy as np, cv2
from PIL import Image
from scipy.interpolate import PchipInterpolator as PI
W,H=2048,1024
X,Y=np.meshgrid(np.linspace(-1.06,1.02,W),np.linspace(-.52,.52,H))
def ss(a,b,x): k=np.clip((x-a)/(b-a),0,1); return k*k*(3-2*k)
rng=np.random.default_rng(5)
def nuage(ech,g):
    r=np.random.default_rng(g); z=np.zeros((H,W),np.float32)
    for o in range(4):
        n=ech*2**o; a=r.random((n+3,2*n+3)).astype(np.float32); z+=cv2.resize(a,(W,H),interpolation=cv2.INTER_CUBIC)/2**o
    return (z-z.min())/(z.max()-z.min())
xt,xb=.93,-.40                                      # le nez, la base de la queue
k=np.clip((xt-X)/(xt-xb),0,1)
larg=PI([0,.015,.05,.11,.20,.32,.46,.60,.75,.88,1],[.012,.045,.082,.118,.148,.160,.150,.122,.082,.050,.036])(k)
ins=(X<xt+.004)&(X>xb-.10); f=np.abs(Y)/np.maximum(larg,.004)
corps=ss(1.045,.955,f)*ss(xt+.006,xt-.006,X)*ss(xb-.10,xb+.02,X)
bomb=np.sqrt(np.clip(1-f*f,0,1))                    # le corps est bombé
# écailles
e=.030; u=X/e; v=Y/(e*.62); r_=np.floor(v); fx=(u+.5*(r_%2))%1; fy=v-r_
d=np.hypot((fx-.5)*1.05,(fy-.1)*.85); ecaille=ss(.62,.35,d)*.55+ss(.40,.58,d)*ss(.72,.60,d)*.9
zone=ss(.17,.26,k)*ss(1.0,.90,k)*ss(1.0,.80,f)
tete=ss(.215,.195,k)
ouies=np.exp(-((k-.205-.035*(f**2))/.007)**2)*ss(.25,.6,f)
R=(.34+.52*bomb**1.3)*(1-.34*zone*(1-ecaille))+.16*np.exp(-(Y/.020)**2)*ss(.08,.3,k)
R*=(1-.45*ouies)*(1-.10*tete)
R+=.22*np.exp(-((f-.55)/.18)**2)*bomb
yeux=sum(np.exp(-(((X-.795)/.021)**2+((Y-s*.098)/.017)**2)**1.6) for s in (-1,1)); R=R*(1-.75*yeux)+.9*sum(np.exp(-(((X-.802)/.007)**2+((Y-s*.101)/.006)**2)) for s in (-1,1))
R*=corps
# la nageoire du dos : une fine crête
cr=np.exp(-((Y-.008*np.sin(X*14))/.0065)**2)*ss(.34,.40,k)*ss(.80,.66,k); R=R+cr*.35*corps
G=np.zeros_like(X)
def voile(x0,y0,ang,ouv,lon,ray,bord=.06,creux=0.,g=0):
    """Un éventail de rayons souples depuis (x0,y0) : direction, ouverture, longueur"""
    dx,dy=X-x0,Y-y0; D=np.hypot(dx,dy); a=np.arctan2(dy,dx)-ang; a=(a+np.pi)%(2*np.pi)-np.pi
    a=a+.22*(D/lon)**2*np.sign(ang if ang else 1)                     # les rayons se courbent vers l'arrière
    s=a/ouv; L=lon*(1-creux*np.exp(-(s/.30)**2))*(1-.20*s*s)*(1+.030*np.sin(s*9+g)+.018*np.sin(s*23+g*2))
    m=ss(1.0,.93,np.abs(s))*ss(1.0,1-bord,D/L)*ss(.0,.10,D/lon)
    ra=.36+.64*np.abs(np.sin(s*ray+.5*np.sin(D*9+g)))**1.6
    return m*ra*(1.05-.62*(D/L))+m*.55*np.exp(-((D/L-.965)/.022)**2)
G+=voile(xb+.045,0,np.pi,.60,.66,25,.05,.42,1.3)*1.05
for s in (-1,1):
    G=np.maximum(G,voile(.545,s*.115,s*2.18,.50,.300,15,.07,0,2.+s)*.92)
    G=np.maximum(G,voile(.085,s*.100,s*2.45,.40,.185,11,.08,0,4.+s)*.75)
G*=1-.86*corps
B=ss(.56,.64,nuage(5,11)*.65+nuage(9,3)*.35)*corps
# moustaches
for s in (-1,1):
    x=np.linspace(0,1,60); im=np.zeros((H,W),np.uint8); P=np.stack([((.905+.055*x+1.06)/2.08*W),((s*(.045+.055*x**1.4)+.52)/1.04*H)],1)
    cv2.polylines(im,[P.astype(np.int32)],False,255,3,cv2.LINE_AA); G=np.maximum(G,cv2.GaussianBlur(im,(0,0),1.6)/255.*.7)
im=np.dstack([R,G,B]).clip(0,1); im=cv2.resize(cv2.GaussianBlur(im,(0,0),1.6),(512,256),interpolation=cv2.INTER_AREA)
Image.fromarray((im*255+.5).astype('uint8')).save('/home/claude/ap/page/out/poisson.png',optimize=True)
a=np.array([.12,.80,.84]); b=np.array([.85,1,1]); v=im[...,:1]*(a*(1-im[...,2:])+b*im[...,2:])*1.2+im[...,1:2]*(a*.5+b*.5)
o=np.array([1,.56,.16]); w=np.array([1,.92,.7]); v2=im[...,:1]*(o*(1-im[...,2:])+w*im[...,2:])*1.2+im[...,1:2]*(o*.5+w*.5)
Image.fromarray((np.vstack([v,v2]).clip(0,1)*255).astype('uint8')).resize((1024,1024)).save('v.png')
