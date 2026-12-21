# Independent matcher (shares nothing with the app): which recorded warnings cover each place. Run from this folder.
import json,glob,os
def inside(x,y,g):
    P=g['coordinates'] if g['type']=='MultiPolygon' else [g['coordinates']]
    def ring(r):
        c=False
        for a,b in zip(r,r[1:]+r[:1]):
            if (a[1]>y)!=(b[1]>y) and x<(b[0]-a[0])*(y-a[1])/(b[1]-a[1])+a[0]: c=not c
        return c
    return any(ring(p[0]) and not any(ring(h) for h in p[1:]) for p in P)
L=lambda c,u:json.load(open(c+'_'+u.split('?')[0].split('/')[-1]))
P={'GR':[('Mytilene',39.11,26.5547),('Thessaloniki',40.6401,22.9444)],'NO':[('Honningsvag',70.9821,25.9704),('Oslo',59.9139,10.7522)],'FR':[('Annecy',45.8992,6.1294),('Paris',48.8566,2.3522)]}
out={}
for c,pl in P.items():
    F=[f for p in sorted(glob.glob(c+'_page*.json')) for f in json.load(open(p))['features']]
    for n,la,lo in pl:
        hit={};bbox=set()
        for f in F:
            p=f['properties']
            if p.get('supersededAt') or not inside(lo,la,f['geometry']): continue
            bbox.add(p['alertId']); url={x['rel']:x['href'] for x in f['links']}
            g=L(c,url['geometry'])['geometry'] if p['geometryType']=='bbox' else f['geometry']
            if inside(lo,la,g): hit[p['alertId']]=L(c,url['json'])
        out[f'{c}/{n}']=sorted([j['identifier'],[q['value'] for q in j['info'][0]['parameter'] if q['valueName']=='awareness_level'][0],[(i['language'],i['event']) for i in j['info']],j['info'][0]['expires']] for j in hit.values())
        print(c,n,'bbox alerts',len(bbox),'exact',len(hit)); [print('   ',x) for x in out[f'{c}/{n}']]
json.dump(out,open('expected.json','w'),ensure_ascii=False,indent=1)
