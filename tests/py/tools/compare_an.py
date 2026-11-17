import json,sys,time,re
import os; sys.path.insert(0,os.path.abspath(os.path.join(os.path.dirname(__file__),'..','..','..')))
from solar_epc import analysis as A
g=json.load(open(sys.argv[1]))
SKIP=('combo','deflCombo','umaxAt','node')
maxrel=[0.0]
def close(a,b,tol=1e-4,path=''):
    if isinstance(b,dict):
        bad=[]
        for k in b:
            if k not in a: bad.append(path+'.'+k+' missing'); continue
            if k in SKIP: continue
            bad+=close(a[k],b[k],tol,path+'.'+k)
        return bad
    if isinstance(b,list):
        if len(a)!=len(b): return [path+' len %d vs %d'%(len(a),len(b))]
        bad=[]
        for i,(x,y) in enumerate(zip(a,b)): bad+=close(x,y,tol,path+'[%d]'%i)
        return bad
    if b is None: return [] if a is None else [path+' %r vs None'%a]
    if isinstance(b,(bool,str)): return [] if a==b else [path+' %r vs %r'%(a,b)]
    maxrel[0]=max(maxrel[0],abs(a-b)/max(1,abs(b)))
    return [] if abs(a-b)<=tol*max(1,abs(b)) else [path+' %r vs %r'%(a,b)]
allbad=0
for n,o in enumerate(g):
    d=o['def']; t=time.time()
    r=A.analyse(d['S'],0,d['W'],d['I'])
    dt=time.time()-t
    if not r.get('ok'): print(n,'ERROR',r); allbad+=1; continue
    strip=lambda L:[re.sub(r' \(.*\)$','',x) if 'utilisation' in x and '>' in x else x for x in L]
    mine={'state':r['state'],'fails':strip(r['fails']),'warn':r['warn'],'nNodes':r['nNodes'],'nMembers':r['nMembers'],
     'segs':[{k:s[k] for k in o['segs'][0]} for s in r['segs']],
     'reacts':[{k:x[k] for k in ('node','uplift','comp','shear','Hx','Hy','moment','anchorUtil')} for x in r['reacts']],
     'sway':r['sway'],'umax':r['umax'],'umaxAt':r['umaxAt'],'p2':r['p2'],
     'rows':[{k:x[k] for k in ('desc','part','len','qty','kind')} for x in A.piece_rows(r)],
     'dispULS':r['cres'][A.ULS[0]['name']]['disp'][:6],'fcd':A.fcd(250,90,0.34)}
    o['fails']=strip(o['fails'])
    bad=close(mine,{k:o[k] for k in mine})
    print(n,'OK' if not bad else 'MISMATCH %d'%len(bad),'%.1fs'%dt)
    for b in bad[:8]: print('   ',b)
    allbad+=bool(bad)
print('ALL MATCH' if not allbad else 'DIFFS')

print('max relative diff %.2e'%maxrel[0])
