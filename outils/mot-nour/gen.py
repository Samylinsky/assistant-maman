import sherpa_onnx as s,glob,numpy as np,random,sys,os,pickle
from multiprocessing import Pool
V=sorted(glob.glob('/tmp/w/dl/x_t_*/*/'))
def mk(d):
    m=[f for f in glob.glob(d+'*.onnx')][0]
    return s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=m,tokens=d+'tokens.txt',data_dir=d+'espeak-ng-data',noise_scale=float(os.environ.get('NS','0.8')),noise_scale_w=1.0),num_threads=1)))
def rs(x,a,b=16000):
    x=np.asarray(x,np.float32); X=np.fft.rfft(x); n=int(len(x)*b/a); 
    Y=np.zeros(n//2+1,complex); k=min(len(X),len(Y)); Y[:k]=X[:k]; return (np.fft.irfft(Y,n)*b/a).astype(np.float32)
def job(a):
    d,texts,n,seed=a; random.seed(seed); t=mk(d); out=[]
    for i in range(n):
        x=random.choice(texts); sp=random.uniform(.65,1.35); sid=random.randrange(max(1,t.num_speakers))
        g=t.generate(x,sid=sid,speed=sp); len(g.samples)>1000 and out.append((x,d.split('/')[-2],rs(g.samples,g.sample_rate)))
    return out
