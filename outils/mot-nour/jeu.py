from feat import *
def pos(a):
    l,kind,seed,cmds=a; rng=random.Random(seed); np.random.seed(seed); X=[]
    for x in l:
        su=rng.choice(cmds) if kind=='mot' and rng.random()<.5 else None
        y,a0,b0=scene(x,rng,suite=su); W=win(emb(y))
        for i in range(len(W)):
            f=FIN(i+N-1)
            if kind=='mot': ok=b0-600<=f<=b0+4000 and f>a0+3500
            else: ok=a0+6500<=f<=a0+9500
            if ok: X.append(W[i])
    return np.array(X,np.float16)
def neg(a):
    l,seed=a; rng=random.Random(seed); np.random.seed(seed); X=[]
    for x in l:
        W=win(emb(scene(x,rng)[0])); X.append(W[rng.randrange(2)::2])
    return np.concatenate(X).astype(np.float16)
def fich(a):
    l,seed,pas=a; rng=random.Random(seed); np.random.seed(seed); X=[]
    for f in l:
        x,r=sf.read(f,dtype='float32')
        if r!=16000: x=np.interp(np.arange(int(len(x)*16000/r))*r/16000,np.arange(len(x)),x)
        x=x/(rms(x)+1e-6)*10**(rng.uniform(-42,-16)/20)
        x=np.concatenate([np.random.randn(16000)*1e-4,x,np.random.randn(8000)*1e-4]); W=win(emb(x))
        # tous les débuts de phrase, puis un sur « pas »
        X.append(W[:14]); X.append(W[14+rng.randrange(pas)::pas])
    return np.concatenate(X).astype(np.float16)
def co(l,k): return [l[i::k] for i in range(k)]
if __name__=='__main__':
    import time; t0=time.time()
    R=pickle.load(open('tts.pkl','rb'))
    TEST=lambda v:any(z in v for z in ('upmc','tjiho-model3','kareem-low','kareem-medium')) or v in ['ko%d'%i for i in range(3,53,5)]
    D={}
    for k in R:
        D[k+'_te']=[(t,v,x) for t,v,x in R[k] if TEST(v)]; D[k+'_tr']=[(t,v,x) for t,v,x in R[k] if not TEST(v)]
    pickle.dump({k:v for k,v in D.items() if k.endswith('te')},open('te.pkl','wb'))
    cmds=[x for t,v,x in D['neg_tr'] if len(t)>14]
    g=sorted(glob.glob('fr/fr_fr/audio/train/*.wav'))+sorted(glob.glob('ar/ar_eg/audio/train/*.wav')); random.Random(1).shuffle(g)
    e=[f for f in sorted(glob.glob('esc/*/audio/*.wav')) if not os.path.basename(f).startswith('5-')]
    with Pool(4,init) as p:
        P=[]
        for rep in range(6): P+=p.map(pos,[(c,'mot',100*rep+i,cmds[:200]) for i,c in enumerate(co([x for _,_,x in D['mot_tr']],8))],1)
        for rep in range(4): P+=p.map(pos,[(c,'phrase',5000+100*rep+i,cmds[:2]) for i,c in enumerate(co([x for _,_,x in D['phrase_tr']],8))],1)
        P=np.concatenate(P); print('pos',P.shape,time.time()-t0,flush=True)
        M=[]
        for rep in range(3): M+=p.map(neg,[(c,9000+100*rep+i) for i,c in enumerate(co([x for _,_,x in D['neg_tr']],8))],1)
        M=np.concatenate(M); print('durs',M.shape,time.time()-t0,flush=True)
        F=np.concatenate(p.map(fich,[(c,i,3) for i,c in enumerate(co(g,40))],1)); print('parole',F.shape,time.time()-t0,flush=True)
        Z=np.concatenate(p.map(fich,[(c,i,3) for i,c in enumerate(co(e,16))],1)); print('bruits',Z.shape,time.time()-t0,flush=True)
    np.savez('jeu.npz',P=P,M=M,F=F,Z=Z)
