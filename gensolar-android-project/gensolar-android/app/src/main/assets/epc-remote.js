/* EPC remote engines: the engineering calculations run in the Python backend (solar_epc, `python -m solar_epc.server`).
   Each epc-*.js engine keeps its old window.EPCxxx API and forwards every call here, so the screens did not change.
   Calls are synchronous (the screens call the engines inline). In a browser that is a synchronous XMLHttpRequest;
   under node (the tests) it is curl. Backend address: window.EPC_API, else localStorage gs_epc_api, else the page's own
   origin (the Python server also serves the app), else http://127.0.0.1:8765. In node: the EPC_API environment variable.
   NaN and +-Infinity cross the wire as the strings "__NaN__", "__Infinity__", "__-Infinity__". */
(function(){
  'use strict';
  var root=typeof window!=='undefined'?window:globalThis,NAN='__NaN__',INF='__Infinity__',NINF='__-Infinity__';
  function enc(k,v){return (typeof v==='number'&&!isFinite(v))?(isNaN(v)?NAN:(v>0?INF:NINF)):v}
  function dec(k,v){return v===NAN?NaN:(v===INF?Infinity:(v===NINF?-Infinity:v))}
  function base(){
    if(typeof process!=='undefined'&&process.env&&process.env.EPC_API)return process.env.EPC_API;
    if(root.EPC_API)return root.EPC_API;
    try{var s=root.localStorage&&root.localStorage.getItem('gs_epc_api');if(s)return s}catch(e){}
    if(root.location&&/^https?:$/.test(root.location.protocol))return root.location.origin;
    return 'http://127.0.0.1:8765';
  }
  function unreachable(b,why){return new Error('Solar EPC backend not reachable at '+b+' ('+why+'). Start it with: python -m solar_epc.server')}
  function http(method,path,text){
    var b=base(),u=b+path;
    if(typeof XMLHttpRequest!=='undefined'){
      var x=new XMLHttpRequest();
      try{x.open(method,u,false);if(text!==undefined)x.setRequestHeader('Content-Type','text/plain');x.send(text===undefined?null:text)}catch(e){throw unreachable(b,e.message||e)}
      if(!x.status)throw unreachable(b,'no response');
      return x.responseText;
    }
    var cp=require('child_process'),args=['-sS','-X',method,u];
    if(text!==undefined)args.push('--data-binary','@-');
    try{return cp.execFileSync('curl',args,{input:text===undefined?undefined:text,maxBuffer:1<<30,encoding:'utf8'})}
    catch(e){throw unreachable(b,String(e.message).split('\n')[0])}
  }
  function parse(t,what){var j;try{j=JSON.parse(t,dec)}catch(e){throw new Error('Solar EPC backend returned an unreadable answer for '+what)}
    if(j&&j.error)throw new Error(j.error);return j}
  function call(engine,fn,args){
    var j=parse(http('POST','/api/call',JSON.stringify({engine:engine,fn:fn,args:args},enc)),engine+'.'+fn);
    return j.result;
  }
  function callAsync(engine,fn,args){
    if(typeof fetch!=='function')return new Promise(function(res,rej){setTimeout(function(){try{res(call(engine,fn,args))}catch(e){rej(e)}},0)});
    return fetch(base()+'/api/call',{method:'POST',headers:{'Content-Type':'text/plain'},body:JSON.stringify({engine:engine,fn:fn,args:args},enc)})
      .then(function(r){return r.text()}).then(function(t){return parse(t,engine+'.'+fn).result});
  }
  function constants(engine){return parse(http('GET','/api/constants/'+engine),engine+' constants')}
  /* trim an argument to the keys the backend needs (analysis results are large) */
  function trim(x,p){
    if(!x)return x;
    function one(o){var r={};p.keys.forEach(function(k){if(o[k]!==undefined)r[k]=o[k]});return r}
    return p.each?x.map(one):one(x);
  }
  /* fns: names, or {n:name, drop:[argument indexes not sent], pick:[{arg,keys,each}]} */
  function make(engine,fns,withConstants){
    var o={};
    fns.forEach(function(f){
      var name=typeof f==='string'?f:f.n,drop=f.drop||null,pick=f.pick||null;
      o[name]=function(){
        var a=Array.prototype.slice.call(arguments);
        if(pick)pick.forEach(function(p){a[p.arg]=trim(a[p.arg],p)});
        if(drop)a=a.filter(function(_,i){return drop.indexOf(i)<0});
        return call(engine,name,a);
      };
    });
    if(withConstants){var c=constants(engine);Object.keys(c).forEach(function(k){o[k]=c[k]})}
    return o;
  }
  var api={make:make,call:call,callAsync:callAsync,constants:constants,base:base};
  root.EPCRemote=api;
  if(typeof module!=='undefined')module.exports=api;
})();
