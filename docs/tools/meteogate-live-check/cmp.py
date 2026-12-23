import json,sys
e=json.load(open(sys.argv[1]+'.json')); a={x['name']:x for x in json.load(open(sys.argv[2]+'.app.json'))}
S={2:'YELLOW',3:'ORANGE',4:'RED'}; ok=bad=0; tot=0
for p in e['places']:
    want={x['id']:S.get(x['level'],x['level']) for x in p['alerts'] if x['level']>1 and x['msgType']!='Cancel'}
    # a message that another message at the place names as replaced
    named={i.split(',')[1] for x in p['alerts'] for i in (x['refs'] or '').split() if ',' in i}
    want={k:v for k,v in want.items() if k not in named}
    g=a[p['name']]; tot+=len(want)
    if g.get('failure'): print(p['name'],'FAILURE',g['failure'],'want',len(want)); bad+=1; continue
    got={x['id']:x['sev'] for x in g['alerts'] if x['type']!='Cancel'}
    if got==want: ok+=1
    else: bad+=1; print(p['name'],round(p['lat'],4),round(p['lon'],4),'missing',{k:v for k,v in want.items() if got.get(k)!=v},'extra',{k:v for k,v in got.items() if want.get(k)!=v})
print('places equal',ok,'different',bad,'warnings expected',tot)
