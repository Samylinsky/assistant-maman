"""« Maman je t'aime » : la place de chaque étoile (points au hasard, bien répartis dans l'encre) et la lueur douce des lettres."""
from PIL import Image, ImageDraw, ImageFont
import numpy as np, cv2, sys
def encre(police,txt,taille=520):
    f=ImageFont.truetype(police,taille); b=f.getbbox(txt); w,h=b[2]-b[0]+80,b[3]-b[1]+80; i=Image.new('L',(w,h)); ImageDraw.Draw(i).text((40-b[0],40-b[1]),txt,font=f,fill=255); return np.array(i)
def coeur(h):
    y,x=np.mgrid[0:h,0:h].astype(float); u=(x-h/2)/(h*.36); v=-(y-h*.50)/(h*.36); return (((u*u+v*v-1)**3-u*u*v**3)<0).astype(np.uint8)*255
def tout(police):
    a=encre(police,"Maman je t'aime"); H=a.shape[0]; c=coeur(int(H*.52)); W=a.shape[1]+c.shape[1]+10; m=np.zeros((H,W),np.uint8); k=np.zeros((H,W),np.uint8)
    m[:,:a.shape[1]]=a; y=int(H*.22); k[y:y+c.shape[0],a.shape[1]+10:]=c; return m,k
if __name__=='__main__':
    m,k=tout('/home/claude/apercu/GreatVibes-Regular.ttf'); H,W=m.shape; r=np.random.default_rng(11); S=W/1000.; P=[]
    def semer(enc,pas,genre,poids):
        """Des points au hasard dans l'encre, jamais trop près l'un de l'autre."""
        ys,xs=np.nonzero(enc); o=r.permutation(len(xs)); g={}; c=pas*S; n=0
        for i in o:
            x,y=xs[i],ys[i]; a,b=int(x/c),int(y/c)
            if any((x-u)**2+(y-v)**2<c*c for da in(-1,0,1) for db in(-1,0,1) for u,v in g.get((a+da,b+db),())): continue
            g.setdefault((a,b),[]).append((x,y)); P.append((x/W,y/W,poids*(.6+.4*r.random()),genre)); n+=1
        return n
    e=cv2.erode(m,np.ones((3,3),np.uint8)); print('lettres',semer(e,3.1,0,1.),'coeur bord',semer(cv2.morphologyEx(k,cv2.MORPH_GRADIENT,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(int(5*S),int(5*S)))),3.4,1,1.),'coeur dedans',semer(cv2.erode(k,np.ones((int(9*S),)*2,np.uint8)),6.2,1,.55))
    P=np.array(P,'f4'); P=P[np.argsort(P[:,0])]; q=np.clip(P/np.array([1,.25,1,1])*65535,0,65535).astype('>u2'); open('message.bin','wb').write(q.tobytes()); print(len(P),'etoiles, boite 1 x',H/W)
    i=np.maximum(m,(k*.8).astype(np.uint8)); T=(1024,256); b=np.zeros((round(W/4),W),np.uint8); b[:H]=i; f=cv2.resize(b,T,interpolation=cv2.INTER_AREA)
    l1=cv2.GaussianBlur(f.astype('f4'),(0,0),7); l1=l1/l1.max()*255; ko=np.zeros((round(W/4),W),np.uint8); ko[:H]=k
    cv2.imwrite('mots.png',cv2.merge([cv2.resize(ko,T,interpolation=cv2.INTER_AREA),np.clip(l1,0,255).astype(np.uint8),f]))      # R encre, V lueur, B coeur
