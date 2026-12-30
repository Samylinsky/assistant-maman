import sys; sys.path.insert(0,'/home/claude/ap/b')
import numpy as np, cv2, os
from PIL import Image
from exr import lire; from ton import ton
O='/home/claude/ap/page/out/'; B='/home/claude/ap/b/'
L='/home/claude/samylinsky/assistant-maman/app/src/essai/assets/logo/'
def u8(x): return (np.clip(x,0,1)*255+.5).astype('uint8')
def ss(a,b,x): k=np.clip((x-a)/(b-a),0,1); return k*k*(3-2*k)
def saigne(rgb,al,n=6):
    """Les couleurs débordent un peu sous le bord transparent : pas de liseré."""
    rgb=rgb.copy(); m=al>.02
    for _ in range(n):
        k=np.ones((3,3)); w=cv2.filter2D(m.astype(np.float64),-1,k); s=np.dstack([cv2.filter2D(np.where(m,rgb[...,i],0).astype(np.float64),-1,k) for i in range(3)])
        neuf=(~m)&(w>0); rgb[neuf]=(s/np.maximum(w,1e-6)[...,None])[neuf]; m=m|neuf
    return rgb
quoi=sys.argv[1:] or ['mecque','fond','kiosque','foule','baleine','reste']

if 'mecque' in quoi:
    a=lire(B+'m_beau.exr'); d=lire(B+'m_distance.exr'); k=lire(B+'m_masque.exr'); al=np.clip(a[...,3],0,1); H,W=al.shape
    x=(np.arange(W)+.5)/W*1.3-.65; X=np.repeat(x[None],H,0)
    dist=np.where(d[...,3]>.01,d[...,0]/np.maximum(d[...,3],.01),400)
    dist=cv2.GaussianBlur(dist.astype(np.float32),(0,0),.7)
    rgb=a[...,:3]/np.maximum(al,1e-3)[...,None]
    c=ton(rgb,.92,1.10)
    ce=np.exp(-(X*2.4)**2)[...,None]
    br=ce*np.array([.96,.66,.36])+(1-ce)*np.array([.30,.42,.40])                 # l'air doré au centre, turquoise sur les côtés
    f=(1-np.exp(-np.maximum(dist-150,0)/95.))*.80
    c=c*(1-f[...,None])+br*f[...,None]*.80
    # un léger éclat autour des lumières
    li=np.clip(c-.72,0,1)*al[...,None]; ec=sum(cv2.GaussianBlur(li.astype(np.float32),(0,0),s)*g for s,g in ((3,.55),(9,.5),(24,.35)))
    c=1-(1-np.clip(c,0,1))*(1-np.clip(ec*np.array([1.,.80,.52]),0,1))
    g=(c*[.3,.59,.11]).sum(-1,keepdims=True); c=np.clip(g+(c-g)*1.06,0,1)
    c=np.clip(c,0,1)**1.06
    # les côtés plongent dans le soir
    c*= (1-.42*ss(.26,.60,np.abs(X)))[...,None]*(1-ss(.26,.60,np.abs(X))[...,None]*np.array([.16,.02,0]))
    c=saigne(c,al)
    Image.fromarray(np.dstack([u8(c),u8(al)])).save(O+'mecque.webp',quality=90,method=6,exact=True); Image.fromarray(np.dstack([u8(c),u8(al)])).save(B+'mecque.png')
    ka=np.clip(k[...,3],0,1); R=np.clip(k[...,0]+(1-ka),0,1)
    R=np.where(ka>.5,R,1.)
    Image.fromarray(np.dstack([u8(R),u8(k[...,1]),u8(k[...,2])])).save(O+'lampes.png',optimize=True)
if 'fond' in quoi:
    im=np.asarray(Image.open(L+'fond.jpg').convert('RGB')).astype(np.float32); H,W=im.shape[:2]
    y0,y1=int(H*.655),int(H*.7188)
    m=np.zeros((H,W),np.uint8); m[y0:y1+6,360:720]=255
    # le ciel derrière la mosquée : on prolonge la lueur des côtés, en courbe douce
    b=im.copy(); hor=y1-2
    for y in range(int(H*.60),y1+2):
        g_=b[y,250:352].mean(0); d_=b[y,728:830].mean(0)
        x=np.linspace(0,1,W)[:,None]
        lis=g_*(1-ss(.33,.67,x))+d_*ss(.33,.67,x)
        l=np.exp(-((x-.5)/.16)**2)*np.array([255,176,84])*.80*ss(H*.60,H*.700,y)
        neuf=np.clip(lis*(1-np.exp(-((x-.5)/.2)**2)*.35)+l,0,250)
        w=ss(.315,.36,x)*ss(.685,.64,x)*ss(H*.602,H*.655,y)
        b[y]=b[y]*(1-w)+neuf*w
    z=b[int(H*.6):y1+4]; bl=cv2.GaussianBlur(z,(0,0),7); w=(ss(.31,.37,np.linspace(0,1,W))*ss(.69,.63,np.linspace(0,1,W)))[None,:,None]*ss(0,40,np.arange(len(z)))[:,None,None]; b[int(H*.6):y1+4]=z*(1-w)+bl*w
    Image.fromarray(b.clip(0,255).astype('uint8')).save(O+'fond.jpg',quality=92,subsampling=0)
if 'kiosque' in quoi:
    t=[]
    for i in (0,1):
        a=lire(B+'kiosque%d.exr'%i); al=np.clip(a[...,3],0,1); c=ton(a[...,:3]/np.maximum(al,1e-3)[...,None],.80,1.10)
        if i: c=np.where(np.abs(c-t[0][...,:3]/255.).max(-1,keepdims=True)<.012,t[0][...,:3]/255.,c)
        t.append(np.dstack([u8(saigne(c,al)),u8(al)]))
    print('kiosque',t[0].shape); Image.fromarray(np.hstack(t)).save(O+'kiosque.webp',quality=92,method=6,exact=True)
if 'foule' in quoi:
    a=lire(B+'foule.exr'); al=np.clip(a[...,3:],0,1); c=ton(a[...,:3]/np.maximum(al,1e-3),1.10)*al
    z=np.dstack([c,al]); n=z.shape[0]//768; z=z.reshape(768,n,768,n,4).mean((1,3)); al=z[...,3]
    rgb=saigne(np.where(al[...,None]>.02,z[...,:3]/np.maximum(al,.02)[...,None],0),al,3)
    Image.fromarray(np.dstack([u8(rgb),u8(al)])).save(O+'foule.webp',quality=92,method=6,exact=True)
if 'baleine' in quoi:
    c=lire(B+'bal_couleur.exr'); n=lire(B+'bal_relief.exr'); a=lire(B+'bal_creux.exr'); al=np.clip(c[...,3],0,1); d=np.maximum(al,1e-3)[...,None]
    N=n[...,:3]/d*2-1; N/=np.maximum(np.linalg.norm(N,axis=-1,keepdims=True),1e-3)
    A=np.clip(a[...,0]/d[...,0],0,1)
    co=np.clip(c[...,:3]/d,0,1)*(.35+.65*A[...,None]); co=saigne(np.sqrt(co),al); N=saigne(N,al)
    print('baleine',al.shape)
    Image.fromarray(np.dstack([u8(co),u8(al)])).save(O+'baleine.webp',quality=93,method=6,exact=True)
    Image.fromarray(np.dstack([u8(N[...,0]*.5+.5),u8(N[...,2]*.5+.5),u8(A)])).save(O+'relief_baleine.webp',quality=95,method=6)
if 'reste' in quoi:
    import shutil
    for f in ('anneau.jpg','centre.jpg','onde.jpg','relief.png','zones.png','nom.png','details.png','vagues.png','mots.png','fixe.jpg'): shutil.copy(L+f,O+f)
    # la voie lactée seulement : on efface la mosquée des détails
    de=np.asarray(Image.open(L+'details.png').convert('RGB')).copy(); H=de.shape[0]; de[int(H*.655):int(H*.725),330:750]=0; Image.fromarray(de).save(O+'details.png',optimize=True)
