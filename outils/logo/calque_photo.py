from PIL import Image, ImageFilter, ImageChops
import numpy as np
L='/home/user/assistant-maman/app/src/essai/assets/logo/'
A=np.asarray(Image.open(L+'centre.jpg').convert('RGB')).astype(float)
R=np.asarray(Image.open(L+'relief.png').convert('RGB')).astype(float)
Z=np.asarray(Image.open(L+'zones.png').convert('RGB').resize((1024,1024),Image.BICUBIC)).astype(float)
lettres=R[...,2].copy(); lettres[:368]=0; lettres[368:440,:470]=0          # sans le croissant
def flou(a,r): return np.asarray(Image.fromarray(np.clip(a,0,255).astype('uint8')).filter(ImageFilter.GaussianBlur(r))).astype(float)
def dil(a,n): return np.asarray(Image.fromarray(np.clip(a,0,255).astype('uint8')).filter(ImageFilter.MaxFilter(n))).astype(float)
large=dil((lettres>20)*255.,21); pres=flou(dil((lettres>20)*255.,9),2)/255
art=np.zeros((1024,1024,3)); al=np.zeros((1024,1024)); rel=np.zeros((1024,1024,3)); zon=np.zeros((1024,1024,3))
def pose(boite,k,cx,y,masque,z):
    x0,y0,x1,y1=boite; w,h=round((x1-x0)*k),round((y1-y0)*k); X=round(cx-w/2); Y=y
    def r(a): 
        a=a[y0:y1,x0:x1]
        if a.ndim==2: return np.asarray(Image.fromarray(a.astype('float32')).resize((w,h),Image.LANCZOS)).astype(float)
        return np.stack([r0(a[...,i],w,h) for i in range(a.shape[2])],-1)
    c=np.clip(r(A*masque[...,None]),0,255); m=np.clip(r(masque),0,1)
    lum=c.max(-1)/255; a=np.clip(lum*1.25,0,1)
    s=(slice(Y,Y+h),slice(X,X+w))
    art[s]=np.maximum(art[s],c); al[s]=np.maximum(al[s],a)
    g=(r(R[...,2]*(masque>.5)))[...,None]
    rel[s]=np.where(g>3,np.stack([r(R[...,0]),r(R[...,1]),g[...,0]],-1),rel[s]) if z!='x' else rel[s]
    if z=='e': zon[s]=np.stack([r(Z[...,0])*np.clip(lum*3,0,1),0*lum,r(Z[...,2])*np.clip(lum*3,0,1)],-1)
    return X,Y
def r0(a,w,h): return np.asarray(Image.fromarray(a.astype('float32')).resize((w,h),Image.LANCZOS)).astype(float)
rel[...,0]=rel[...,1]=128
sans=1-np.clip(flou(large,2)/255,0,1)
yy,xx=np.mgrid[0:1024,0:1024]
bord=np.clip(np.minimum.reduce([xx-165,820-xx,yy-20,500-yy])/25.,0,1)
E=.40
print('emblème',pose((165,20,820,500),E,512+(512-507)*E-7,36,sans*bord,'e'))
print('arabe',pose((355,360,700,560),.56,512,648,pres*((yy>360)&(yy<552)),'l'))
print('nour',pose((95,548,885,785),.56,512,748,pres*(yy>549),'l'))
# une ombre douce derrière les lettres
o=flou(dil(al*255*(yy>600),9),12)/255*.75; o2=flou(dil(al*255*(yy<300),5),8)/255*.35
al2=np.maximum(al,np.maximum(o,o2))
rgb=np.clip(art/np.maximum(al2,1e-3)[...,None],0,255); rgb[al2<.004]=0
Image.fromarray(np.dstack([rgb,al2*255]).astype('uint8'),'RGBA').save(L+'cercle.webp',quality=92,alpha_quality=95,method=6)
Image.fromarray(np.clip(rel,0,255).astype('uint8')).save(L+'relief_photo.png',optimize=True)
Image.fromarray(np.clip(zon,0,255).astype('uint8')).resize((512,512),Image.BICUBIC).save(L+'zones_photo.png',optimize=True)
