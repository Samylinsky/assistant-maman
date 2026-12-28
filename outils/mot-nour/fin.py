from jeu2 import *
if __name__=='__main__':
    R=pickle.load(open('tts.pkl','rb')); R3=pickle.load(open('tts3.pkl','rb')); ok=lambda x:.17*16000<len(trim(x))<.9*16000
    mot=[trim(x) for t,v,x in R['mot']+R3['mot'] if ok(x) and 'يا' not in t and TEST(v)]; ph=[x for t,v,x in R['phrase'] if TEST(v)]; ng=[(t,x) for t,v,x in R['neg']+R3['neg'] if len(x)<80000 and TEST(v)]
    cmds=[x for t,x in ng if len(t)>14][:300]; print(len(mot),len(ph),len(ng))
    with Pool(4,init) as p:
        P=p.map(pos,[(c,'mot',40000+i,cmds[i::16]) for i,c in enumerate(co(mot,16))],1)+p.map(pos,[(c,'mot',41000+i,cmds[i::16]) for i,c in enumerate(co(mot,16))],1)+p.map(pos,[(c,'phrase',45000+i,cmds[:2]) for i,c in enumerate(co(ph,16))],1)
        M=p.map(neg,[(c,49000+i) for i,c in enumerate(co([x for _,x in ng],16))],1)
    np.save('P2.npy',np.concatenate([np.load('P2.npy')]+P)); np.save('M2.npy',np.concatenate([np.load('M2.npy')]+M))
