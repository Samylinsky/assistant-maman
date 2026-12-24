"""Références en avant dans les initialisations de champs (lambdas) : ce que javac refuse."""
import re,sys,glob
for f in glob.glob('/home/claude/assistant-maman/app/src/*/java/fr/maman/vocal/*.java'):
    s=open(f).read()
    s=re.sub(r'/\*.*?\*/',lambda m:re.sub(r'[^\n]',' ',m.group(0)),s,flags=re.S)
    s=re.sub(r'"(?:\\.|[^"\\\n])*"',lambda m:'"'+' '*(len(m.group(0))-2)+'"',s)
    s=re.sub(r"'(?:\\.|[^'\\\n])'",lambda m:"'"+' '*(len(m.group(0))-2)+"'",s)
    s=re.sub(r'//[^\n]*',lambda m:' '*len(m.group(0)),s)
    # champs au niveau 1
    prof=0; champs={}; inits=[]; i=0; debut=0
    n=len(s)
    while i<n:
        c=s[i]
        if c=='{':
            if prof==1:
                # corps de méthode ou lambda de champ ?
                tete=s[debut:i]
                if re.search(r'=\s*(\([^)]*\)|\w+)\s*->\s*$',tete) or re.search(r'=\s*new\s[^;]*$',tete) or re.search(r'=\s*\{?$',tete):
                    p=1;j=i+1
                    while p: p+= (s[j]=='{')-(s[j]=='}'); j+=1
                    m=re.search(r'(\w+)\s*=',tete); 
                    k=s.index(';',j-1)
                    noms=re.findall(r'(\w+)\s*(?:=[^=]|,|;)',tete.split('=')[0]+'=x')
                    champs[m.group(1)]=debut; inits.append((m.group(1),debut,s[i:k])); i=k; debut=k+1; i+=1; continue
                else:
                    p=1;j=i+1
                    while p: p+= (s[j]=='{')-(s[j]=='}'); j+=1
                    i=j; debut=j; continue
            prof+=1
            if prof==1: debut=i+1
        elif c=='}': prof-=1; debut=i+1
        elif c==';' and prof==1:
            d=s[debut:i]; 
            if '(' not in d.split('=')[0]:
                g=d.split('=')[0]
                for nom in re.findall(r'(\w+)\s*(?:$|,)',re.sub(r'<[^>]*>','',g)): champs.setdefault(nom,debut)
                for nom in re.findall(r',\s*(\w+)\s*(?==|,|$)',re.sub(r'\([^()]*\)|<[^<>]*>','',d)): champs.setdefault(nom,debut)
                if '=' in d: inits.append((g.split()[-1] if g.split() else '?',debut,d[len(g):]))
            debut=i+1
        i+=1
    for nom,pos,corps in inits:
        for m in re.finditer(r'(?<![\w.])(\w+)\b(?!\s*\()',corps):
            x=m.group(1)
            if x in champs and champs[x]>pos and x!=nom: print(f.split('/')[-1],'ligne',s[:pos].count('\n')+2,nom,'->',x)
