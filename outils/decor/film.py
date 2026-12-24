import numpy as np, cv2, moderngl, math, sys, struct, subprocess, time, random
from rendu import *; from scene import *
def lire(f): return src(D+f)
class F(R):
    def __init__(s,W,H,k=1.):
        super().__init__(W,H,k); c=s.c; c.enable(moderngl.PROGRAM_POINT_SIZE); r=np.random.default_rng(7); s.e=H/W
        P=lambda v,f:c.program(vertex_shader=lire(v),fragment_shader=lire(f)); tri=s.vs
        s.pose=c.program(vertex_shader=tri,fragment_shader=lire('pose.frag')); s.vpose=c.vertex_array(s.pose,[(s.tri,'2f','p')])
        s.ciel=P('ciel.vert','ciel.frag'); e=r.random((1100,4),'f4'); e[0]=(-1,0,0,0); s.vciel=c.vertex_array(s.ciel,[(c.buffer(e.tobytes()),'4f','s')])
        s.mes=P('message.vert','ciel.frag'); m=np.frombuffer(open(D+'message.bin','rb').read(),'>u2').reshape(-1,4).astype('f4')/65535; m[:,1]*=.25; s.vmes=c.vertex_array(s.mes,[(c.buffer(m.tobytes()),'4f','c'),(c.buffer(r.random((len(m),4),'f4').tobytes()),'4f','s')])
        s.lu=P('lueur.vert','lueur.frag'); s.vlu=c.vertex_array(s.lu,[(c.buffer(np.array([0,0,1,0,0,1,1,1],'f4').tobytes()),'2f','p')]); s.tex('mots',D+'mots.png')
        s.ru=P('ruban.vert','ruban.frag'); s.bru=c.buffer(reserve=4*5*400,dynamic=True); s.vru=c.vertex_array(s.ru,[(s.bru,'4f 1f','q','g')])
        s.po=P('poudre.vert','poudre.frag'); s.bpo=c.buffer(reserve=4*5*2000,dynamic=True); s.vpo=c.vertex_array(s.po,[(s.bpo,'4f 1f','q','g')])
        s.logo=c.program(vertex_shader=tri,fragment_shader=lire('logo.frag')); s.vlogo=c.vertex_array(s.logo,[(s.tri,'2f','p')])
        for n,f in (('anneau','anneau.jpg'),('centre','centre.jpg'),('relief','relief.png'),('zones','zones.png'),('nom','nom.png'),('onde','onde.jpg')): s.tex(n,A+f)
        s.t['hist']=c.texture((64,1),1,bytes(64),alignment=1); s.t['hist'].filter=(moderngl.LINEAR,moderngl.LINEAR); s.t['hist'].repeat_x=False
        s.gr=c.program(vertex_shader=lire('points.vert'),fragment_shader=src(A+'points.frag')); s.vgr=c.vertex_array(s.gr,[(c.buffer(r.random((650,4),'f4').tobytes()),'4f','s')])
        s.al=r.random((90,4)); s.E=dict(t=0.,angle=0.,phase=0.,courant=0.,voix=0.,moyenne=0.,ecoute=0.,parole=0.,fusion=0.,ond=[9.]*4,hist=[0.]*64,dv=9.,reste=0.)
    def tex(s,n,f):
        im=cv2.imread(f)[:,:,::-1]; x=s.c.texture((im.shape[1],im.shape[0]),3,im.tobytes(),alignment=1); x.filter=(moderngl.LINEAR,moderngl.LINEAR); x.repeat_x=x.repeat_y=False; s.t[n]=x
    def pas(s,dt,niv,att):
        E=s.E; n=max(1,math.ceil(dt/.034)); d=dt/n; part=lambda x:1-(1-x)**(d*60); vers=lambda x,h,a,b:min(1,x+a) if h else max(0,x-b)
        for _ in range(n):
            E['dv']=0 if niv>.12 else min(9,E['dv']+d); pa=E['dv']<2; E['t']+=d; E['voix']+=(niv-E['voix'])*part(.42 if niv>E['voix'] else .16); E['moyenne']+=(niv-E['moyenne'])*part(.045); E['ond']=[min(9,x+d) for x in E['ond']]
            if niv>E['moyenne']*1.3+.1 and E['ond'][0]>.13: E['ond']=[0.]+E['ond'][:3]
            E['ecoute']+=((1. if att and not pa else 0.)-E['ecoute'])*part(.07); E['parole']=vers(E['parole'],pa,d/.55,d/1.1); E['fusion']=vers(E['fusion'],pa,d/.9,d/1.2)
            E['angle']+=d*(.1+.08*E['ecoute']+.22*E['parole']+.35*E['voix']); E['phase']+=d*(1.1+1.2*E['ecoute']+3*E['voix']); E['courant']+=d*(.05+.08*E['ecoute']+.22*E['parole']+.4*E['voix']); E['reste']+=d
            while E['reste']>.02: E['reste']-=.02; E['hist']=[E['voix']]+E['hist'][:63]
    def lie(s,pr,noms):
        for i,n in enumerate(noms): s.t[n].use(i); s.u(pr,**{n:i})
    def image(s,tm=-1.,cometes=(),T=0.,aube=1.,jour=1.,incl=(0.,0.),logo=True):
        E=s.E; c=s.c; r=(s.W,s.H); t=E['t']; vue=min(1,max(0,(aube-.35)/.5))*jour; mot=0. if tm<0 else min(1,max(0,(tm-1.5)/2.5))*(1-min(1,max(0,(tm-11.5)/2.2)))
        orp=0. if tm<0 else max(0,min(1,(tm-12.6)/.9))*(1-max(0,min(1,(tm-14.2)/2.6)))
        ru=[[],[]]; po=[[],[]]; cc=[]
        for k in cometes:
            u=(T-k.depart)/k.duree
            if u<0: continue
            L=k.longueur(s.e); q=(.46 if k.genre else .52)*k.taille/L
            if u>1+q: continue
            f=min(1,u*6); N=44; d=1 if k.devant else 0; pts=[k.place(max(-.2,u-q*i/N),s.e) for i in range(N+1)]; lar=.0105*k.taille; bande=[]
            for i in range(N+1):
                a=pts[max(0,i-1)]; b=pts[min(N,i+1)]; tx,ty=a[0]-b[0],a[1]-b[1]; l=math.hypot(tx,ty) or 1; nx,ny=-ty/l,tx/l; w=lar*(1-i/N)**.8*(.35+.65*min(1,i/2.)); fo=(1-i/N)**1.15*f
                for z in (-1,1): bande.append((pts[i][0]+nx*w*z,(pts[i][1]+ny*w*z)/s.e,z,fo,k.teinte))
            if ru[d]: ru[d]+=[ru[d][-1],bande[0]]
            ru[d]+=bande
            for x in s.al:
                la=x[0]**1.4*1.5; v=u-q*la
                if v<-.1: continue
                p=k.place(v,s.e); ec=.05*la*k.taille; po[d].append((p[0]+(x[1]-.5)*ec,(p[1]+(x[2]-.5)*ec+.014*la*la)/s.e,3+4*x[3],max(0,1-la/1.5)*(.35+.65*abs(math.sin(T*9+x[3]*40)))*f*.8,k.teinte))
            p=pts[0]; po[d].append((p[0],p[1]/s.e,150*k.taille,.9*f if u<=1 else 0.,2+k.teinte*.999)); cc.append((k.taille*f*max(0,min(1,(1.1-u)*5)),p[0],p[1]/s.e,k.teinte))
        cc=sorted(cc,reverse=True)[:2]+[(0,0,0,0)]*2; c1,c2=[(x[1],x[2],x[0],x[3]) for x in cc[:2]]
        s.b1.use(); c.disable(moderngl.BLEND); s.lie(s.dec,('fond','details','vagues')); s.u(s.dec,r=(s.fw,s.fh),t=t,a=E['voix'],l=E['ecoute'],p=E['parole'],m=E['moyenne'],ond=tuple(E['ond']),incl=incl,c1=c1,c2=c2,aube=aube,jour=jour,or_=orp,mot=mot); s.vd.render()
        s.out.use(); s.f1.use(0); s.u(s.pose,decor=0,r=r); s.vpose.render(); c.enable(moderngl.BLEND); c.blend_func=(moderngl.ONE,moderngl.ONE)
        s.u(s.ciel,r=r,incl=incl,t=t,m=E['moyenne'],vue=vue,mot=mot); s.vciel.render(moderngl.POINTS); s.u(s.mes,r=r,incl=incl,t=t,tm=tm if tm>=0 else -9.,vue=vue)
        def com(d):
            if ru[d]: s.bru.write(np.array(ru[d],'f4').tobytes()); s.vru.render(moderngl.TRIANGLE_STRIP,vertices=len(ru[d]))
            if po[d]: s.bpo.write(np.array(po[d],'f4').tobytes()); s.u(s.po,r=r); s.vpo.render(moderngl.POINTS,vertices=len(po[d]))
        if tm>=0: s.lie(s.lu,('mots',)); s.u(s.lu,r=r,incl=incl,tm=tm,vue=vue); s.vlu.render(moderngl.TRIANGLE_STRIP)
        com(0)
        if logo:
            c.blend_func=(moderngl.ONE,moderngl.ONE_MINUS_SRC_ALPHA); s.t['hist'].write(bytes(round(x*255) for x in E['hist'])); s.lie(s.logo,('anneau','centre','relief','zones','nom','onde','hist'))
            s.u(s.logo,r=r,t=t,rot=E['angle'],hp=E['phase'],a=E['voix'],l=E['ecoute'],p=E['parole'],f=E['fusion'],m=E['moyenne'],ond=tuple(E['ond'])); s.vlogo.render(); c.blend_func=(moderngl.ONE,moderngl.ONE)
            s.u(s.gr,r=r,t=t,fl=E['courant'],a=E['voix'],l=E['ecoute'],p=E['parole']); s.vgr.render(moderngl.POINTS)
        s.vmes.render(moderngl.POINTS); com(1)
        return np.frombuffer(s.out.read(components=3,alignment=1),np.uint8).reshape(s.H,s.W,3)[::-1,:,::-1]
if __name__=='__main__':
    W,H=int(sys.argv[1]),int(sys.argv[2]); f=F(W,H); I=[]; t0=time.time()
    C=[traverse(0.,2.6,(-.1,.20),(.45,.05),(1.15,.10),0.,1.),traverse(0.3,2.4,(1.1,.08),(.75,.13),(.35,.24),1.,.8),orbite(-1.2,-1,1.)]
    for x in sys.argv[3:]:
        f.E['t']=20+float(x); I.append(f.image(tm=float(x),cometes=C if x=='1.2' else (),T=1.2))
    print((time.time()-t0)/len(I),'s par image'); cv2.imwrite('v.jpg',np.hstack(I))
