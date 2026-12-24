import json,re
from playwright.sync_api import sync_playwright as P
A='/home/claude/assistant-maman/app/src/essai/assets/logo/'
S=lambda f: re.sub(r'[^\x00-\x7F]','',re.sub(r'//[^\n]*','',open(A+f).read()))
paires=[('logo.vert','logo.frag'),('points.vert','points.frag'),('logo.vert','decor.frag'),('logo.vert','pose.frag'),('ciel.vert','ciel.frag'),('message.vert','ciel.frag'),('lueur.vert','lueur.frag'),('ruban.vert','ruban.frag'),('poudre.vert','poudre.frag')]
with P() as q:
    b=q.chromium.launch(args=['--use-gl=angle','--use-angle=swiftshader','--enable-unsafe-swiftshader']); g=b.new_page()
    print(g.evaluate('''(L)=>{const c=document.createElement('canvas').getContext('webgl');if(!c)return 'pas de webgl';const R=[c.getParameter(c.MAX_VARYING_VECTORS),c.getParameter(c.MAX_VERTEX_UNIFORM_VECTORS)];
    for(const [a,b,v,f] of L){const p=c.createProgram();for(const [t,s,n] of [[c.VERTEX_SHADER,v,a],[c.FRAGMENT_SHADER,f,b]]){const o=c.createShader(t);c.shaderSource(o,s);c.compileShader(o);if(!c.getShaderParameter(o,c.COMPILE_STATUS))R.push(n+': '+c.getShaderInfoLog(o));c.attachShader(p,o)}c.linkProgram(p);R.push(a+'+'+b+' '+(c.getProgramParameter(p,c.LINK_STATUS)?'ok':'ERREUR '+c.getProgramInfoLog(p)))}return R}''',[[a,b,S(a),S(b)] for a,b in paires]))
