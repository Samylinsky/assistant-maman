# La page « Nour vivante », au même instant que l'essai Java : même hasard, sans comètes ni message. usage : modèle secondes,… sortie largeur hauteur
import asyncio, sys, base64, http.server, threading, io, os
from playwright.async_api import async_playwright
from PIL import Image
n,ts,sortie,L,Ht=sys.argv[1],sys.argv[2].split(','),sys.argv[3],int(sys.argv[4]),int(sys.argv[5]); parle=int(os.environ.get('PARLE','0'))
O='/home/claude/ap/page/out/'; h=open(O+'index.html',encoding='utf-8').read()
m='const melanger = S => { for (let i = S.length - 1; i > 0; i--) { const j = Math.floor(hasard() * (i + 1)); [S[i], S[j]] = [S[j], S[i]]; } return S; };\n'
for a,b in (("prendre(8).sort(() => hasard() - 0.5)","melanger(prendre(8))"),("[...this.m.surprises].sort(() => hasard() - 0.5)","melanger([...this.m.surprises])"),("const hasard = () =>",None)):
    assert h.count(a)==1,(h.count(a),a)
    if b: h=h.replace(a,b)
i=h.index("const hasard = () =>"); j=h.index('\n',i)+1; h=h[:j]+m+h[j:]
class H(http.server.SimpleHTTPRequestHandler):
    def __init__(s,*k,**w): super().__init__(*k,directory=O,**w)
    def log_message(s,*k): pass
    def do_GET(s):
        if s.path.startswith('/index.html'): d=h.encode(); s.send_response(200); s.send_header('Content-Type','text/html'); s.send_header('Content-Length',str(len(d))); s.end_headers(); s.wfile.write(d)
        else: super().do_GET()
async def main():
    srv=http.server.ThreadingHTTPServer(('127.0.0.1',0),H); threading.Thread(target=srv.serve_forever,daemon=True).start()
    async with async_playwright() as p:
        b=await p.chromium.launch(args=['--use-gl=angle','--use-angle=swiftshader','--enable-unsafe-swiftshader','--ignore-gpu-blocklist']); c=await b.new_page(viewport={'width':L//2,'height':Ht//2},device_scale_factor=2)
        c.on('pageerror',lambda e:print('ERREUR',str(e)[:600])); await c.goto(f'http://127.0.0.1:{srv.server_port}/index.html#essai-modele-{n}')
        for _ in range(240):
            if await c.evaluate('!!window.nour'): break
            await asyncio.sleep(.25)
        await c.evaluate("""([parle]) => { const M=nour.M; M.scene.attenteComete=1e9; M.scene.attenteMessage=1e9; M.ardoises.repos=5; nour.mesurer(); nour.pas=(t)=>{ for(let i=0;i<Math.round(t*60);i++){ const t=M.etat.t; M.niveau = parle && (t%6)>parle ? Math.max(0,0.5+0.5*Math.sin(t*7)) : 0; nour.avancer(1/60); } } }""",[parle])
        fait=0
        for t in ts:
            await c.evaluate('t=>nour.pas(t)',float(t)-fait); fait=float(t)
            u=await c.evaluate("()=>{nour.dessiner(); return document.getElementById('toile').toDataURL('image/png')}"); Image.open(io.BytesIO(base64.b64decode(u.split(',')[1]))).convert('RGB').save(sortie.replace('%',t))
        print(await c.evaluate("nour.M.tawaf.gens[0].a+' '+nour.M.eau.gouttes.length+' '+nour.M.scene.t+' '+nour.M.etat.t")); await b.close()
asyncio.run(main())
