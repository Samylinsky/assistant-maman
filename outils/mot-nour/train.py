from feat import *
from jeu import co
import struct,time
from sklearn.neural_network import MLPClassifier
from sklearn.preprocessing import StandardScaler
def lire(f):
    x,r=sf.read(f,dtype='float32')
    return x if r==16000 else np.interp(np.arange(int(len(x)*16000/r))*r/16000,np.arange(len(x)),x)
def testneg(a):
    l,gain=a; out=[]; rng=random.Random(5)
    x=np.concatenate([np.concatenate([(lambda y:y/(rms(y)+1e-6)*10**(rng.uniform(-38,-18)/20))(lire(f)),np.random.randn(8000)*1e-4]) for f in l])
    return win(emb(x)).astype(np.float16)
def testpos(a):
    l,seed,snr,cmds=a; rng=random.Random(seed); np.random.seed(seed); out=[]
    for t,v,x in l:
        su=rng.choice(cmds) if len(t)<8 and rng.random()<.5 else None
        y,a0,b0=scene(x,rng,snr=snr,suite=su); out.append((t,v,win(emb(y)).astype(np.float16),a0))
    return out
def net(m,sc,f):
    c=[768]+[w.shape[1] for w in m.coefs_]
    with open(f,'wb') as o:
        o.write(struct.pack('<%di'%(len(c)+1),len(c),*c))
        o.write(sc.mean_.astype('<f4').tobytes()); o.write(sc.scale_.astype('<f4').tobytes())
        for w,b in zip(m.coefs_,m.intercepts_): o.write(w.T.astype('<f4').tobytes()); o.write(b.astype('<f4').tobytes())
def pr(m,sc,W): return m.predict_proba(sc.transform(W.astype(np.float32)))[:,1] if len(W) else np.zeros(0)
def lis(p): return (p[1:]+p[:-1])/2 if len(p)>1 else p
def faux(p,th):
    k=np.where(lis(p)>=th)[0]; n=0; last=-99
    for i in k:
        if i-last>25: n+=1
        last=i if i-last>25 else last
    return n
if __name__=='__main__':
    t0=time.time(); d=np.load('jeu.npz'); P,M,F,Z=[d[k] for k in 'PMFZ']; print(P.shape,M.shape,F.shape,Z.shape)
    T=pickle.load(open('te.pkl','rb')); cmds=[x for t,v,x in T['neg_te'] if len(t)>14]
    if not os.path.exists('test.pkl'):
        with Pool(4,init) as p:
            fr=sorted(glob.glob('fr/fr_fr/audio/test/*.wav')); ar=sorted(glob.glob('ar/ar_eg/audio/test/*.wav')); es=[f for f in sorted(glob.glob('esc/*/audio/*.wav')) if os.path.basename(f).startswith('5-')]
            G={n:p.map(testneg,[(c,0) for c in co(l,8)]) for n,l in (('fr',fr),('ar',ar),('bruit',es))}
            H={}
            for n,k,snr in (('mot calme','mot_te',(18,32)),('mot bruit','mot_te',(5,15)),('phrase calme','phrase_te',(18,32)),('phrase bruit','phrase_te',(5,15)),('proches','neg_te',(10,32))):
                H[n]=sum(p.map(testpos,[(c,i,snr,cmds) for i,c in enumerate(co(T[k],8))]),[])
        pickle.dump((G,H),open('test.pkl','wb'))
    G,H=pickle.load(open('test.pkl','rb'))
    dur=1 if len(sys.argv)<2 else int(sys.argv[1])
    X=np.concatenate([np.repeat(P,3,0),np.repeat(M,2,0),F,Z]).astype(np.float32); y=np.r_[np.ones(3*len(P)),np.zeros(len(X)-3*len(P))].astype(int)
    sc=StandardScaler().fit(X[::7]); X=sc.transform(X).astype(np.float32); print('X',X.shape,time.time()-t0,flush=True)
    m=MLPClassifier((96,32),alpha=1e-3,batch_size=1024,learning_rate_init=1e-3,max_iter=1); 
    rs_=np.random.RandomState(0); E=int(os.environ.get('EP','6'))
    for ep in range(E):
        m.set_params(learning_rate_init=1e-3*(.5**ep)); 
        if ep: m._optimizer.learning_rate_init=m._optimizer.learning_rate=1e-3*(.55**ep)
        o=rs_.permutation(len(X))
        for i in range(0,len(o),200000):
            m.partial_fit(X[np.sort(o[i:i+200000])],y[np.sort(o[i:i+200000])],classes=[0,1])
        print('ep',ep,m.loss_,time.time()-t0,flush=True)
    pickle.dump((m,sc),open('m.pkl','wb')); net(m,sc,'nour.bin')
    h={n:sum(len(w) for w in G[n])*.08/3600 for n in G}; print('heures',h)
    gp={n:[pr(m,sc,w) for w in G[n]] for n in G}; hp={n:[(t,v,lis(pr(m,sc,w)),a0) for t,v,w,a0 in H[n]] for n in H}
    pickle.dump((gp,hp),open('scores.pkl','wb'))
    for th in (.5,.8,.9,.95,.98,.99,.995,.999):
        print(th,{n:round(sum(faux(p,th) for p in gp[n])/h[n],2) for n in gp},{n:round(float(np.mean([p.max()>=th for t,v,p,a in hp[n]])),3) for n in hp})
