import sys; from PIL import Image
a=Image.open(sys.argv[1]).convert('RGBA'); bg=Image.new('RGBA',a.size,(30,60,66,255)); bg.alpha_composite(a); 
if len(sys.argv)>3: bg=bg.resize((int(sys.argv[3]),int(a.size[1]*int(sys.argv[3])/a.size[0])),Image.LANCZOS)
bg.convert('RGB').save(sys.argv[2],quality=92)
