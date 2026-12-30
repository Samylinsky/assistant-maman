import sys; sys.path.insert(0,'/home/claude/ap/b')
from exr import lire; from ton import ton; import numpy as np; from PIL import Image
a=lire(sys.argv[1]); al=a[...,3:]
im=ton(a[...,:3], float(sys.argv[3]) if len(sys.argv)>3 else 1.)*al+(1-al)*np.array([.12,.25,.27])
Image.fromarray((np.clip(im,0,1)*255).astype('uint8')).resize((1400,int(1400*a.shape[0]/a.shape[1])),Image.LANCZOS).save(sys.argv[2],quality=92)
