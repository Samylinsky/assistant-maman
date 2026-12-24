"""Le déroulé du décor (comètes, message, lever) : la même logique que dans l'appli."""
import math
RO,CY=0.475,0.45
class Comete:
    def __init__(s,genre,depart,duree,pts,teinte,taille,devant=False): s.genre,s.depart,s.duree,s.pts,s.teinte,s.taille,s.devant=genre,depart,duree,pts,teinte,taille,devant
    def place(s,u,e):
        """Place à l'instant u (0 à 1) ; x en largeurs d'écran, y en largeurs aussi."""
        if s.genre==0:
            (a,b),(c,d),(g,h)=s.pts; v=1-u; return v*v*a+2*v*u*c+u*u*g, (v*v*b+2*v*u*d+u*u*h)*e
        t0,sens,l1,phi,l2=s.pts; L=l1+RO*phi+l2; x=u*L; cx,cy=.5,CY*e
        if x<l1: an=t0; k=x-l1
        elif x<l1+RO*phi: an=t0+sens*(x-l1)/RO; k=0
        else: an=t0+sens*phi; k=x-l1-RO*phi
        return cx+RO*math.cos(an)-sens*math.sin(an)*k, cy+RO*math.sin(an)+sens*math.cos(an)*k
    def longueur(s,e):
        if s.genre: _,_,a,p,b=s.pts; return a+RO*p+b
        n=12; q=[s.place(i/n,e) for i in range(n+1)]; return sum(math.dist(q[i],q[i+1]) for i in range(n))
def orbite(depart,sens,teinte,taille=1.0,tours=1):
    """Elle descend le long de l'anneau, tourne autour de Nour, puis remonte dans le ciel."""
    phi=math.pi*1.18+.22+2*math.pi*tours; return Comete(1,depart,(.75+RO*phi+1.5)/1.28,(math.pi*1.18 if sens<0 else -math.pi*.18,sens,.75,phi,1.5),teinte,taille,True)
def traverse(depart,duree,a,b,c,teinte,taille): return Comete(0,depart,duree,(a,b,c),teinte,taille)
