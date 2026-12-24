"""Prépare les images du décor : le fond (sans comètes, sans grande étoile, sans les motifs) et les détails qui vivent à part."""
import cv2, numpy as np
g=cv2.imread('/home/claude/apercu/grand.png'); H,W=g.shape[:2]; k=W/709; F=np.float32
m=np.zeros((H,W),np.uint8)
def arc(p,w): cv2.polylines(m,[(np.array(p,F)*k).astype(np.int32)],False,255,int(w*k),cv2.LINE_AA)
arc([(5,303),(20,295),(60,262),(110,235),(165,210),(230,188),(300,168),(360,156),(425,150)],30); cv2.circle(m,(int(163*k),int(211*k)),int(17*k),255,-1)
arc([(425,299),(455,280),(490,262),(540,240),(600,219),(690,200)],30); cv2.circle(m,(int(488*k),int(262*k)),int(17*k),255,-1)
arc([(357,34),(357,130)],10); arc([(308,83),(406,83)],10); cv2.circle(m,(int(357*k),int(83*k)),int(30*k),255,-1)
yy,xx=np.mgrid[:H,:W].astype(F); X,Y=xx/k,yy/k
# les motifs des coins : le ciel seul (les plaques dorées seront vivantes)
hsv=cv2.cvtColor(cv2.GaussianBlur(g,(0,0),1.2),cv2.COLOR_BGR2HSV)
coin=((X<100)&(Y<235))|((X<215)&(Y<80))|((X>560)&(Y<110))|((X>640)&(Y<240))|((X>500)&(Y<28))
gold=((hsv[...,0]>7)&(hsv[...,0]<36)&(hsv[...,1]>35)&(hsv[...,2]>36)&coin).astype(np.uint8)*255; gold=cv2.dilate(gold,np.ones((9,9),np.uint8))
M=((m>60)|(gold>0)|coin).astype(np.uint8)*255
o=cv2.morphologyEx(g,cv2.MORPH_OPEN,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(15,15)))
p=cv2.resize(cv2.inpaint(cv2.resize(o,(W//2,H//2),interpolation=cv2.INTER_AREA),cv2.resize(M,(W//2,H//2),interpolation=cv2.INTER_NEAREST),7,cv2.INPAINT_TELEA),(W,H),interpolation=cv2.INTER_CUBIC)
p=cv2.GaussianBlur(p,(0,0),5); a=cv2.GaussianBlur((M>0).astype(F),(0,0),3)[...,None]; a=np.clip(a*1.8,0,1)
f=g.astype(F)*(1-a)+p.astype(F)*a
ta=np.exp(-((X-583)/34)**2-((Y-72)/30)**2)[...,None]; f=f*(1-.72*np.clip(ta*1.3,0,1))+np.array([46,34,8],F)*.72*np.clip(ta*1.3,0,1)
# derrière le logo : ciel lisse, sans l'ancien cercle ni les étoiles en grille
doux=cv2.resize(cv2.GaussianBlur(cv2.resize(o,(W//8,H//8),interpolation=cv2.INTER_AREA),(0,0),20),(W,H),interpolation=cv2.INTER_CUBIC).astype(F)
b=np.clip((Y-(335-60*np.abs(X-354)/354))/90,0,1)*np.clip((985-Y)/110,0,1); b=(b*b*(3-2*b))[...,None]; f=f*(1-b)+doux*b
f=f+np.random.default_rng(1).normal(0,.8,f.shape)            # un grain très fin : pas de bandes dans les dégradés
# poussière d'étoiles de la Voie lactée : ce qui peut scintiller
det=(1-a[...,0])*np.clip(f.max(2)-cv2.morphologyEx(np.clip(f,0,255).astype(np.uint8),cv2.MORPH_OPEN,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(13,13))).max(2)-6,0,255)*np.clip((330-Y)/60,0,1)
nu=np.clip((Y-880)/50,0,1)*np.clip((1062-Y)/26,0,1)*np.clip((np.abs(X-354)-105)/70,0,1)
fen=np.zeros((H,W),F); cv2.circle(fen,(int(354*k),int(1060*k)),int(60*k),1,-1); fen=cv2.GaussianBlur(fen,(0,0),8)*np.clip((f[...,2]-f[...,0]-70)/90,0,1)*(np.abs(Y-1072)<20)*(np.abs(X-354)<34)
T=(1080,2340); cv2.imwrite('fond.png',cv2.resize(np.clip(f,0,255).astype(np.uint8),T,interpolation=cv2.INTER_AREA))
cv2.imwrite('details.png',cv2.resize(cv2.merge([(q).astype(F) for q in (nu*255,det,fen*255)]).astype(np.uint8),T,interpolation=cv2.INTER_AREA))
# une mer qui se répète sans bord : houle calculée (spectre du vent), pentes et hauteur
N=256; r=np.random.default_rng(5); kx=np.fft.fftfreq(N)*N; KX,KY=np.meshgrid(kx,kx); K=np.hypot(KX,KY); K[0,0]=1
w=np.array([.35,1.]); w/=np.hypot(*w); P=np.exp(-(3.2/K)**2)/K**3.4*(np.abs((KX*w[0]+KY*w[1])/K)**2.2+.06)*np.exp(-(K/70)**2); P[0,0]=0
h=np.fft.ifft2(np.sqrt(P)*(r.normal(size=(N,N))+1j*r.normal(size=(N,N)))); hh=h.real
def der(q): return np.fft.ifft2(np.fft.fft2(hh)*1j*q).real
n=lambda q:np.clip(.5+q/(q.std()*6.4),0,1); cv2.imwrite('vagues.png',(cv2.merge([n(hh).astype(F),n(der(KY)).astype(F),n(der(KX)).astype(F)])*255).astype(np.uint8))
cv2.imwrite('v.jpg',np.hstack([cv2.resize(x,(480,1040),interpolation=cv2.INTER_AREA) for x in (g,cv2.imread('fond.png'),np.clip(cv2.imread('details.png').astype(int)*3,0,255).astype(np.uint8))]))
