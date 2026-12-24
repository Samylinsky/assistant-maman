import os, shutil, filecmp, sys
S, D = '/home/claude/assistant-maman/app', '/home/claude/banc/app'
src = {os.path.relpath(os.path.join(r, f), S) for r, _, fs in os.walk(S) if '/build' not in r for f in fs}
dst = {os.path.relpath(os.path.join(r, f), D) for r, _, fs in os.walk(D) for f in fs}
for f in sorted(dst - src): os.remove(os.path.join(D, f)); print('-', f)
for f in sorted(src):
    a, b = os.path.join(S, f), os.path.join(D, f)
    if not os.path.exists(b) or not filecmp.cmp(a, b, shallow=False): os.makedirs(os.path.dirname(b), exist_ok=True); shutil.copy2(a, b); print('+', f)
