# Les ciels et les mers des cinq modèles, à partir de l'image peinte d'origine
import numpy as np, cv2, sys
from PIL import Image
O='/home/claude/ap/page/out/'; W,H=1080,2340; HP=.7188; yh=int(H*HP)
base=np.asarray(Image.open(O+'fond.jpg').convert('RGB')).astype(np.float32)/255.
X,Y=np.meshgrid((np.arange(W)+.5)/W,(np.arange(H)+.5)/H)          # Y : 0 en haut, HP à l'horizon
def ss(a,b,x): k=np.clip((x-a)/(b-a),0,1); return k*k*(3-2*k)
def c(*v): return np.array(v,np.float32)
def bruit(fx,fy,g,o=5,p=.5):
    r=np.random.default_rng(g); z=np.zeros((H,W),np.float32); a=1.; s=0
    for k in range(o):
        n=(max(2,int(fy*2**k))+3,max(2,int(fx*2**k))+3); q=cv2.resize(r.random(n).astype(np.float32),(int(W*1.2),int(H*1.2)),interpolation=cv2.INTER_CUBIC)[:H,:W]; z+=q*a; s+=a; a*=p
    return z/s
def deforme(z,dx,dy): return cv2.remap(z,(X*W+dx).astype(np.float32),(Y*H+dy).astype(np.float32),cv2.INTER_LINEAR,borderMode=cv2.BORDER_REFLECT)
def lum(a): return (a*c(.3,.55,.15)).sum(-1)
def reteinte(a,chaud,froid,g=1.,fonce=(0,0,0)):
    """L'or devient « chaud », le turquoise devient « froid » ; les reflets gardent leur force."""
    L=lum(a); w=np.clip((a[...,0]-a[...,2])/(a.sum(-1)+.06)*4.2+.04,0,1)[...,None]; t=w*c(*chaud)+(1-w)*c(*froid); t=t/np.maximum((t*c(.3,.55,.15)).sum(-1,keepdims=True),1e-3)
    y=L[...,None]*t*g; bl=np.clip((L[...,None]-.62)/.38,0,1); y=y*(1-bl)+np.maximum(y,L[...,None])*bl; return y+c(*fonce)
def nuages(fx,fy,g,seuil,dens=5.,sigma=.10,vers=(1.,-.6),pas=9.,etire=1.,crete=0.):
    """Des nuages en volume : on avance vers la lumière et on compte la brume traversée. Rend présence et lumière."""
    w1=bruit(3,5,g+1,4)-.5; w2=bruit(3,5,g+2,4)-.5; z=bruit(fx,fy,g,7,.55)
    if crete: z=z*(1-crete)+crete*(1-np.abs(2*bruit(fx*1.6,fy*1.6,g+5,6,.55)-1))
    z=deforme(z,w1*170*etire,w2*60); D=np.clip(z-seuil,0,1)*dens; S=np.zeros_like(D); n=np.hypot(*vers)
    for i in range(1,13): S+=deforme(D,np.full_like(D,vers[0]/n*pas*i),np.full_like(D,vers[1]/n*pas*i))
    return 1-np.exp(-D*3.2),np.exp(-S*sigma*3.)
def fini(a,n):
    if n!='fond1.jpg': k=(gal*.42*ss(.02,.10,lum(base)))[...,None]*ciel; a=a*(1-k)+np.maximum(base,a*.6)*k
    r=np.random.default_rng(9); a=a+(r.random((H,W,1)).astype(np.float32)-.5)*.010; Image.fromarray((np.clip(a,0,1)*255+.5).astype('uint8')).save(O+n,quality=91,subsampling=0)
ciel=(Y<HP)[...,None]; et=np.clip(base-cv2.GaussianBlur(base,(0,0),3.2),0,1)*ciel                       # les étoiles et les grains de la galaxie
gal=ss(.05,.32,cv2.GaussianBlur(lum(base),(0,0),18))*ss(.27,.17,Y)

coul=(base-lum(base)[...,None])*gal[...,None]*ciel              # les couleurs d'origine de la galaxie
def m2():                                                # Pleine lune
    a=reteinte(base,(.86,.93,1.),(.17,.46,.78),.92); dg=c(.006,.016,.040)*(1-Y[...,None])+c(.020,.050,.095)*Y[...,None]/HP; s=a*.80+dg*.9
    s=s*(1-ss(.50,.70,Y)[...,None]*.75)+(c(.055,.105,.175)*ss(.42,.70,Y)[...,None])*.85                 # plus de couchant doré
    lx=np.exp(-(((X-.12)/.42)**2+((Y-.600)/.13)**2))[...,None]; s=s+c(.16,.25,.36)*lx*.75
    n,l=nuages(4,15,40,.50,5.,.10,(-1.,.25),9.,1.6); m=ss(.38,.56,Y)*ss(.72,.66,Y); s=s*(1-(n*m*.55)[...,None])+(c(.10,.15,.22)*(1-l[...,None])+c(.52,.64,.80)*l[...,None])*(n*m*(.18+.55*lx[...,0]))[...,None]
    e=reteinte(base,(.88,.95,1.),(.12,.40,.66),.98); e=e*.92+c(.003,.012,.026)
    s=s+coul*.45; return s*ciel+e*(1-ciel)
def m3():                                                # Aube de Fajr
    p=[(0,(.030,.062,.140)),(.12,(.060,.095,.200)),(.24,(.170,.165,.300)),(.36,(.400,.270,.390)),(.47,(.660,.390,.420)),(.57,(.860,.520,.420)),(.65,(.960,.660,.440)),(.7188,(1.,.800,.540)),(1.,(1.,.80,.54))]
    g=np.dstack([np.interp(Y,[q[0] for q in p],[q[1][i] for q in p]) for i in range(3)]).astype(np.float32); d=np.exp(-(((X-.90)/.55)**2+((Y-.655)/.16)**2))[...,None]
    s=g*(.80+.35*d)+c(.42,.20,.06)*d*.55; ga=reteinte(base,(1.,.80,.72),(.36,.66,.86),1.); s=s+ga*(ss(.34,.08,Y)*.85)[...,None]+coul*.55
    n,l=nuages(3.2,26,71,.49,4.2,.085,(.8,.55),10.,2.2); m=ss(.34,.52,Y)*ss(.72,.64,Y)*.85; br=c(1.,.70,.56)*l[...,None]+c(.40,.26,.40)*(1-l[...,None]); br=br+c(.24,.12,.02)*d*l[...,None]; s=s*(1-(n*m)[...,None])+br*(n*m)[...,None]
    n2,l2=nuages(4,60,93,.53,4.,.07,(.8,.55),10.,3.); m2_=ss(.20,.36,Y)*ss(.58,.42,Y); s=s+(c(.90,.50,.50)*l2[...,None]*.30)*(n2*m2_)[...,None]
    e=reteinte(base,(1.,.70,.48),(.36,.62,.70),1.02,(.030,.030,.045)); f=ss(HP+.26,HP,Y)[...,None]; e=e+c(.42,.24,.22)*f*.62+c(.055,.036,.062)
    return s*ciel+e*(1-ciel)
def m4():                                                # Jardin turquoise
    p=[(0,(.006,.070,.098)),(.18,(.010,.120,.150)),(.34,(.022,.215,.235)),(.50,(.075,.390,.380)),(.62,(.330,.640,.560)),(.7188,(.800,.880,.640)),(1.,(.8,.88,.64))]
    g=np.dstack([np.interp(Y,[q[0] for q in p],[q[1][i] for q in p]) for i in range(3)]).astype(np.float32); d=np.exp(-(((X-.18)/.60)**2+((Y-.62)/.20)**2))[...,None]
    s=g*(.78+.32*d)+c(.26,.20,.06)*d*.55; s=s+reteinte(base,(1.,.90,.66),(.30,.90,.92),1.05)*(ss(.40,.12,Y)*.82)[...,None]+coul*.35
    n,l=nuages(4.5,16,124,.50,6.,.11,(-.7,-.8),8.,1.1,.35); m=ss(.44,.58,Y)*ss(.75,.67,Y)*(.35+.65*ss(.18,.42,np.abs(X-.5))); br=c(1.,.98,.88)*l[...,None]+c(.24,.56,.55)*(1-l[...,None]); s=s*(1-(n*m)[...,None])+br*(n*m)[...,None]
    n2,l2=nuages(3,48,33,.52,4.,.06,(-.7,-.8),10.,3.); m2_=ss(.22,.40,Y)*ss(.62,.48,Y); s=s+(c(.45,.75,.70)*l2[...,None]*.26)*(n2*m2_)[...,None]
    e=reteinte(base,(1.,.86,.52),(.12,.78,.74),1.16,(.006,.070,.076)); e=e+c(.05,.20,.19)*ss(HP+.27,HP,Y)[...,None]*.62; return s*ciel+e*(1-ciel)
def m5():                                                # Nuit du Destin
    a=reteinte(base,(.96,.90,.62),(.10,.66,.48),.95); s=a*.86+(c(.002,.022,.018)*(1-Y[...,None])+c(.010,.060,.044)*Y[...,None]/HP); s=s*(1-ss(.50,.70,Y)[...,None]*.80)+c(.020,.095,.070)*ss(.44,.70,Y)[...,None]
    d=np.exp(-((X-.5)/.16)**2)[...,None]; s=s+c(.10,.20,.13)*d*ss(.10,.70,Y)[...,None]*.45+coul*.40
    e=reteinte(base,(1.,.86,.50),(.06,.70,.46),.98); return s*ciel+(e*.94+c(.001,.014,.010))*(1-ciel)
F={'2':m2,'3':m3,'4':m4,'5':m5}
for k in (sys.argv[1:] or list(F)): fini(F[k](),'fond%s.jpg'%k)
import shutil; shutil.copy(O+'fond.jpg',O+'fond1.jpg')
im=[Image.open(O+'fond%s.jpg'%k).resize((360,780),Image.LANCZOS) for k in '12345']; s=Image.new('RGB',(1816,780)); [s.paste(i,(j*364,0)) for j,i in enumerate(im)]; s.save('/home/claude/ap/b/v.jpg',quality=90)
