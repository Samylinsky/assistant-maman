from feat import *
from jeu import pos,neg,co
import time
HO=('upmc','tjiho-model3','kerstin','dfki','fa_IR-ganji','sharvard')
TEST=lambda v:any(z in v for z in HO) or v in ['ko%d'%i for i in range(3,53,5)]
def emfich(a):
    l,seed=a; rng=random.Random(seed); np.random.seed(seed); X=[]
    for f in l:
        x,r=sf.read(f,dtype='float32')
        if r!=16000: x=np.interp(np.arange(int(len(x)*16000/r))*r/16000,np.arange(len(x)),x)
        x=x/(rms(x)+1e-6)*10**(rng.uniform(-42,-16)/20)
        x=np.concatenate([np.random.randn(16000)*1e-4,x,np.random.randn(8000)*1e-4]); X.append(emb(x).astype(np.float16))
    return X
if __name__=='__main__':
    t0=time.time(); R=pickle.load(open('tts.pkl','rb')); R3=pickle.load(open('tts3.pkl','rb'))
    ok=lambda x:.17*16000<len(trim(x))<.9*16000
    mot=[(t,v,trim(x)) for t,v,x in R['mot']+R3['mot'] if ok(x) and 'يا' not in t]
    ng=[(t,v,x) for t,v,x in R['neg']+R3['neg'] if len(x)<16000*5]
    ph=[(t,v,x) for t,v,x in R['phrase'] if 'gilles' not in v]
    D={'mot_te':[z for z in mot if TEST(z[1])],'phrase_te':[z for z in ph if TEST(z[1])],'neg_te':[z for z in ng if TEST(z[1])]}
    rg=random.Random(3); 
    for k in D: rg.shuffle(D[k]); D[k]=D[k][:900]
    tout=len(sys.argv)>1
    tr=lambda l:[z[2] for z in l if tout or not TEST(z[1])]
    print({k:len(v) for k,v in D.items()},len(tr(mot)),len(tr(ph)),len(tr(ng)),flush=True)
    pickle.dump(D,open('te.pkl','wb')); os.path.exists('test.pkl') and os.remove('test.pkl')
    cmds=[x for t,v,x in ng if len(t)>14 and not TEST(v)][:400]
    with Pool(4,init) as p:
        P=[]
        for rep in range(2): P+=p.map(pos,[(c,'mot',20000+100*rep+i,cmds[i::16]) for i,c in enumerate(co(tr(mot),16))],1)
        for rep in range(2): P+=p.map(pos,[(c,'phrase',25000+100*rep+i,cmds[:2]) for i,c in enumerate(co(tr(ph),16))],1)
        P=np.concatenate(P); print('pos',P.shape,time.time()-t0,flush=True); np.save('P2.npy',P)
        M=np.concatenate(p.map(neg,[(c,29000+i) for i,c in enumerate(co(tr(ng),16))],1)); np.save('M2.npy',M); print('neg',M.shape,time.time()-t0,flush=True)
        if not os.path.exists('E.pkl'):
            g=sorted(glob.glob('fr/fr_fr/audio/train/*.wav'))+sorted(glob.glob('ar/ar_eg/audio/train/*.wav'))
            E=sum(p.map(emfich,[(c,i) for i,c in enumerate(co(g,40))],1),[]); pickle.dump(E,open('E.pkl','wb')); print('E',len(E),time.time()-t0,flush=True)
