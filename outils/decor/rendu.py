"""Dessine le vrai décor de l'appli (mêmes fichiers) sans téléphone."""
import moderngl, numpy as np, cv2, sys, time
A='/home/claude/assistant-maman/app/src/essai/assets/logo/'; D='/home/claude/decor/'
def src(f): 
    import re; s=open(f).read(); s=re.sub(r'//[^\n]*','',s); return '#version 100\n'+s.encode('ascii','ignore').decode()
class R:
    def __init__(s,W,H,k=1.0):
        s.W,s.H=W,H; s.c=moderngl.create_standalone_context(backend='egl',require=310); print(s.c.info['GL_RENDERER'],s.c.info['GL_VERSION'])
        s.fw,s.fh=round(W*k),round(H*k)
        s.tri=s.c.buffer(np.array([-1,-1,3,-1,-1,3],'f4').tobytes())
        s.vs="#version 100\nattribute vec2 p; void main(){gl_Position=vec4(p,0.0,1.0);}"
        s.dec=s.c.program(vertex_shader=s.vs,fragment_shader=src(D+'decor.frag')); s.vd=s.c.vertex_array(s.dec,[(s.tri,'2f','p')])
        s.t={}
        for i,(n,f,rep) in enumerate((('fond',D+'fond.png',0),('details',D+'details.png',0),('vagues',D+'vagues.png',1))):
            im=cv2.imread(f)[:,:,::-1]; x=s.c.texture((im.shape[1],im.shape[0]),3,im.tobytes(),alignment=1); x.filter=(moderngl.LINEAR,moderngl.LINEAR); x.repeat_x=x.repeat_y=bool(rep)
            if rep: x.build_mipmaps(); x.filter=(moderngl.LINEAR_MIPMAP_LINEAR,moderngl.LINEAR)
            s.t[n]=x
        s.f1=s.c.texture((s.fw,s.fh),4); s.f1.filter=(moderngl.LINEAR,moderngl.LINEAR); s.b1=s.c.framebuffer([s.f1]); s.out=s.c.simple_framebuffer((W,H),4)
    def u(s,pr,**k):
        for n,v in k.items():
            if n in pr: pr[n].value=v
    def decor(s,**k):
        s.b1.use(); s.c.disable(moderngl.BLEND)
        for i,n in enumerate(('fond','details','vagues')): s.t[n].use(i); s.u(s.dec,**{n:i})
        e=dict(r=(s.fw,s.fh),t=0.,a=0.,l=0.,p=0.,m=0.,ond=(9.,)*4,incl=(0.,0.),c1=(0.,)*4,c2=(0.,)*4,aube=1.,jour=1.,or_=0.,mot=0.); e.update(k); s.u(s.dec,**e); s.vd.render()
        return np.frombuffer(s.b1.read(components=3,alignment=1),np.uint8).reshape(s.fh,s.fw,3)[::-1,:,::-1]
if __name__=='__main__':
    q=R(720,1560); t=time.time(); I=[q.decor(t=x,m=y,p=float(y>0),a=y,ond=(.3,.7,9.,9.) if y else (9.,)*4,c1=(.3,.1,1.,0.)) for x,y in ((3.,0.),(5.5,.5))]; print(time.time()-t); I.append(q.decor(t=5.,aube=.45)); cv2.imwrite('v.jpg',np.hstack(I))
