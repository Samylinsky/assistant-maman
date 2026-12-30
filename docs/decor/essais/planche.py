import sys
from PIL import Image
W=int(sys.argv[2]); L=sys.argv[3:]; r=lambda i:i.resize((W,int(i.size[1]*W/i.size[0])),Image.LANCZOS); I=[r(Image.open(f'/home/claude/gl/out/{f}.png').convert('RGB')) for f in L]
p=Image.new('RGB',(sum(i.size[0]+8 for i in I)-8,max(i.size[1] for i in I)),(60,60,60)); x=0
for i in I: p.paste(i,(x,0)); x+=i.size[0]+8
p.save(sys.argv[1]); print(p.size)
