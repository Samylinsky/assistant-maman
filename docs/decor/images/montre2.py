import sys; sys.path.insert(0,'/home/claude/ap/b')
from exr import lire; from ton import ton; import numpy as np; from PIL import Image
# montre2.py entrée sortie largeur expo r g b
a=lire(sys.argv[1]); al=np.clip(a[...,3:],0,1); f=np.array([float(x) for x in sys.argv[5:8]]) if len(sys.argv)>7 else np.array([.55,.42,.27])
im=ton(a[...,:3]/np.maximum(al,1e-3), float(sys.argv[4]) if len(sys.argv)>4 else 1.)*al+(1-al)*f; l=int(sys.argv[3])
Image.fromarray((np.clip(im,0,1)*255).astype('uint8')).resize((l,int(l*a.shape[0]/a.shape[1])),Image.LANCZOS).save(sys.argv[2],quality=92)
