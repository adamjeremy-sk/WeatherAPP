import json,sys
exp=json.load(open(sys.argv[3])); rows=[l.rstrip('\n').split('\t') for l in open(sys.argv[1])]
S={4:'RED',3:'ORANGE',2:'YELLOW',1:'UNKNOWN',0:'UNKNOWN'}
ok=miss=extra=sev=0; need=0; bad=[]; fail=0; lost=0
for e,r in zip(exp,rows):
    assert e['name']==r[0]
    got={} 
    if r[1].startswith('FAILURE'): fail+=1
    elif r[1]: got={a.split('|')[0]:a.split('|')[1:] for a in r[1].split(';') if a.startswith('urn')}
    want={a['id']:a for a in e['expected']}; must={k for k,a in want.items() if not a.get('soon')}
    need+=len(must); m=must-set(got); x=set(got)-set(want); w=[k for k in set(got)&set(want) if got[k][0]!=S[want[k]['sev']]]
    miss+=len(m); extra+=len(x); sev+=len(w)
    if not(m or x or w) : ok+=1
    else: bad.append((e['name'],e['admin1'],'missing',[want[k]['head'] for k in m],'extra',[got[k] for k in x],'severity',w))
    if want and not got: lost+=1
print(f'places {len(exp)} fully right {ok} | alerts that should show {need}, missing {miss} | wrongly shown {extra} | wrong severity {sev} | fetch failures {fail} | places with alerts that show none {lost}')
for b in bad[:int(sys.argv[2]) if len(sys.argv)>2 else 6]: print(' ',b)
