global.window={};
const A='__REPO__/gensolar-android-project/gensolar-android/app/src/main/assets/';
['epc-fem.js','epc-thin.js','epc-analysis.js'].forEach(f=>require(A+f));
const E=window.EPCAnalysisEngine;
const cases=[];
function mk(over){
  const S=Object.assign({blocks:[{name:'t',rows:2,perRow:9,low:1000}],module:{len:2278,wid:1134,orient:'portrait'},tilt:15,gap:20,rafterOvh:75,purlinOvh:75,frameSpacing:2000,colSpacingH:1500,colInset:100},over.S||{});
  const W=Object.assign({v:{fy:250,nPur:2,pType:'RHS',pb:60,ph:40,pt:2,rType:'RHS',rb:100,rh:50,rt:2.5,lim:180,nb:2,tcap:30,vcap:25},L:{tilt:S.tilt},s:1.1,q:{dead:0.15,live:0.75},wd:0.9,wu:1.2,wx:0.45},over.W||{});
  const I=Object.assign({K:1,bclass:'b',swayLim:150,nst:8,base:'Pinned',tieFrac:0.6,brcFrac:0.5,colType:'RHS',colB:80,colH:80,colT:3,brcType:'RHS',brcB:40,brcH:40,brcT:2},over.I||{});
  return {S,W,I};
}
const defs=[mk({}),mk({I:{base:'Fixed'}}),mk({S:{blocks:[{name:'b',rows:3,perRow:6,low:600}],tilt:10},W:{wu:2.4,wx:0.9}}),
 mk({W:{v:{fy:250,nPur:2,pType:'RHS',pb:60,ph:40,pt:1.2,rType:'RHS',rb:100,rh:50,rt:1.2,lim:180,nb:2,tcap:30,vcap:25}},I:{colT:1.6,colB:60,colH:60}}),
 mk({I:{colType:'CHS',colB:76,colT:3.2,brcType:'CHS',brcB:33.7,brcT:2.6}})];
const out=[];
defs.forEach(d=>{
  const r=E.analyse(d.S,0,d.W,d.I);
  if(!r.ok){out.push({def:d,error:r.error});return}
  const rows=E.pieceRows(r).map(o=>({desc:o.desc,part:o.part,len:o.len,qty:o.qty,kind:o.kind}));
  out.push({def:d,state:r.state,fails:r.fails,warn:r.warn,nNodes:r.nNodes,nMembers:r.nMembers,
   segs:r.segs.map(s=>({id:s.id,util:s.util,shearUtil:s.shearUtil,slUtil:s.slUtil,defl:s.defl,deflLimit:s.deflLimit,KLr:s.KLr,Ntd:s.Ntd,Mdy:s.Mdy,Mdz:s.Mdz,Ncd:s.Ncd,worst:s.worst,combo:s.combo,maxN:s.maxN,minN:s.minN,maxMy:s.maxMy,maxMz:s.maxMz,maxV:s.maxV,ok:s.ok,deflCombo:s.deflCombo,reduced:s.reduced,slender:s.slender,L:s.L})),
   reacts:r.reacts.map(x=>({node:x.node,uplift:x.uplift,comp:x.comp,shear:x.shear,Hx:x.Hx,Hy:x.Hy,moment:x.moment,anchorUtil:x.anchorUtil})),
   sway:r.sway,umax:r.umax,umaxAt:r.umaxAt,p2:r.p2,rows,
   dispULS:r.cres[E.ULS[0].name].disp.slice(0,6),fcd:E.fcd(250,90,0.34)});
});
require('fs').writeFileSync(process.argv[2],JSON.stringify(out));
console.log(out.map(o=>o.error||o.state+' '+o.nMembers+' mem, '+o.fails.length+' fails').join('\n'));
