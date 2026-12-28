import numpy as np,onnxruntime as ort,glob,pickle,random,os,sys,soundfile as sf
from multiprocessing import Pool
S=None
def init():
    global S
    o=ort.SessionOptions(); o.intra_op_num_threads=1; o.inter_op_num_threads=1
    S=[ort.InferenceSession('/tmp/w/dl/'+f,o,providers=['CPUExecutionProvider']) for f in ('mel.onnx','emb.onnx')]
def emb(x):
    """x: float -1..1 16k -> (T,96), embedding t covers mel frames 8t..8t+76"""
    x=(np.clip(x,-1,1)*32767).astype(np.float32)
    m=S[0].run(None,{S[0].get_inputs()[0].name:x[None]})[0].reshape(-1,32)/10+2
    n=(len(m)-76)//8+1
    if n<1: return np.zeros((0,96),np.float32)
    w=np.stack([m[8*i:8*i+76] for i in range(n)])[...,None].astype(np.float32); r=[]
    for i in range(0,n,64): r.append(S[1].run(None,{S[1].get_inputs()[0].name:w[i:i+64]})[0].reshape(-1,96))
    return np.concatenate(r)
FIN=lambda t:(8*t+76)*160+352   # sample where embedding t ends
N=8
def win(E): return np.stack([E[i:i+N].ravel() for i in range(len(E)-N+1)]).astype(np.float32) if len(E)>=N else np.zeros((0,N*96),np.float32)
def trim(x,s=.03):
    a=np.abs(x); k=np.where(a>s*a.max())[0]; return x[max(0,k[0]-160):k[-1]+160]
def rev(x,rng):
    if rng.random()<.4: return x
    t=rng.uniform(.05,.45); n=int(16000*t); h=np.random.randn(n)*np.exp(-6.9*np.arange(n)/n); h/=np.sqrt((h**2).sum()); h*=rng.uniform(.1,.7); h[0]=1
    L=len(x)+n; return np.fft.irfft(np.fft.rfft(x,L)*np.fft.rfft(h,L),L)[:len(x)+n//3]
def pitch(x,rng,am=.18):
    f=2**rng.uniform(-am*1.5,am*1.5); n=int(len(x)/f); return np.interp(np.arange(n)*f,np.arange(len(x)),x)
def rms(x): return np.sqrt(np.mean(x**2)+1e-9)
def tilt(x,rng):
    X=np.fft.rfft(x); f=np.linspace(0,8000,len(X))+1; g=(np.maximum(f,150)/1000)**rng.uniform(-.35,.35)
    if rng.random()<.3: g*=1/(1+(f/rng.uniform(3000,7000))**6)
    return np.fft.irfft(X*g,len(x))
B=None
def bruit(n,rng,dur=False):
    global B
    if B is None:
        B=(sorted(glob.glob('/tmp/w/esc/*/audio/*.wav')),sorted(glob.glob('/tmp/w/fr/fr_fr/audio/train/*.wav'))[:600]+sorted(glob.glob('/tmp/w/ar/ar_eg/audio/train/*.wav'))[:600])
    k=rng.random()
    if k<.35: return np.random.randn(n)
    f=rng.choice(B[0] if k<.75 else B[1]); x,r=sf.read(f,dtype='float32')
    if r!=16000: x=np.interp(np.arange(int(len(x)*16000/r))*r/16000,np.arange(len(x)),x)
    if len(x)<n: x=np.tile(x,n//len(x)+1)
    i=rng.randrange(len(x)-n+1); return x[i:i+n]
def scene(x,rng,snr=(4,32),suite=None):
    """bruit + mot ; rend (son, debut du mot, fin du mot)"""
    w=trim(x); 
    if rng.random()<.8: w=pitch(w,rng)
    d=len(w); w=tilt(rev(w,rng),rng); w=w/rms(w[:d])
    pre=rng.randrange(20800,30000); 
    if suite is not None:
        q=trim(suite); q=q/rms(q); q=np.concatenate([np.zeros(rng.randrange(300,9000)),q[:24000]])
        z=np.zeros(max(len(w),d+len(q))); z[:len(w)]+=w; z[d:d+len(q)]+=q*rng.uniform(.6,1.2); w=z
    n=pre+max(len(w),d)+rng.randrange(9000,16000)
    y=np.zeros(n); y[pre:pre+len(w)]=w
    b=bruit(n,rng); b=b/rms(b); y=y+b*10**(-rng.uniform(*snr)/20)
    y=y*10**(rng.uniform(-42,-16)/20)
    return y,pre,pre+d
