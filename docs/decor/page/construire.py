# Assemble la page : tout dans index.html, les images à côté
import base64, glob, os, re, json
A='/home/claude/ap/'; S=A+'page/src/'; O=A+'page/out/'
b64=lambda p: base64.b64encode(open(p,'rb').read()).decode()
h=open(S+'page.html').read()
vu=set(re.findall(r"'([a-z_]+\.(?:vert|frag))'",open(S+'dessin.js').read()))
d=''.join('<script type="x-shader/x-%s" id="%s">\n%s</script>\n'%('vertex' if f.endswith('.vert') else 'fragment',os.path.basename(f),open(f).read()) for f in sorted(glob.glob(S+'*.vert')+glob.glob(S+'*.frag')) if os.path.basename(f) in vu)
R=A+'polices/node_modules/@fontsource/reem-kufi/files/reem-kufi-latin-%d-normal.woff2'
pol=''.join("@font-face{font-family:'Reem Kufi Nour';font-weight:%d;font-display:swap;src:url(data:font/woff2;base64,%s) format('woff2')}\n"%(g,b64(R%g)) for g in (400,500))
mo=open(S+'modeles.js').read()
for n in range(1,6):
    g=json.load(open(A+'b/g%d.json'%n)); mo=mo.replace('/*GRAND%d*/null'%n,json.dumps({'cote':g['cote'],'balcon':[round(x,4) for x in g['balcon']],'homme':[round(x,4) for x in g['homme']]},separators=(',',':')))
for k,v in {'<!--DESSINS-->':d,'/*POLICES*/':pol,'/*NOMS*/[]':json.dumps(json.load(open(A+'noms.json')),ensure_ascii=False,separators=(',',':')),'/*MESSAGE*/':b64('/home/claude/samylinsky/assistant-maman/app/src/essai/assets/logo/message.bin'),
    '/*MONDE*/':open(S+'monde.js').read(),'/*MODELES*/':mo,'/*ANIMAUX*/':open(S+'animaux.js').read(),'/*ARDOISES*/':open(S+'ardoises.js').read(),'/*DESSIN*/':open(S+'dessin.js').read(),'/*PAGE*/':open(S+'page.js').read()}.items():
    assert h.count(k)==1,(k,h.count(k)); h=h.replace(k,v)
open(O+'index.html','w').write(h); print(len(h),'octets')
manque=[f for f in set(re.findall(r"'([a-z_0-9]+\.(?:jpg|png|webp|mp3))'",h))|{'%s%d.%s'%(n,m,e) for m in range(1,6) for n,e in (('fond','jpg'),('mecque','webp'),('lampes','png'),('foule','webp'),('priere','webp'),('balcon','webp'),('homme','webp'))} if not os.path.exists(O+f)]
print('manque encore :',sorted(manque))
