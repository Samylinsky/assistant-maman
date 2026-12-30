import sys
from PIL import Image, ImageChops
import numpy as np
a=Image.open(sys.argv[1]).convert('RGB'); b=Image.open(sys.argv[2]).convert('RGB'); d=np.asarray(ImageChops.difference(a,b)).max(axis=2).astype(int)
print(sys.argv[1],sys.argv[2],a.size,b.size,'écart moyen %.2f'%d.mean(),'points à plus de 24 : %.2f %%'%(100*(d>24).mean()),'plus de 60 : %.2f %%'%(100*(d>60).mean()))
if len(sys.argv)>3:
    k=Image.fromarray(np.clip(d*4,0,255).astype('uint8')).convert('RGB'); w=520; r=lambda i:i.resize((w,int(i.size[1]*w/i.size[0])),Image.LANCZOS); p=Image.new('RGB',(3*w+20,r(a).size[1]),(60,60,60)); p.paste(r(a),(0,0)); p.paste(r(b),(w+10,0)); p.paste(r(k),(2*w+20,0)); p.save(sys.argv[3])
