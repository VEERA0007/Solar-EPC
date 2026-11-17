global.window={};
const A=require('node:path').resolve('__REPO__/gensolar-android-project/gensolar-android/app/src/main/assets')+'/';
['epc-fem.js','epc-thin.js','epc-analysis.js'].forEach(f=>require(A+f));
const F=window.EPCFem,T=window.EPCThin;
const sec=(b,h,t)=>F.rhs(b/1000,h/1000,t/1000);
// portal frame with UDL, nodal loads, selfweight-free, plus a second-order run
const model={nodes:[[0,0,0],[0,0,3],[4,0,3],[4,0,0],[2,0,3.5]],
 members:[{a:0,b:1,type:'beam',sec:sec(80,80,3)},{a:1,b:2,type:'beam',sec:sec(100,50,2.5)},{a:2,b:3,type:'beam',sec:sec(80,80,3)},{a:1,b:4,type:'beam',sec:sec(40,40,2)},{a:4,b:2,type:'beam',sec:sec(40,40,2),roll:0}],
 supports:{0:[1,1,1,1,1,1],3:[1,1,1,0,0,0]},
 cases:{DL:{udl:{1:[0,0,-0.8]},selfweight:true},WL:{nodal:{1:[2,0,0,0,0,0]},udl:{0:[0.3,0,0]}}}};
const r=F.solve(model);if(r.error){console.log(r.error);process.exit(2)}
const out={thin:[T.rect(100,50,1.2,250),T.rect(60,60,1.5,350),T.rect(40,100,3,250)],
 disp:r.cases.DL.disp,react:r.cases.WL.reactions,end:r.cases.WL.end.map(e=>e.f),
 comb:F.combine(r,{DL:1.5,WL:1.5}).end.map(e=>e.f),
 st:F.stations(r,F.combine(r,{DL:1.5,WL:1.5}),1,4,model.members[1].sec)};
const m2={nodes:model.nodes,members:model.members,supports:model.supports,cases:{DL:{udl:{1:[0,0,-1.5]}},WL:model.cases.WL}};
const s2=F.solveSecond(m2,{DL:1.2,WL:1.2});if(s2.error){console.log(s2.error);process.exit(3)}
out.second={iters:s2.iters,N:s2.N,disp:s2.cres.disp};
const bad=F.solve({nodes:[[0,0,0],[1,0,0]],members:[{a:0,b:1,type:'truss',sec:sec(40,40,2)}],supports:{0:[1,1,1,0,0,0]},cases:{A:{nodal:{1:[0,0,-1,0,0,0]}}}});
out.err=bad.error;
require('fs').writeFileSync(process.argv[2],JSON.stringify({model,m2,out}));
