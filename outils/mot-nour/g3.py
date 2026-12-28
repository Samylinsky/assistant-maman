import os,time; os.environ['NS']='0.8'
from gen import *; from g2 import kjob,A,B as PH,C,W; from feat import trim
V3=sorted(glob.glob('/tmp/w/dl/x_t3_*/*/'))
POS={'de':["nur.","Nur!","nur","Nur?"],'tr':["Nur.","Nur!","nur"],'fa':["نور","نور.","نور!"],'es':["nur","Nur.","nur!"],'it':["nur","Nur."],'pt':["nur","Nur."],'ro':["nur","Nur."],'ca':["nur","Nur."],'cy':["nŵr","Nwr."],'pl':["nur","Nur."],'cs':["nur","Nur."]}
NEG={'de':"nun nie neu Uhr vor Natur Tour pur nah ruf nein Nuss unter gut Schnur Spur ja Tür für der".split(),'tr':"ne bu dur var şu onu burada nane bana yer çamur yağmur sonra nerede gör olur".split(),'fa':"نان دور روز شور نه نام مادر کور زور امروز بود نرو سلام چطور".split(),
 'es':"no nube nueve luna duro noche muro norte nunca un sur puro nadie amor señor".split(),'it':"no nove nuovo luna duro muro notte nord nulla un puro".split(),'pt':"não nove luz duro muro noite norte nunca puro amor".split(),'ro':"nu nou nor dur jur zbor noapte nord sunt pur".split(),'ca':"no nou dur mur nit nord un pur lluna".split(),'cy':"na nos dŵr mawr nawr un dyn ty gŵr".split(),'pl':"nie nowy mur dur góra noc nur tu sznur chór ona".split(),'cs':"ne noc nový dur můr tur hory nůž on".split()}
NEG['pl'].remove('nur')
if __name__=='__main__':
    t0=time.time(); R={'mot':[],'neg':[]}
    L=lambda v:v.split('piper-')[1][:2]
    with Pool(4) as p:
        r=sum(p.map(job,[(v,POS[L(v)],100,s_) for v in V3 for s_ in (1,2)],1),[]); R['mot']+=r; print(len(r),time.time()-t0,flush=True)
        r=sum(p.map(job,[(v,NEG[L(v)],60,s_) for v in V3 for s_ in (1,2)],1),[]); R['neg']+=r; print(len(r),time.time()-t0,flush=True)
        pickle.dump(R,open('tts3.pkl','wb'))
        k=sum(p.map(kjob,[(A,range(i,min(53,i+4)),12,i+50) for i in range(0,53,4)],1),[]); R['mot']+=k; print(len(k),time.time()-t0,flush=True)
        pickle.dump(R,open('tts3.pkl','wb'))
        k=sum(p.map(kjob,[([w+'.' for w in W],range(i,min(53,i+4)),6,i+90) for i in range(0,53,4)],1),[]); R['neg']+=k; print(len(k),time.time()-t0,flush=True)
        pickle.dump(R,open('tts3.pkl','wb'))
