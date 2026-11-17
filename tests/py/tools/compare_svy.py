import json,sys,math,time
import os; sys.path.insert(0,os.path.abspath(os.path.join(os.path.dirname(__file__),'..','..','..')))
from solar_epc import survey as SV, shading as SH, struct3d as S3, bom as B, sheet as SHT, fem as F, analysis as E
g=json.load(open(sys.argv[1])); o=g['out']; inp=g['inp']
def nz(x): return float('nan') if x=='__NaN__' else x
maxrel=[0.0]
def close(a,b,tol=1e-9,path=''):
    b=nz(b)
    if isinstance(b,dict):
        bad=[]
        for k,v in b.items():
            if not isinstance(a,dict) or k not in a:
                if v is None: continue
                bad.append(path+'.'+k+' missing'); continue
            bad+=close(a[k],v,tol,path+'.'+k)
        return bad
    if isinstance(b,list):
        if not isinstance(a,(list,tuple)) or len(a)!=len(b): return [path+' len %s vs %d'%(len(a) if hasattr(a,'__len__') else '?',len(b))]
        bad=[]
        for i,(x,y) in enumerate(zip(a,b)): bad+=close(x,y,tol,path+'[%d]'%i)
        return bad
    if b is None: return [] if a is None else [path+' %r vs None'%a]
    if isinstance(b,(bool,str)): return [] if a==b else [path+' %r vs %r'%(a,b)]
    if isinstance(b,float) and math.isnan(b): return [] if (isinstance(a,float) and math.isnan(a)) else [path+' %r vs NaN'%a]
    if isinstance(a,float) and math.isnan(a): return [path+' NaN vs %r'%b]
    if a is None: return [path+' None vs %r'%b]
    r=abs(a-b)/max(1,abs(b)); maxrel[0]=max(maxrel[0],r)
    return [] if r<=tol else [path+' %r vs %r'%(a,b)]
res={}
def rep(name,bad):
    res[name]=bad; print(('OK  ' if not bad else 'DIFF')+' '+name+('' if not bad else ' (%d) '%len(bad)+'; '.join(bad[:4])))
r=SV.calc(inp)
rep('survey.calc',close(r,o['calc']))
rep('survey.calc missing',close(SV.calc(dict(inp,top='x',rows=9)),o['bad']))
rep('survey.layoutBlocks',close(SV.layout_blocks(r,600),o['lb']))
ps=SV.plan_shade(r,inp,{'m':12,'d':21,'h':10.5})
rep('survey.planShade',close(ps,o['ps']))
rep('survey.planShade night',close(SV.plan_shade(r,inp,{'m':6,'d':21,'h':5}),o['psNight']))
rep('survey.planShade bad',close(SV.plan_shade(r,inp,{'m':2,'d':30,'h':10}),o['psBad']))
rep('survey.helpers',close({'stamp':SV.stamp_text({'m':12,'d':21,'h':13.25}),'hull':SV.hull([[0,0],[2,0],[1,1],[2,2],[0,2],[1,.5]]),
  'sh':SV.shadow_hull([[0,0],[1,0],[1,1],[0,1]],3,[{'alt':30,'az':150},{'alt':45,'az':180}],0),
  'conv':[SV.convex_overlap([[0,0],[1,0],[1,1],[0,1]],[[1,0],[2,0],[2,1],[1,1]]),SV.convex_overlap([[0,0],[2,0],[2,2],[0,2]],[[1,1],[3,1],[3,3],[1,3]])],
  'gt':SV.group_tables([[0,0],[1.154,0],[2.308,0],[5,0],[0,3],[1.154,3]],1.134,0.02)},{k:o[k] for k in('stamp','hull','sh','conv','gt')}))
iso=SV.iso_model(r,inp,ps,30,35,None)
rep('survey.isoModel',close({'nf':len(iso['faces']),'f0':iso['faces'][0],'last':iso['faces'][-1],'nl':len(iso['lines']),'l0':iso['lines'][0]},o['iso']))
t=time.time(); sm=SH.analyse(r,inp,{'step':2}); dt=time.time()-t
rep('shading.analyse',close(sm,o['shade'],1e-9)); print('   python %.2fs (JS %d ms)'%(dt,g['out']['shadeMs']))
ft=SH.factor_table(r,inp,{'azStep':30,'hStep':15})
rep('shading.factorTable',close(ft,o['ft']))
rep('shading.csv',close({'h':'\n'.join(SH.csv_hourly(sm).split('\n')[:40]),'f':SH.csv_factor(ft,17.4)},{'h':o['csvH'],'f':o['csvF']}))
rep('shading.dae',close({'d':SH.dae_scene(r,'My site 1')},{'d':o['dae']}))
sec=lambda b,h,t:F.rhs(b/1000,h/1000,t/1000); chs=lambda d,t:F.chs(d/1000,t/1000)
cfg={'S':{'frameSpacing':2000,'colSpacingH':2000,'colInset':300,'rafterOvh':75,'purlinOvh':75},'sec':{'pur':sec(60,40,2),'raf':sec(100,50,2.5),'col':chs(76.1,3.2),'brc':sec(40,40,2)},'labels':g['cfgLab'],'fixed':False,'tieFrac':.6,'brcFrac':.5}
s3=S3.members(r,inp,cfg)
rep('struct3d.members',close(s3,o['s3']))
rep('struct3d missing',close(S3.members(r,inp,{'S':{'frameSpacing':-1},'sec':{}}),o['s3bad']))
S=g['S'];W=g['W'];I=g['I']
runs=[E.analyse(S,0,W,I),E.analyse(S,1,W,I)]
bom=B.build(S,runs,{'rev':'R1','name':'Test Site','mat':'HDGI','plate':{'w':150,'d':150,'t':5},'stock':6000})
bomNo=B.build(S,runs,{'rev':'','name':'x, "y"','plate':{'w':float('nan'),'d':150,'t':5},'stock':0})
bo=o['bom']
rep('bom.build',close(bom,bo['b']))
rep('bom.csv',close({'c1':B.csv_of(bom),'c2':B.csv_of(bomNo),'t2':bomNo['title']},{'c1':bo['csv'],'c2':bo['csv2'],'t2':bo['title2']}))
rep('bom.helpers',close({'kg':[B.kg_per_m(F.rhs(.1,.1,.002)),B.kg_per_m(F.chs(.0761,.0032))],'kwp':[B.kwp_text(39975),B.kwp_text(615000),B.kwp_text(100)],'txt':[B.sec_text(F.rhs(.04,.06,.002)),B.sec_text(F.chs(.0761,.0032))]},{k:bo[k] for k in('kg','kwp','txt')}))
sh=o['sheet']
rep('sheet',close({'ss':[SHT.set_scale([0,0],[300,400],10),SHT.set_scale([0,0],[2,1],10),SHT.set_scale([0,0],[30,0],0)],'tm':SHT.to_m([100,250],20,600),'tp':SHT.to_px([5,10],20,600),
  'rect':[SHT.rect([10,10],[110,210],20,600),SHT.rect([10,10],[11,11],20,600)],'circ':[SHT.circle([100,100],[140,100],20,600),SHT.circle([1,1],[1.2,1],20,600)]},sh))
print('max rel diff %.2e'%maxrel[0]); print('ALL OK' if not any(res.values()) else 'SOME DIFFS')
