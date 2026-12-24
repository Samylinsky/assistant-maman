import sys, banc, suites, suites2, suites3, suites4, suites5, suites6, suites7, suites8, suites9
from banc import *
S = {k[2:]: v for m in (suites, suites2, suites3, suites4, suites5, suites6, suites7, suites8, suites9) for k, v in vars(m).items() if k.startswith('s_')}
banc.branchement()
for n in sys.argv[1].split('+'):
    print('=' * 20, n, flush=True); essai(S[n])

b = [r for r in banc.R if r['statut'] == 'BUG']; print(f'\nFIN {SUITE} : {len(banc.R)} resultats, {len(b)} BUG')
