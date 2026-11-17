global.window={};global.document={readyState:'complete',addEventListener(){},getElementById(){return null},querySelector(){return null}};
const A='__REPO__/gensolar-android-project/gensolar-android/app/src/main/assets/';
['epc-fem.js','epc-thin.js','epc-analysis.js','epc-map.js','epc-place.js','epc-shadow.js','epc-survey.js','epc-shading.js','epc-struct3d.js','epc-bom.js','epc-sheet.js'].forEach(f=>{try{require(A+f)}catch(e){if(!/epc-map/.test(f))console.log('load',f,e.message)}});
const SV=window.EPCSurvey,SH=window.EPCShading,ST=window.EPCStruct3D,F=window.EPCFem,E=window.EPCAnalysisEngine,B=window.EPCBom.calc,SHT=window.EPCSheet;
const inp={top:20,lat:17.4,az:180,tilt:15,mod:{l:2.278,w:1.134,wp:615,port:true},gapMm:20,rows:2,lowMm:600,sb:0.5,cl:0.5,rg:0,window:[9,15],shade:{mode:'crit'},
  parts:[{name:'Main',x:0,y:0,w:16,d:20,kind:'table',level:0},{name:'Pent roof',x:2,y:2,w:8,d:6,kind:'table',level:3},{name:'Shed',x:20,y:0,w:8,d:6,kind:'flush',dir:'down',slope:12}],
  obs:[{name:'Penthouse',shape:'rect',x:2,y:2,w:8,d:6,h:3,base:0},{name:'Tank',shape:'round',x:12,y:12,w:2,h:4,base:1}]};
const res=SV.calc(inp);
const out={calc:res,bad:SV.calc(Object.assign({},inp,{top:'x',rows:9})),
 lb:SV.layoutBlocks(res,600),
 ps:SV.planShade(res,inp,{m:12,d:21,h:10.5}),psNight:SV.planShade(res,inp,{m:6,d:21,h:5}),psBad:SV.planShade(res,inp,{m:2,d:30,h:10}),
 stamp:SV.stampText({m:12,d:21,h:13.25}),
 hull:SV.hull([[0,0],[2,0],[1,1],[2,2],[0,2],[1,.5]]),
 sh:SV.shadowHull([[0,0],[1,0],[1,1],[0,1]],3,[{alt:30,az:150},{alt:45,az:180}],0),
 conv:[SV.convexOverlap([[0,0],[1,0],[1,1],[0,1]],[[1,0],[2,0],[2,1],[1,1]]),SV.convexOverlap([[0,0],[2,0],[2,2],[0,2]],[[1,1],[3,1],[3,3],[1,3]])],
 gt:SV.groupTables([[0,0],[1.154,0],[2.308,0],[5,0],[0,3],[1.154,3]],1.134,0.02)};
const iso=SV.isoModel(res,inp,out.ps,30,35,null);out.iso={nf:iso.faces.length,f0:iso.faces[0],last:iso.faces[iso.faces.length-1],nl:iso.lines.length,l0:iso.lines[0]};
// shading
const t0=Date.now();
out.shade=SH.analyse(res,inp,SV,window.EPCShadowEngine,{step:2});
out.shadeMs=Date.now()-t0;
const ft=SH.factorTable(res,inp,SV,{azStep:30,hStep:15});out.ft=ft;
out.csvH=SH.csvHourly(out.shade).split('\n').slice(0,40).join('\n');out.csvF=SH.csvFactor(ft,17.4);
out.dae=SH.daeScene(res,SV,'My site 1');
// struct3d
const sec=(b,h,t)=>F.rhs(b/1000,h/1000,t/1000),chs=(d,t)=>F.chs(d/1000,t/1000);
const cfg={S:{frameSpacing:2000,colSpacingH:2000,colInset:300,rafterOvh:75,purlinOvh:75},sec:{pur:sec(60,40,2),raf:sec(100,50,2.5),col:chs(76.1,3.2),brc:sec(40,40,2)},labels:{pur:'60x40x2',raf:'100x50x2.5',col:'76.1x3.2',brc:'40x40x2'},fixed:false,tieFrac:.6,brcFrac:.5};
out.s3=ST.members(res,inp,cfg);out.s3bad=ST.members(res,inp,{S:{frameSpacing:-1},sec:{}});
// BOM
const S={blocks:[{name:'Block A',rows:2,perRow:6,low:1000},{name:'Block B',rows:3,perRow:4,low:800}],module:{len:2278,wid:1134,orient:'portrait',wp:'615'},tilt:15,gap:20,rafterOvh:75,purlinOvh:75,frameSpacing:2000,colSpacingH:1500,colInset:100,walk:{on:'1',len:'9500'}};
const W={v:{fy:250,nPur:2,pType:'RHS',pb:60,ph:40,pt:2,rType:'RHS',rb:100,rh:50,rt:2.5,lim:180,nb:2,tcap:30,vcap:25},L:{tilt:15},s:1.1,q:{dead:0.15,live:0.75},wd:0.9,wu:1.2,wx:0.45};
const I={K:1,bclass:'b',swayLim:150,nst:8,base:'Pinned',tieFrac:0.6,brcFrac:0.5,colType:'CHS',colB:76.1,colT:3.2,brcType:'RHS',brcB:40,brcH:40,brcT:2};
const runs=[E.analyse(S,0,W,I),E.analyse(S,1,W,I)];
const bom=B.build(S,runs,{rev:'R1',name:'Test Site',mat:'HDGI',plate:{w:150,d:150,t:5},stock:6000});
const bomNo=B.build(S,runs,{rev:'',name:'x, "y"',plate:{w:NaN,d:150,t:5},stock:0});
out.bom={b:bom,csv:B.csvOf(bom),csv2:B.csvOf(bomNo),title2:bomNo.title,kg:[B.kgPerM(F.rhs(.1,.1,.002)),B.kgPerM(F.chs(.0761,.0032))],kwp:[B.kwpText(39975),B.kwpText(615000),B.kwpText(100)],txt:[B.secText(F.rhs(.04,.06,.002)),B.secText(F.chs(.0761,.0032))]};
out.sheet={ss:[SHT.setScale([0,0],[300,400],10),SHT.setScale([0,0],[2,1],10),SHT.setScale([0,0],[30,0],0)],tm:SHT.toM([100,250],20,600),tp:SHT.toPx([5,10],20,600),
 rect:[SHT.rect([10,10],[110,210],20,600),SHT.rect([10,10],[11,11],20,600)],circ:[SHT.circle([100,100],[140,100],20,600),SHT.circle([1,1],[1.2,1],20,600)]};
require('fs').writeFileSync(process.argv[2],JSON.stringify({inp,cfgLab:cfg.labels,out,S,W,I},(k,v)=>typeof v==='number'&&!isFinite(v)?'__NaN__':(v instanceof Float64Array?Array.from(v):v)));
console.log('state',res.state,'modules',res.modules,'tables',res.tables.length,'shade ms',out.shadeMs);
process.exit(0);
