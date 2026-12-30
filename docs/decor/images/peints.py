# La lune, la tortue et la raie : peintes une fois, animées ensuite dans la page
import numpy as np, cv2, sys
from PIL import Image
O='/home/claude/ap/page/out/'
def ss(a,b,x): k=np.clip((x-a)/(b-a),0,1); return k*k*(3-2*k)
def bruit(h,w,n,g,o=5,p=.5):
    r=np.random.default_rng(g); z=np.zeros((h,w),np.float32); a=1; s=0
    for k in range(o):
        m=n*2**k; q=cv2.resize(r.random((int(m*h/w)+3,m+3)).astype(np.float32),(int(w*1.15),int(h*1.15)),interpolation=cv2.INTER_CUBIC)[:h,:w]; z+=q*a; s+=a; a*=p
    return z/s
def rang(im,nom,taille,al=None):
    q=np.dstack([im,al]) if al is not None else im; q=cv2.resize(q.astype(np.float32),taille,interpolation=cv2.INTER_AREA)
    if al is not None: q[...,:3]=np.where(q[...,3:]>.003,q[...,:3],0)
    Image.fromarray((np.clip(q,0,1)*255+.5).astype('uint8')).save(O+nom,quality=93,method=6,exact=True)
def lune():
    N=1024; Y,X=np.mgrid[0:N,0:N].astype(np.float32); X=(X+.5)/N*2-1; Y=(Y+.5)/N*2-1; R=np.hypot(X,Y); Z=np.sqrt(np.clip(1-R*R,0,1)); rng=np.random.default_rng(8)
    h=bruit(N,N,10,1,6)*.35; mer=np.zeros((N,N),np.float32)
    for x,y,r in ((-.30,-.42,.30),(.12,-.36,.20),(.34,-.12,.19),(.46,.10,.14),(-.52,-.02,.30),(-.40,.30,.20),(-.12,.10,.14),(.62,-.30,.10)): mer=np.maximum(mer,ss(1.42,.55,np.hypot(X-x,Y-y)/r+ (bruit(N,N,11,int(abs(x*90))+3,5)-.5)*1.7))
    for _ in range(420):
        a,q=rng.uniform(0,6.28),np.sqrt(rng.uniform(0,.95)); x,y=q*np.cos(a),q*np.sin(a); r=.010+.055*rng.random()**5; f=max(.35,np.sqrt(1-q*q)); dx,dy=X-x,Y-y; u=(dx*np.cos(a)+dy*np.sin(a))/f; v=-dx*np.sin(a)+dy*np.cos(a); d=np.hypot(u,v)/r
        if r<.004: continue
        m=d<1.8; h[m]+=(np.where(d<1,(d*d-1)*.55,0)+np.exp(-((d-1.03)/.16)**2)*.38)[m]*r*9*.35
    gy,gx=np.gradient(cv2.GaussianBlur(h,(0,0),1.4)); relief=np.clip(1-(gx*.8+gy*.6)*12,.62,1.35)
    ray=np.zeros((N,N),np.float32)
    for x,y,L,k in ((-.12,.70,1.1,17),(-.38,-.10,.42,13),(.10,.05,.26,11),(-.62,-.32,.30,12)):
        dx,dy=X-x,Y-y; d=np.hypot(dx,dy); an=np.arctan2(dy,dx); ray+=np.exp(-d/L*2.4)*(.35+.65*np.clip(np.sin(an*k+3*np.sin(an*3)),0,1)**2)*ss(.0,.05,d)*.30+np.exp(-(d/.035)**2)*.4
    b=.80+.16*(bruit(N,N,30,5,5)-.5)+ray*(1-.4*mer); b=b*(1-.36*mer)*relief*(.80+.20*Z**.5); c=b[...,None]*np.array([1.,.985,.94]); c=c*(1-mer[...,None]*np.array([.05,.02,-.05]))
    rang(np.clip(c*1.02,0,1)*(R<1.02)[...,None],'lune.webp',(320,320))
W,H=2048,1434; Y,X=np.mgrid[0:H,0:W].astype(np.float32); X=(X+.5)/W*2-1; Y=((Y+.5)/H*2-1)*.7
def poly(P,flou=0):
    im=np.zeros((H,W),np.uint8); cv2.fillPoly(im,[np.stack([(np.array(P)[:,0]+1)/2*W,(np.array(P)[:,1]/.7+1)/2*H],1).round().astype(np.int32)],255,cv2.LINE_AA); im=im.astype(np.float32)/255; return cv2.GaussianBlur(im,(0,0),flou) if flou else im
def courbe(P,n=160):
    from scipy.interpolate import splprep,splev
    P=np.array(P,float); t,_=splprep([np.r_[P[:,0],P[0,0]],np.r_[P[:,1],P[0,1]]],s=0,per=True); return np.stack(splev(np.linspace(0,1,n),t),1)
def cellules(P,asp=1.):
    d=np.stack([np.hypot(X-x,(Y-y)*asp) for x,y in P]); s=np.sort(d,0)[:2]; return s[1]-s[0],s[0],d.argmin(0)
def ombre(m,r):                                                   # un léger volume à partir du bord
    from scipy.ndimage import distance_transform_edt as dt
    d=dt(m>.5)/W*2; k=np.clip(d/r,0,1); return np.sqrt(np.clip(1-(1-k)**2,0,1))
def tortue():
    rng=np.random.default_rng(2); G=np.array([1.,.74,.34]); T=np.array([.10,.62,.56]); S=np.array([.05,.20,.18]); B=np.array([.86,.96,.80])
    al=np.zeros((H,W),np.float32); c=np.zeros((H,W,3),np.float32)
    pts=[(x+rng.normal(0,.008),y+rng.normal(0,.008)) for x in np.arange(-1,1,.034) for y in np.arange(-.7,.7,.034)]
    # les membres, à petites écailles
    d2=np.full((H,W),9.,np.float32); d1=d2.copy()
    from scipy.spatial import cKDTree
    dd,_=cKDTree(pts).query(np.stack([X.ravel(),Y.ravel()],1),k=2); bo=(dd[:,1]-dd[:,0]).reshape(H,W); peau=(S*1.5+(T*.75)*0)[None,None]*(.6+.6*ss(0,.012,bo))[...,None]+B*.42*ss(.007,.001,bo)[...,None]
    mem=[]
    for s in (1,-1):
        mem.append(courbe([(.34,.24*s),(.36,.34*s),(.27,.47*s),(.10,.60*s),(-.08,.672*s),(-.16,.668*s),(-.10,.60*s),(.02,.48*s),(.10,.36*s),(.14,.26*s)]))
        mem.append(courbe([(-.42,.20*s),(-.52,.30*s),(-.66,.37*s),(-.76,.385*s),(-.76,.34*s),(-.68,.27*s),(-.58,.18*s),(-.48,.12*s)]))
    mem.append(courbe([(-.60,.035),(-.74,.012),(-.80,0),(-.74,-.012),(-.60,-.035)]))
    for P in mem: m=poly(P,1.2); v=ombre(m,.10); c=c*(1-m[...,None])+peau*(.45+.75*v)[...,None]*m[...,None]; al=np.maximum(al,m)
    te=courbe([(.46,.085),(.58,.112),(.70,.098),(.79,.050),(.82,0),(.79,-.050),(.70,-.098),(.58,-.112),(.46,-.085)]); m=poly(te,1.2); v=ombre(m,.10); c=c*(1-m[...,None])+peau*1.15*(.5+.75*v)[...,None]*m[...,None]; al=np.maximum(al,m)
    for s in (1,-1): e=np.exp(-(((X-.715)/.016)**2+((Y-.078*s)/.012)**2)**1.5)[...,None]; c=c*(1-e)+e*.02+np.exp(-(((X-.719)/.005)**2+((Y-.081*s)/.004)**2))[...,None]*.8
    # la carapace
    a=np.linspace(0,2*np.pi,200,endpoint=False); rx=np.where(np.cos(a)>0,.52,.60); K=np.stack([-.06+rx*np.cos(a)*(1-.04*np.sin(a)**2),.405*np.sin(a)*(1+.10*np.cos(a))*(1-.10*np.clip(-np.cos(a),0,1)**2)],1); m=poly(K,1.2); vol=ombre(m,.42)
    V=[(.30,0),(.10,0),(-.12,0),(-.34,0),(-.53,0)]+[(x,y*s) for s in (1,-1) for x,y in ((.22,.235),(-.01,.27),(-.24,.255),(-.44,.185))]
    b,ce,idx=cellules(V); mg=ss(.80,.84,np.hypot((X+.06)/np.where(X>-.06,.52,.60),Y/(.405*(1+.10*np.clip((X+.06)/.55,-1,1)))))
    an=np.arctan2(Y,X+.06); mar=np.abs(np.sin(an*13)); q=np.arctan2(Y-np.array([p[1] for p in V])[idx],X-np.array([p[0] for p in V])[idx]); st=.5+.5*np.sin(q*17+idx*2.1+7*bruit(H,W,14,6,4))
    co=(S*1.2)[None,None]+(T*.55)[None,None]*st[...,None]+(G*.62)[None,None]*(np.exp(-(ce/.085)**2)*(.35+.65*st))[...,None]; li=ss(.020,.004,b); co=co*(1-li[...,None])+G*.95*li[...,None]*.85
    cm=(S*1.3)[None,None]+(T*.60)[None,None]*(.4+.6*mar)[...,None]; lm=ss(.16,.03,mar); cm=cm*(1-lm[...,None])+G*.8*lm[...,None]; lg=np.exp(-((mg-.5)/.30)**2)*(mg>.02)*(mg<.98); co=co*(1-mg[...,None])+cm*mg[...,None]; co=co*(1-lg[...,None]*.7)+G*.9*lg[...,None]*.7
    ec=np.clip(.55+.75*vol-.25*(Y+.1)*1.2,0,1.5)+.35*np.exp(-(((X-.05)/.30)**2+((Y+.13)/.11)**2)); c=c*(1-m[...,None])+co*ec[...,None]*m[...,None]; al=np.maximum(al,m)
    rang(np.clip(c,0,1),'tortue.webp',(640,448),al); return c,al
def raie():
    S=np.array([.030,.085,.150]); T=np.array([.10,.78,.92]); B=np.array([.88,.98,1.])
    d=[(.50,.055),(.44,.13),(.36,.24),(.22,.42),(.06,.58),(-.10,.665),(-.155,.675),(-.16,.62),(-.14,.48),(-.15,.34),(-.21,.20),(-.29,.10),(-.34,.030)]; K=courbe(d+[(x,-y) for x,y in reversed(d)],400); m=poly(K,1.4)
    al=m.copy(); vol=ombre(m,.30); n=bruit(H,W,9,4,5); c=(S*(1.0+.9*vol[...,None]))+T*.10*vol[...,None]
    for s in (1,-1):                                               # les cornes, les taches claires des épaules
        p=poly(courbe([(.43,.145*s),(.52,.150*s),(.60,.122*s),(.635,.088*s),(.60,.072*s),(.54,.082*s),(.47,.072*s)]),1.2); al=np.maximum(al,p); c=c*(1-p[...,None])+(S*1.9+T*.06)*p[...,None]
        q=np.exp(-((((X-.27)*.9+(Y*s-.20)*.55)/.055)**2+(((X-.27)*-.55+(Y*s-.20)*.9)/.17)**2)**1.3)*(.55+.6*n); c=c*(1-q[...,None])+B*q[...,None]*.80
    tq=np.exp(-(Y/(.0075+.012*ss(-.95,-.30,X)))**2)*ss(-.97,-.90,X)*ss(-.25,-.34,X); al=np.maximum(al,np.clip(tq*1.4,0,1)); c=c*(1-tq[...,None])+S*1.6*tq[...,None]
    rng=np.random.default_rng(12)                                   # des points de lumière, comme des étoiles
    for _ in range(330):
        y=rng.uniform(-.62,.62); x=rng.uniform(-.28,.42); r=.0035+.0075*rng.random()**3
        if m[min(H-1,int((y/.7+1)/2*H)),min(W-1,int((x+1)/2*W))]<.9: continue
        g=np.exp(-((X-x)**2+(Y-y)**2)/r**2); c+=(T*.55+B*.45)*(g*(.35+.65*rng.random()))[...,None]
    bo=np.clip(m-cv2.erode(m,np.ones((13,13))),0,1); bo=cv2.GaussianBlur(bo,(0,0),3); c+=T*bo[...,None]*.42+T*.10*(np.exp(-(Y/.035)**2)*ss(-.3,.1,X)*ss(.46,.30,X))[...,None]
    for i in range(1,7):                                            # les nervures des ailes
        c+=T*.045*(np.exp(-(((X-.02)*np.sin(i*.42)-(np.abs(Y)-.10)*np.cos(i*.42)*.9)/.006)**2)*ss(.12,.3,np.abs(Y))*m)[...,None]
    c*=(.72+.42*vol)[...,None]; rang(np.clip(c,0,1),'raie.webp',(640,448),al); return c,al
if __name__=='__main__':
    lune(); a=tortue(); b=raie(); f=np.array([.02,.14,.17])
    v=[cv2.resize((c*A[...,None]+f*(1-A[...,None])).clip(0,1),(760,532),interpolation=cv2.INTER_AREA) for c,A in (a,b)]; l=np.asarray(Image.open(O+'lune.webp').convert('RGB').resize((532,532)))/255.
    Image.fromarray((np.hstack(v+[l])*255).astype('uint8')).save('v.jpg',quality=92)
