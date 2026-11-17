const A='__REPO__/gensolar-android-project/gensolar-android/app/src/main/assets/';
// DOM stub so engine+UI files load in node
const stub=()=>new Proxy(function(){},{get:(t,k)=>k===Symbol.toPrimitive?()=>'':(k==='length'?0:stub()),apply:()=>stub(),set:()=>true});
global.window=global; global.document=stub(); global.localStorage={getItem:()=>null,setItem(){},removeItem(){}};
global.navigator={userAgent:'node'}; global.addEventListener=()=>{}; global.requestAnimationFrame=()=>0;
const loadErr=[];
['epc-fem.js','epc-thin.js','epc-analysis.js','epc-wind.js','epc-shadow.js','epc-auto.js','epc-livewind.js','epc-staad.js'].forEach(f=>{try{require(A+f)}catch(e){loadErr.push(f+': '+e.message)}});
// EPCMapGeo.radii for place (copied constants)
const A_WGS=6378137,E2=0.00669437999014;
window.EPCMapGeo={radii:function(l){var s=Math.sin(l*Math.PI/180),w=1-E2*s*s;return {M:A_WGS*(1-E2)/Math.pow(w,1.5),N:A_WGS/Math.sqrt(w)}}};
try{require(A+'epc-place.js')}catch(e){loadErr.push('place: '+e.message)}
const out={loadErr};
const W=window.EPCWindEngine,SH=window.EPCShadowEngine,AU=window.EPCAuto,LW=window.EPCLiveWind,PL=window.EPCPlaceEngine,ST=window.EPCStaad;
// wind
const q={dead:0.15,live:0.75},sec={b:100,h:50,t:2.5},ls=W.loadSets(q,15*Math.PI/180,0.9,1.4);
out.wind={press:W.windPressure({Vb:44,k1:1,k2:1.0,k3:1,k4:1,Kd:0.9,Ka:0.9,Kc:0.9}),ls,
 mc:W.memberCheck(sec,250,2.0,1.1,ls,180,true),mc2:W.memberCheck({b:76,t:3.2,circ:true},250,3,1.1,ls,180,false),
 mc3:W.memberCheck({b:60,h:40,t:1.2},250,2.0,1.1,ls,180,true),bad:W.memberCheck({b:10,h:10,t:6},250,2,1,ls,180),
 an:W.anchors(q,15*Math.PI/180,1.4,1.5,3.0,4,40,30),an2:W.anchors(q,15*Math.PI/180,0.05,1.5,3.0,4,40,30),
 rhs:W.rhsProps(100,50,2.5),chs:W.chsProps(76,3.2)};
// shadow
out.shadow={dec:SH.declination(100),sp:[SH.sunPos(17.385,SH.criticalDay(17.385),9),SH.sunPos(17.385,172,15.5),SH.sunPos(-33.9,SH.criticalDay(-33.9),11)],
 rp:SH.rowPitch(17.385,SH.criticalDay(17.385),9,15,2.3,15,180),rp2:SH.rowPitch(17.385,SH.criticalDay(17.385),9,15,2.3,15,170),
 obs:SH.obstacleReach(17.385,SH.criticalDay(17.385),9,15,3),doy:SH.dayOfYear(11,21)};
// auto
const osm={elements:[{type:'way',id:1,tags:{height:'12 m'},geometry:[{lat:17.3850,lon:78.4867},{lat:17.3850,lon:78.4871},{lat:17.3853,lon:78.4871},{lat:17.3853,lon:78.4867},{lat:17.3850,lon:78.4867}]},
 {type:'way',id:2,tags:{'building:levels':'3'},geometry:[{lat:17.3860,lon:78.4880},{lat:17.3860,lon:78.4885},{lat:17.3864,lon:78.4885},{lat:17.3860,lon:78.4880}]}]};
const fp=AU.footprint(osm,17.38515,78.4869);
out.auto={ws:[AU.windSpeed(17.385,78.4867),AU.windSpeed(25,60),AU.windSpeed(13,80)],k2:[AU.k2(8,2),AU.k2(15,3),AU.k2(45,1),AU.k2(60,2),AU.k2(10,9),AU.k2(25,'4')],
 bolt:[AU.bolt('M16','8.8'),AU.bolt('M99','8.8')],tilt:[AU.tiltFor(17.4),AU.tiltFor(5),AU.tiltFor(40),AU.tiltFor(-20.5)],
 blocks:[AU.blocks(10,540,2,1000),AU.blocks(60,540,2,1000),AU.blocks(0,540,2,1000),AU.blocks(33,545,3,800,10)],
 fp,inset:AU.inset(fp.poly,1.5),inset2:AU.inset(fp.poly,500),us:AU.usableSqft(100,40,1)};
// livewind
let t=[],g=[],dr=[];for(let y=1998;y<=2022;y++)for(let d=0;d<366;d++){if(d===365&&y%4)continue;t.push(y+'-'+String(1+Math.floor(d/31)%12).padStart(2,'0')+'-01');const v=15+10*Math.abs(Math.sin(y*12.9898+d*78.233)%1);g.push(v+(y%7===0&&d===10?15:0));dr.push((d*37+y*11)%360)}
const dd={time:t,wind_gusts_10m_max:g,wind_direction_10m_dominant:dr};
const la=LW.analyse(dd);out.live={a:la,cmp:[LW.compare(la,44),LW.compare(la,10),LW.compare(la,0)],bad:LW.analyse({time:t.slice(0,400),wind_gusts_10m_max:g.slice(0,400)}),gum:LW.gumbel([30,32,35,31,29,38,33,36,34],50).T50};
// place
const poly=[[0,0],[30,0],[30,12],[18,12],[18,20],[0,20]],obs=[[[5,5],[7,5],[7,7],[5,7]]];
out.place={fit:PL.fit(poly,obs,{w:1.134,d:2.2,gap:0.02,pitch:3.1,setback:0.5,clear:0.4}),
 fit2:PL.fit(poly,[],{w:2.278,d:1.134,gap:0.02,pitch:1.9,setback:0,clear:0,shade:[[[10,2],[14,2],[14,6],[10,6]]]}),
 inpoly:[PL.inPoly([1,1],poly),PL.inPoly([25,18],poly)],dsr:PL.distSegRect([0,0],[3,3],{s0:1,s1:2,t0:5,t1:6})};
const fr=PL.frameOf(17.385,78.4867,20);out.place.frame=[fr.to([17.3851,78.4869]),fr.back(12,7)];
// staad
const S={blocks:[{name:'t',rows:2,perRow:6,low:1000}],module:{len:2278,wid:1134,orient:'portrait'},tilt:15,gap:20,rafterOvh:75,purlinOvh:75,frameSpacing:2000,colSpacingH:1500,colInset:100};
const E=window.EPCAnalysisEngine,c=E.geometry(S,0);
const mkS=(a,b,tt)=>window.EPCFem.rhs(a/1000,b/1000,tt/1000);
const P={pur:mkS(60,40,2),raf:mkS(100,50,2.5),col:mkS(80,80,3),brc:mkS(40,40,2),tie:mkS(40,40,2),fixed:false,tieFrac:.6,brcFrac:.5,s:1.1,dead:.15,live:.75,wd:.9,wu:1.2,wx:.45};
out.staad={fixed0:ST.build({c,P,ULS:E.ULS,SLS:E.SLS},'Block 1: test/hyd'),fixed1:ST.build({c,P:Object.assign({},P,{fixed:true}),ULS:E.ULS,SLS:E.SLS},null)};
out.geom=c;
require('fs').writeFileSync(process.argv[2],JSON.stringify(out,(k,v)=>typeof v==='number'&&!isFinite(v)?'__NaN__':v));
console.log(loadErr.join('\n')||'loaded ok');
process.exit(0);
