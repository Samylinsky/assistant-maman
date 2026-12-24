#!/usr/bin/env python3
"""lire.py N : récupère les résultats de l'essai n° N (branche du projet) et les affiche, comparés aux essais d'avant."""
import sys, subprocess, json, glob, os
n = sys.argv[1]; tout = len(sys.argv) > 2; R = '/home/claude/assistant-maman'; D = f'/home/claude/resultats/essai-{n}'
if not os.path.isdir(D):
    subprocess.run(['git', '-C', R, 'fetch', '-q', '--depth=1', 'origin', f'audit-resultats-{n}'], check=True); os.makedirs(D)
    a = subprocess.run(['git', '-C', R, 'archive', 'FETCH_HEAD'], capture_output=True, check=True).stdout; subprocess.run(['tar', '-x', '-C', D], input=a, check=True)
avant = {}
for f in sorted(glob.glob('/home/claude/resultats/essai-*/sortie-*/resultats-*.json')):
    k = int(f.split('/')[4].split('-')[1])
    if k < 16:
        for x in json.load(open(f)): avant.setdefault(x['id'], []).append((k, x['statut']))
for f in sorted(glob.glob(D + '/sortie-*/resultats-*.json')):
    r = json.load(open(f)); print('\n###', os.path.basename(f)[10:-5], {s: sum(x['statut'] == s for x in r) for s in ('OK', 'BUG', 'NON TESTE')})
    for x in r:
        if tout or x['statut'] in ('BUG', 'NON TESTE', 'ATTENTION') or any(k in f for k in ('logo', 'dessin')):
            p = avant.get(x['id'], []); d = ('avant : ' + ','.join(f'{s}({k})' for k, s in p[-3:])) if p else 'nouveau'
            print(' ', x['statut'], x['id'], '|', x['titre'][:90], '|', x['preuve'][:380], '|', d)
