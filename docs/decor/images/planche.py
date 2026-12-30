import sys; sys.path.insert(0,'/home/claude/ap/b')
from exr import lire; from ton import ton; import numpy as np; from PIL import Image
a=lire('/home/claude/ap/b/foule.exr'); al=np.clip(a[...,3:],0,1); c=ton(a[...,:3]/np.maximum(al,1e-3),1.15)*al
z=np.dstack([c,al]); n=z.shape[0]//768; z=z.reshape(768,n,768,n,4).mean((1,3))
al=z[...,3:]; rgb=np.where(al>.004,z[...,:3]/np.maximum(al,.004),0)
Image.fromarray((np.clip(np.dstack([rgb,al]),0,1)*255+.5).astype('uint8')).save('/home/claude/ap/b/foule.png')
im=z[...,:3]+(1-al)*np.array([.50,.50,.45]); im=(np.clip(im,0,1)*255).astype('uint8')
Image.fromarray(im[384:,:]).resize((1536,768),Image.LANCZOS).save('/home/claude/ap/b/v.jpg',quality=93)
