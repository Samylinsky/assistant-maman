from train import *
import collections
m,sc=pickle.load(open('m.pkl','rb')); G,H=pickle.load(open('test.pkl','rb'))
h={n:sum(len(w) for w in G[n])*.08/3600 for n in G}
sg={n:[(sc.transform(w.astype(np.float32)).astype(np.float32),) for w in G[n]] for n in G}
pg={n:[m.predict_proba(w[0])[:,1] for w in sg[n]] for n in G}
def norm(x): return x/np.linalg.norm(x,axis=1,keepdims=True)
import sys
for couche in ('brut','cachee'):
    def rep(x):
        if couche=='brut': return norm(x)
        return norm(np.maximum(0,x@m.coefs_[0]+m.intercepts_[0])+1e-6)
    V=collections.defaultdict(list)
    for t,v,w,a in H['mot calme']: V[v].append(w)
    B=collections.defaultdict(list)
    for t,v,w,a in H['mot bruit']+H['phrase calme']: B[v].append(w)
    V={v:l for v,l in V.items() if len(l)>25}; rg=[(n,rep(w[0])) for n in G for w in sg[n]]; pp=[p for n in G for p in pg[n]]
    res=collections.defaultdict(list)
    for v,l in V.items():
        T=[]
        for w in l[:7]:
            x=sc.transform(w.astype(np.float32)).astype(np.float32); p=m.predict_proba(x)[:,1]; k=p.argmax()
            if p[k]>.15 and len(T)<5: T.append(x[k:k+1])
        if len(T)<3: print('rate',v); continue
        T=rep(np.concatenate(T)); fa={}; 
        S=[(n,(r@T.T).max(1),lis_) for (n,r),lis_ in zip(rg,[np.r_[0,lis(p)] for p in pp])]
        def ev(l2):
            o=[]
            for w in l2:
                x=sc.transform(w.astype(np.float32)).astype(np.float32); o.append((np.r_[0,lis(m.predict_proba(x)[:,1])],(rep(x)@T.T).max(1)))
            return o
        c1,c2=ev(l[7:]),ev(B[v])
        for th in (.98,.99,.995):
          for d in (.1,.3,.6):
            for c in ((.35,.45,.55,.65,.75,2) if couche=='brut' else (.6,.7,.8,.85,.9,2)):
                f=lambda p,s:(p>=th)|((p>=d)&(s>=c))
                F={n:0 for n in G}
                for n,s,p in S:
                    k=np.where(f(p,s))[0]; last=-99
                    for i in k:
                        if i-last>25: F[n]+=1; last=i
                res[(th,d,c)].append((np.mean([f(p,s).any() for p,s in c1]),np.mean([f(p,s).any() for p,s in c2]) if c2 else 0,F['fr']/h['fr'],F['ar']/h['ar'],F['bruit']/h['bruit']))
    print(couche,len(V))
    for k,r in res.items():
        a=np.mean(r,0); 
        if a[2]<4.5: print(k,np.round(a,2))
