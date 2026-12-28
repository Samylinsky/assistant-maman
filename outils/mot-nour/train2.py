from train import *
import train
if __name__=='__main__':
    t0=time.time(); P=np.load('P2.npy'); M=np.load('M2.npy'); d=np.load('jeu.npz'); Z=d['Z']; E=pickle.load(open('E.pkl','rb'))
    T=pickle.load(open('te.pkl','rb')); cmds=[x for t,v,x in T['neg_te'] if len(t)>14]
    if not os.path.exists('test.pkl'):
        with Pool(4,init) as p:
            if os.path.exists('G.pkl'): G=pickle.load(open('G.pkl','rb'))
            else:
                fr=sorted(glob.glob('fr/fr_fr/audio/test/*.wav')); ar=sorted(glob.glob('ar/ar_eg/audio/test/*.wav')); es=[f for f in sorted(glob.glob('esc/*/audio/*.wav')) if os.path.basename(f).startswith('5-')]
                G={n:p.map(testneg,[(c,0) for c in co(l,8)]) for n,l in (('fr',fr),('ar',ar),('bruit',es))}; pickle.dump(G,open('G.pkl','wb'))
            H={}
            for n,k,snr in (('mot calme','mot_te',(18,32)),('mot bruit','mot_te',(5,15)),('phrase calme','phrase_te',(18,32)),('proches','neg_te',(10,32))):
                H[n]=sum(p.map(testpos,[(c,i,snr,cmds) for i,c in enumerate(co(T[k],8))]),[])
        pickle.dump((G,H),open('test.pkl','wb'))
    G,H=pickle.load(open('test.pkl','rb')); print('test',time.time()-t0,flush=True)
    rg=np.random.RandomState(1)
    F=np.concatenate([np.concatenate([w[:14],w[14+rg.randint(4)::4]]) for w in (win(e.astype(np.float32)).astype(np.float16) for e in E)])
    sc=StandardScaler().fit(np.concatenate([F[::9],P[::5],M[::9]]).astype(np.float32)); dur=np.zeros((0,768),np.float16)
    taille=tuple(int(x) for x in os.environ.get('H','128,32').split(','))
    for tour in range(int(os.environ.get('T','3'))):
        X=np.concatenate([np.repeat(P,2,0),M,F,Z]+[dur]*4); y=np.r_[np.ones(2*len(P)),np.zeros(len(X)-2*len(P))].astype(int)
        m=MLPClassifier(taille,alpha=3e-4,batch_size=512,learning_rate_init=1e-3); ne=6
        for ep in range(ne):
            if ep: m._optimizer.learning_rate_init=1e-3*.5**ep
            o=rg.permutation(len(X))
            for i in range(0,len(o),150000):
                j=o[i:i+150000]; m.partial_fit(sc.transform(X[j].astype(np.float32)).astype(np.float32),y[j],classes=[0,1])
        pickle.dump((m,sc),open('m.pkl','wb')); net(m,sc,'nour.bin')
        print('tour',tour,X.shape,m.loss_,time.time()-t0,flush=True)
        h={n:sum(len(w) for w in G[n])*.08/3600 for n in G}
        gp={n:[pr(m,sc,w) for w in G[n]] for n in G}; hp={n:[(t,v,lis(pr(m,sc,w)),a0) for t,v,w,a0 in H[n]] for n in H}; pickle.dump((gp,hp),open('scores.pkl','wb'))
        for th in (.5,.8,.9,.95,.98,.99,.995,.998,.999):
            print(th,{n:round(sum(faux(p,th) for p in gp[n])/h[n],2) for n in gp},{n:round(float(np.mean([p.max()>=th for t,v,p,a in hp[n]])),3) for n in hp},flush=True)
        if tour<2:
            D=[]
            for k in range(0,len(E),200):
                w=np.concatenate([win(e.astype(np.float32)) for e in E[k:k+200]]).astype(np.float16); D.append(w[pr(m,sc,w)>.15])
            dur=np.concatenate([dur]+D); print('durs',dur.shape,time.time()-t0,flush=True)
