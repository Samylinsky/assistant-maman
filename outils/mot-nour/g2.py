import os; os.environ['NS']='0.9'
from gen import *
import time
KO='/tmp/w/dl/x_ko/kokoro-multi-lang-v1_0/'
V=sorted(glob.glob('/tmp/w/dl/x_t_*/*/')+glob.glob('/tmp/w/dl/x_t2_*/*/'))
A=["Nour.","Nour !","Nour ?","Nour,","Nour","Nour…"]
AR=["نور","نُور.","يا نور","نُورْ!"]
CMD=["ouvre TikTok.","appelle Sabrina.","mets la chaîne algérienne.","quelle heure est-il ?","mets le Coran.","télévision.","ouvre WhatsApp.","lis mes messages.","tu m'entends ?","ouvre YouTube s'il te plaît."]
B=[ "Nour, "+c for c in CMD]+["Nour "+c for c in CMD]
BAR=["نور، افتحي تيك توك","نُور حطيلي القرآن","نور شحال الساعة"]
W="pour jour four tour cour nous nord noir amour bonjour toujours nourriture nourrir non nuit neuf nombre mourir lourd sourd nounours tambour retour velours autour secours oui allô maman papa Nora Nadia Noé Samir nord-ouest noyau nouveau nouvelle nougat noeud nez note court mort encore alors heure beurre soeur coeur peur fleur docteur sur dur mur leur dehors d'accord dour bourre".split()
C=[w+p for w in W for p in (".","!",", viens ici.",", ouvre la porte.")]+["Un jour, je partirai.","Nous allons manger.","Pour demain, on verra.","Bonjour, comment ça va ?","Tout le monde est là.","Non, ouvre la fenêtre.","Où est mon téléphone ?","Ouvre TikTok.","Appelle Sabrina.","Mets la télévision."]
CAR=["نهار","دار","نار","نوم","نعم","حور","دور","سور","نحن","ناس","نورمال","صباح النور والخير","بونجور"]
def kjob(a):
    texts,sids,n,seed=a; random.seed(seed); os.environ['OMP_NUM_THREADS']='1'
    t=s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(kokoro=s.OfflineTtsKokoroModelConfig(model=KO+'model.onnx',voices=KO+'voices.bin',tokens=KO+'tokens.txt',data_dir=KO+'espeak-ng-data',dict_dir=KO+'dict',lexicon='',lang='fr'),num_threads=1)))
    out=[]
    for sid in sids:
        for i in range(n):
            x=random.choice(texts); g=t.generate(x,sid=sid,speed=random.uniform(.7,1.3))
            if len(g.samples)>1000: out.append((x,'ko%d'%sid,rs(g.samples,g.sample_rate)))
    return out
if __name__=='__main__':
    t0=time.time(); R={}
    with Pool(4) as p:
        for nom,fr,ar,n,nk in (('mot',A,AR,200,2),('phrase',B,BAR,150,1),('neg',C,CAR,350,2)):
            r=sum(p.map(job,[(v,fr if 'fr_FR' in v else ar,n//2,sd) for v in V for sd in (1,2)],chunksize=1),[])
            t1=time.time(); k=sum(p.map(kjob,[(fr,range(i,min(53,i+7)),nk,i) for i in range(0,53,7)],chunksize=1),[])
            R[nom]=r+k; print(nom,len(r),len(k),t1-t0,time.time()-t0,np.mean([len(x[2]) for x in r])/16000,flush=True)
            pickle.dump(R,open('tts.pkl','wb'))
