import sys; sys.path.insert(0,'/home/claude/ap/b')
import numpy as np; from PIL import Image; from ton import ton; from textures5 import saigne,u8
Z=np.load('/home/claude/ap/b/colombe.npy'); al=np.clip(Z[...,3],0,1); c=saigne(ton(Z[...,:3]/np.maximum(al,1e-3)[...,None],.95),al,3)
Image.fromarray(np.dstack([u8(c),u8(al)])).save('/home/claude/ap/page/out/colombe.webp',quality=90,method=6,exact=True)
f=np.array([.35,.30,.42]); im=c*al[...,None]+f*(1-al[...,None]); Image.fromarray(u8(im)).resize((1344,840)).save('/home/claude/ap/b/v.jpg',quality=90)
