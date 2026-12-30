# Les images des cinq modèles, prêtes pour la page. usage : textures5.py modeles(ex 1,2) quoi(mecque,foule,grand,betes,objets)
import sys; sys.path.insert(0,'/home/claude/ap/b')
import numpy as np, cv2, os, json
from PIL import Image
from exr import lire; from ton import ton
O='/home/claude/ap/page/out/'; B='/home/claude/ap/b/'
def u8(x): return (np.clip(x,0,1)*255+.5).astype('uint8')
def ss(a,b,x): k=np.clip((x-a)/(b-a),0,1); return k*k*(3-2*k)
def saigne(rgb,al,n=6):
    rgb=rgb.copy(); m=al>.02
    for _ in range(n):
        k=np.ones((3,3)); w=cv2.filter2D(m.astype(np.float64),-1,k); s=np.dstack([cv2.filter2D(np.where(m,rgb[...,i],0).astype(np.float64),-1,k) for i in range(3)])
        neuf=(~m)&(w>0); rgb[neuf]=(s/np.maximum(w,1e-6)[...,None])[neuf]; m=m|neuf
    return rgb
def ecrire(c,al,nom,q=90): Image.fromarray(np.dstack([u8(c),u8(al)])).save(O+nom,quality=q,method=6,exact=True)
# exposition, saturation ; brume au centre, sur les côtés, force ; éclat des lumières ; côtés qui s'assombrissent ; exposition de la foule ; du balcon et de l'homme
G={1:dict(ex=.92,sa=1.10,ce=(.96,.66,.36),co=(.30,.42,.40),br=.80,ec=(1.,.80,.52),cote=.42,fo=1.10,ba=.92,ho=1.10),
   2:dict(ex=1.16,sa=1.10,ce=(.36,.47,.62),co=(.17,.27,.42),br=.72,ec=(1.,.84,.62),cote=.36,fo=1.25,ba=1.10,ho=1.30),
   3:dict(ex=.96,sa=1.06,ce=(1.,.72,.58),co=(.62,.46,.52),br=.86,ec=(1.,.78,.64),cote=.20,fo=1.08,ba=.95,ho=1.08),
   4:dict(ex=.98,sa=1.06,ce=(.90,.94,.76),co=(.36,.64,.60),br=.80,ec=(1.,.94,.70),cote=.18,fo=1.08,ba=.92,ho=1.02),
   5:dict(ex=1.06,sa=1.10,ce=(.30,.52,.38),co=(.09,.24,.19),br=.70,ec=(.92,1.,.72),cote=.36,fo=1.22,ba=1.08,ho=1.12)}
mods=[int(x) for x in sys.argv[1].split(',')] if len(sys.argv)>1 and sys.argv[1]!='-' else []
quoi=sys.argv[2].split(',') if len(sys.argv)>2 else ['mecque','foule','grand']
for m in mods:
    g=G[m]
    if 'mecque' in quoi:
        a=lire(B+'m%d_beau.exr'%m); H,W=a.shape[:2]; d=lire(B+'m%d_distance.exr'%m); k=lire(B+'m%d_masque.exr'%m)
        if W!=k.shape[1]: print('attention : aperçu petit',W); a=cv2.resize(a,(k.shape[1],k.shape[0]),interpolation=cv2.INTER_CUBIC); H,W=a.shape[:2]
        al=np.clip(a[...,3],0,1)
        x=(np.arange(W)+.5)/W*1.3-.65; X=np.repeat(x[None],H,0)
        dist=cv2.GaussianBlur(np.where(d[...,3]>.01,d[...,0]/np.maximum(d[...,3],.01),400).astype(np.float32),(0,0),.7)
        c=ton(a[...,:3]/np.maximum(al,1e-3)[...,None],g['ex'],g['sa']); ce=np.exp(-(X*2.4)**2)[...,None]; br=ce*np.array(g['ce'])+(1-ce)*np.array(g['co'])
        f=(1-np.exp(-np.maximum(dist-150,0)/95.))*.80; c=c*(1-f[...,None])+br*f[...,None]*g['br']
        li=np.clip(c-.72,0,1)*al[...,None]; ec=sum(cv2.GaussianBlur(li.astype(np.float32),(0,0),s)*q for s,q in ((3,.55),(9,.5),(24,.35)))
        c=1-(1-np.clip(c,0,1))*(1-np.clip(ec*np.array(g['ec']),0,1)); y=(c*[.3,.59,.11]).sum(-1,keepdims=True); c=np.clip(np.clip(y+(c-y)*1.06,0,1),0,1)**1.06
        c*=(1-g['cote']*ss(.26,.60,np.abs(X)))[...,None]*(1-ss(.26,.60,np.abs(X))[...,None]*np.array([.16,.02,0])*(g['cote']/.42)); c=saigne(c,al)
        ecrire(c,al,'mecque%d.webp'%m,90)
        ka=np.clip(k[...,3],0,1); R=np.where(ka>.5,np.clip(k[...,0]+(1-ka),0,1),1.); Image.fromarray(np.dstack([u8(R),u8(k[...,1]),u8(k[...,2])])).save(O+'lampes%d.png'%m,optimize=True)
    if 'foule' in quoi:
        for f,n in (('marche','foule'),('priere','priere')):
            p=B+'foule%d_%s.exr'%(m,f)
            if not os.path.exists(p): print('pas encore',p); continue
            a=lire(p); al=np.clip(a[...,3:],0,1); c=ton(a[...,:3]/np.maximum(al,1e-3),g['fo'])*al; z=np.dstack([c,al]); q=z.shape[0]//768; z=z.reshape(768,q,768,q,4).mean((1,3)); u=np.arange(768)%48+.5; bo=ss(0,11,np.minimum(u,48-u))[None]*ss(0,5,48-u)[:,None]; z=z*bo[...,None]; al=z[...,3]
            ecrire(saigne(np.where(al[...,None]>.02,z[...,:3]/np.maximum(al,.02)[...,None],0),al,3),al,'%s%d.webp'%(n,m),92)
    if 'grand' in quoi:
        a=lire(B+'g%d_balcon.exr'%m); al=np.clip(a[...,3],0,1); ecrire(saigne(ton(a[...,:3]/np.maximum(al,1e-3)[...,None],g['ba'],1.08),al),al,'balcon%d.webp'%m,92)
        t=[]
        for i in range(8):
            a=lire(B+'g%d_h%d.exr'%(m,i)); al=np.clip(a[...,3],0,1); t.append(np.dstack([saigne(ton(a[...,:3]/np.maximum(al,1e-3)[...,None],g['ho'],1.08),al),al]))
        z=np.hstack(t); ecrire(z[...,:3],z[...,3],'homme%d.webp'%m,93); print('homme',m,z.shape)
if 'betes' in quoi:
    c=lire(B+'dau_couleur.exr'); n=lire(B+'dau_relief.exr'); a=lire(B+'dau_creux.exr'); al=np.clip(c[...,3],0,1); d=np.maximum(al,1e-3)[...,None]
    N=n[...,:3]/d*2-1; N/=np.maximum(np.linalg.norm(N,axis=-1,keepdims=True),1e-3); A=np.clip(a[...,0]/d[...,0],0,1); co=np.clip(c[...,:3]/d,0,1)*(.35+.65*A[...,None]); co=co*np.clip(.50+1.1*co,0,1.25); co=saigne(np.sqrt(np.clip(co,0,1)),al); N=saigne(N,al)
    z=np.dstack([co,al]); z=cv2.resize(z,(768,int(round(768*al.shape[0]/al.shape[1]))),interpolation=cv2.INTER_AREA); ecrire(z[...,:3],z[...,3],'dauphin.webp',93)
    r=np.dstack([N[...,0]*.5+.5,N[...,2]*.5+.5,A]); r=cv2.resize(r,(768,z.shape[0]),interpolation=cv2.INTER_AREA); Image.fromarray(u8(r)).save(O+'relief_dauphin.webp',quality=95,method=6)
if 'objets' in quoi:
    for n,(ex,l) in dict(lanterne=(.80,None),voilier=(1.05,None),palmier=(1.0,None)).items():
        p=B+'o_%s.exr'%n
        if not os.path.exists(p): print('pas encore',p); continue
        a=lire(p); al=np.clip(a[...,3],0,1); c=saigne(ton(a[...,:3]/np.maximum(al,1e-3)[...,None],ex,1.08),al); print(n,al.shape,'dedans : x',[round(v/al.shape[1],3) for v in np.where(al.max(0)>.05)[0][[0,-1]]],'y',[round(v/al.shape[0],3) for v in np.where(al.max(1)>.05)[0][[0,-1]]]); ecrire(c,al,n+'.webp',92)
