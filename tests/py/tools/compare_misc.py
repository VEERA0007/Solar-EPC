import json,sys,math,re
import os; sys.path.insert(0,os.path.abspath(os.path.join(os.path.dirname(__file__),'..','..','..')))
from solar_epc import wind as W, shadow as SH, auto as AU, livewind as LW, place as PL, staad as ST, analysis as AN, fem
g=json.load(open(sys.argv[1]))
def norm(x):
    return float('nan') if x=='__NaN__' else x
maxrel=[0.0]
def close(a,b,tol=1e-9,path=''):
    b=norm(b)
    if isinstance(b,dict):
        bad=[]
        for k in b:
            if not isinstance(a,dict) or k not in a:
                if b[k] is None: continue
                bad.append(path+'.'+k+' missing'); continue
            bad+=close(a[k],b[k],tol,path+'.'+k)
        return bad
    if isinstance(b,list):
        if not isinstance(a,(list,tuple)) or len(a)!=len(b): return [path+' len mismatch']
        bad=[]
        for i,(x,y) in enumerate(zip(a,b)): bad+=close(x,y,tol,path+'[%d]'%i)
        return bad
    if b is None: return [] if a is None else [path+' %r vs None'%a]
    if isinstance(b,(bool,str)): return [] if a==b else [path+' %r vs %r'%(a,b)]
    if isinstance(b,float) and math.isnan(b): return [] if (isinstance(a,float) and math.isnan(a)) else [path+' %r vs NaN'%a]
    if isinstance(a,float) and math.isnan(a): return [path+' NaN vs %r'%b]
    r=abs(a-b)/max(1,abs(b)); maxrel[0]=max(maxrel[0],r)
    return [] if r<=tol else [path+' %r vs %r'%(a,b)]
res={}
def rep(name,bad):
    res[name]=bad; print(('OK  ' if not bad else 'DIFF')+' '+name, '' if not bad else '(%d) '%len(bad)+'; '.join(bad[:5]))
d=math.pi/180
# wind
w=g['wind']; q={'dead':0.15,'live':0.75}; sec={'b':100,'h':50,'t':2.5}; ls=W.load_sets(q,15*d,0.9,1.4)
rep('wind.pressure',close(W.wind_pressure({'Vb':44,'k1':1,'k2':1.0,'k3':1,'k4':1,'Kd':0.9,'Ka':0.9,'Kc':0.9}),w['press']))
rep('wind.loadsets',close(ls,w['ls']))
rep('wind.member RHS',close(W.member_check(sec,250,2.0,1.1,ls,180,True),w['mc']))
rep('wind.member CHS',close(W.member_check({'b':76,'t':3.2,'circ':True},250,3,1.1,ls,180,False),w['mc2']))
rep('wind.member thin',close(W.member_check({'b':60,'h':40,'t':1.2},250,2.0,1.1,ls,180,True),w['mc3']))
rep('wind.member invalid',close(W.member_check({'b':10,'h':10,'t':6},250,2,1,ls,180),w['bad']))
rep('wind.anchors uplift',close(W.anchors(q,15*d,1.4,1.5,3.0,4,40,30),w['an']))
rep('wind.anchors none',close(W.anchors(q,15*d,0.05,1.5,3.0,4,40,30),w['an2']))
rep('wind.sections',close({'rhs':W.rhs_props(100,50,2.5),'chs':W.chs_props(76,3.2)},{'rhs':w['rhs'],'chs':w['chs']}))
# shadow
s=g['shadow']; cd=SH.critical_day
rep('shadow',close({'dec':SH.declination(100),'sp':[SH.sun_pos(17.385,cd(17.385),9),SH.sun_pos(17.385,172,15.5),SH.sun_pos(-33.9,cd(-33.9),11)],
  'rp':SH.row_pitch(17.385,cd(17.385),9,15,2.3,15,180),'rp2':SH.row_pitch(17.385,cd(17.385),9,15,2.3,15,170),
  'obs':SH.obstacle_reach(17.385,cd(17.385),9,15,3),'doy':SH.day_of_year(11,21)},s))
# auto
a=g['auto']
osm={'elements':[{'type':'way','id':1,'tags':{'height':'12 m'},'geometry':[{'lat':17.3850,'lon':78.4867},{'lat':17.3850,'lon':78.4871},{'lat':17.3853,'lon':78.4871},{'lat':17.3853,'lon':78.4867},{'lat':17.3850,'lon':78.4867}]},
 {'type':'way','id':2,'tags':{'building:levels':'3'},'geometry':[{'lat':17.3860,'lon':78.4880},{'lat':17.3860,'lon':78.4885},{'lat':17.3864,'lon':78.4885},{'lat':17.3860,'lon':78.4880}]}]}
fp=AU.footprint(osm,17.38515,78.4869)
mine={'ws':[AU.wind_speed(17.385,78.4867),AU.wind_speed(25,60),AU.wind_speed(13,80)],
 'k2':[AU.k2(8,2),AU.k2(15,3),AU.k2(45,1),AU.k2(60,2),AU.k2(10,9),AU.k2(25,'4')],
 'bolt':[AU.bolt('M16','8.8'),AU.bolt('M99','8.8')],'tilt':[AU.tilt_for(17.4),AU.tilt_for(5),AU.tilt_for(40),AU.tilt_for(-20.5)],
 'blocks':[AU.blocks(10,540,2,1000),AU.blocks(60,540,2,1000),AU.blocks(0,540,2,1000),AU.blocks(33,545,3,800,10)],
 'fp':fp,'inset':AU.inset(fp['poly'],1.5),'inset2':AU.inset(fp['poly'],500),'us':AU.usable_sqft(100,40,1)}
a=dict(a); 
rep('auto',close(mine,a))
# livewind
t=[];gu=[];dr=[]
for y in range(1998,2023):
    for dd in range(366):
        if dd==365 and y%4: continue
        t.append('%d-%02d-01'%(y,1+(dd//31)%12))
        v=15+10*abs(math.fmod(math.sin(y*12.9898+dd*78.233),1))
        gu.append(v+(15 if (y%7==0 and dd==10) else 0)); dr.append((dd*37+y*11)%360)
l=g['live']; la=LW.analyse({'time':t,'wind_gusts_10m_max':gu,'wind_direction_10m_dominant':dr})
mine={'a':la,'cmp':[LW.compare(la,44),LW.compare(la,10),LW.compare(la,0)],'bad':LW.analyse({'time':t[:400],'wind_gusts_10m_max':gu[:400]}),'gum':LW.gumbel([30,32,35,31,29,38,33,36,34],50)['T50']}
rep('livewind',close(mine,l,1e-7))
# place
p=g['place']; poly=[[0,0],[30,0],[30,12],[18,12],[18,20],[0,20]]; obs=[[[5,5],[7,5],[7,7],[5,7]]]
fr=PL.frame_of(17.385,78.4867,20)
mine={'fit':PL.fit(poly,obs,{'w':1.134,'d':2.2,'gap':0.02,'pitch':3.1,'setback':0.5,'clear':0.4}),
 'fit2':PL.fit(poly,[],{'w':2.278,'d':1.134,'gap':0.02,'pitch':1.9,'setback':0,'clear':0,'shade':[[[10,2],[14,2],[14,6],[10,6]]]}),
 'inpoly':[PL.in_poly([1,1],poly),PL.in_poly([25,18],poly)],'dsr':PL.dist_seg_rect([0,0],[3,3],{'s0':1,'s1':2,'t0':5,'t1':6}),
 'frame':[fr['to']([17.3851,78.4869]),fr['back'](12,7)]}
rep('place',close(mine,p,1e-9))
print('   modules placed:',len(mine['fit']),len(mine['fit2']))
# staad
S={'blocks':[{'name':'t','rows':2,'perRow':6,'low':1000}],'module':{'len':2278,'wid':1134,'orient':'portrait'},'tilt':15,'gap':20,'rafterOvh':75,'purlinOvh':75,'frameSpacing':2000,'colSpacingH':1500,'colInset':100}
c=AN.geometry(S,0); mk=lambda a,b,t:fem.rhs(a/1000,b/1000,t/1000)
P={'pur':mk(60,40,2),'raf':mk(100,50,2.5),'col':mk(80,80,3),'brc':mk(40,40,2),'tie':mk(40,40,2),'fixed':False,'tieFrac':.6,'brcFrac':.5,'s':1.1,'dead':.15,'live':.75,'wd':.9,'wu':1.2,'wx':.45}
sp=g['staad']
x0=ST.build({'c':c,'P':P,'ULS':AN.ULS,'SLS':AN.SLS},'Block 1: test/hyd')
x1=ST.build({'c':c,'P':dict(P,fixed=True),'ULS':AN.ULS,'SLS':AN.SLS},None)
for nm,mine_,ref in (('staad pinned',x0,sp['fixed0']),('staad fixed',x1,sp['fixed1'])):
    if mine_==ref: print('OK   '+nm+' (%d lines identical)'%len(ref.splitlines())); res[nm]=[]
    else:
        ml,rl=mine_.splitlines(),ref.splitlines(); bad=[i for i,(x,y) in enumerate(zip(ml,rl)) if x!=y]
        print('DIFF',nm,len(ml),len(rl),bad[:3]); 
        for i in bad[:3]: print('   py:',ml[i],'\n   js:',rl[i])
        res[nm]=['x']
rep('geometry',close(c,g['geom']))
print('max rel diff %.2e'%maxrel[0]); print('ALL OK' if not any(res.values()) else 'SOME DIFFS')
