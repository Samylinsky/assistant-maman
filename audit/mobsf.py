import sys, json, gzip, subprocess, urllib.request, urllib.parse
K = sys.argv[1]; U = 'http://localhost:8000/api/v1/'
def api(x, **d): return json.load(urllib.request.urlopen(urllib.request.Request(U + x, urllib.parse.urlencode(d).encode(), {'Authorization': K}), timeout=1500))
for f in sys.argv[2:]:
    n = f.split('/')[-1][:-4]; h = json.loads(subprocess.run(['curl', '-s', '-F', f'file=@{f};type=application/octet-stream', U + 'upload', '-H', f'Authorization:{K}'], capture_output=True, text=True).stdout)['hash']
    api('scan', hash=h); r = api('report_json', hash=h); s = api('scorecard', hash=h)
    gzip.open(f'sortie/mobsf-{n}.json.gz', 'wt').write(json.dumps(r)); json.dump(s, open(f'sortie/mobsf-{n}-note.json', 'w'), ensure_ascii=False, indent=1)
    print(n, 'note', s.get('security_score'), {k: len(s.get(k, [])) for k in ('high', 'warning', 'info', 'secure', 'hotspot')})
