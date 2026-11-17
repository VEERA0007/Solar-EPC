/* EPC Design (guided): the engineer enters the major details; this page fills the rest, labelled "auto", and sizes the members.
   Engine part (EPCAuto) runs in the Python backend and is unit tested. Everything it fills is an ESTIMATE until the engineer confirms it:
   the wind speed comes from a short city table, the roof outline from OpenStreetMap, the coefficients are defaults to be confirmed. */
(function(){
  'use strict';
  /* The engine (wind speed table, K2, bolts, member ladders, block split, roof outline and inset) runs in the Python backend (solar_epc/auto.py). */
  var R=window.EPCRemote||require('./epc-remote.js');
  window.EPCAuto=R.make('EPCAuto',['windSpeed','k2','bolt','tiltFor','blocks','footprint','inset','usableSqft'],true);
  if(typeof module!=='undefined')module.exports=window.EPCAuto;
})();

/* ================= UI: Design tab ================= */
(function(){
  'use strict';
  if(typeof document==='undefined')return;
  var A=window.EPCAuto,KEY='gs_epc_design_v1',ADV='gs_epc_adv_v1';
  function $(id){return document.getElementById(id)}
  function esc(s){return String(s).replace(/[&<>"]/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]})}
  function lsGet(k){try{return localStorage.getItem(k)}catch(e){return null}}
  function lsSet(k,v){try{localStorage.setItem(k,v)}catch(e){}}
  function fire(e){e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))}
  function setv(sel,val){
    var e=typeof sel==='string'?document.querySelector(sel):sel;if(!e)return false;
    if(e.type==='checkbox')e.checked=!!val;
    else{if(e.tagName==='SELECT'){var ok=false;for(var i=0;i<e.options.length;i++)if(e.options[i].value===String(val)||e.options[i].text===String(val))ok=true;if(!ok){var o=document.createElement('option');o.textContent=String(val);o.value=String(val);e.appendChild(o)}}e.value=String(val)}
    fire(e);return true;
  }
  function num(id){var e=$(id),x=e?parseFloat(e.value):NaN;return isFinite(x)?x:NaN}
  function kgm(sec){return sec.A*7850}                                         /* steel 7850 kg/m3, A in m2 */
  function secLabel(t,a){return t==='RHS'?'RHS '+a[0]+' x '+a[1]+' x '+a[2]:'CHS '+a[0]+' x '+a[1]}

  /* ---------- fields ---------- */
  var IN=[
   ['name','Project / customer','text','',''],['place','Place or address (to find the pin)','text','',''],
   ['lat','Latitude','number','','17.385'],['lon','Longitude','number','','78.4867'],
   ['kw','Target capacity (kWp)','number','','21.26'],['wp','Module rating (Wp)','number','','550'],
   ['ml','Module length (mm)','number','','2278'],['mw','Module width (mm)','number','','1134'],['mkg','Module weight (kg)','number','','27.5'],
   ['roofType','Roof type','sel',['RCC roof','Metal shed roof'],''],['h','Building height to roof (m)','number','','12'],
   ['roofSqft','Usable roof area (sq ft)','number','',''],
   ['vbIn','Basic wind speed Vb (m/s), optional: your confirmed IS 875-3 value','number','','']
  ];
  var st={vals:{},res:null,busy:false};
  function load(){try{st.vals=JSON.parse(lsGet(KEY))||{}}catch(e){st.vals={}}}
  function save(){IN.forEach(function(f){var e=$('epcd_'+f[0]);if(e)st.vals[f[0]]=e.value});lsSet(KEY,JSON.stringify(st.vals))}
  function say(m,bad){var e=$('epcd_msg');if(e){e.textContent=m;e.style.color=bad?'var(--danger,#b3261e)':''}}

  /* ---------- places and roof outline (network, optional) ---------- */
  function findPlace(){
    var q=($('epcd_place').value||'').trim();if(!q)return;say('Searching…');
    fetch('https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=in&q='+encodeURIComponent(q),{headers:{Accept:'application/json'}})
     .then(function(r){if(!r.ok)throw new Error('HTTP '+r.status);return r.json()})
     .then(function(j){if(!j||!j.length){say('No place found. Type the latitude and longitude instead.',true);return}
       $('epcd_lat').value=(+j[0].lat).toFixed(6);$('epcd_lon').value=(+j[0].lon).toFixed(6);save();say('Found. Check the pin, then get the roof outline.')})
     .catch(function(){say('Could not search (offline?). Type the latitude and longitude.',true)});
  }
  function getRoof(){
    var lat=num('epcd_lat'),lon=num('epcd_lon');if(!isFinite(lat)||!isFinite(lon)){say('Enter the latitude and longitude first.',true);return}
    say('Reading the building outline from OpenStreetMap…');
    var q='[out:json][timeout:20];way(around:40,'+lat+','+lon+')["building"];out geom tags;';
    fetch('https://overpass-api.de/api/interpreter',{method:'POST',body:'data='+encodeURIComponent(q),headers:{'Content-Type':'application/x-www-form-urlencoded'}})
     .then(function(r){if(!r.ok)throw new Error('HTTP '+r.status);return r.json()})
     .then(function(j){var b=A.footprint(j,lat,lon);
       if(!b){say('No building outline found at this pin. Type the usable roof area from your survey.',true);return}
       var u=A.usableSqft(b.area,b.perimeter,1),ins=A.inset(b.poly,1),drawn=false;
       if(ins){u=ins.area*10.7639104167;if(window.EPCMap&&window.EPCMap.setAreas){var nm=$('epcd_name').value.trim();if(nm)setv('#engSite',nm);window.EPCMap.setAreas([ins.poly],{lat:lat,lon:lon});drawn=true}}
       $('epcd_roofSqft').value=Math.round(u);if(isFinite(b.height)&&!$('epcd_h').value)$('epcd_h').value=b.height.toFixed(1);save();
       say('Building outline found ('+Math.round(b.area)+' m² footprint'+(b.inside?'':', '+Math.round(b.dist)+' m from the pin')+'; usable area = footprint less a 1 m edge strip'+(drawn?'; the outline is drawn on the Site map as the plant area':'')+(isFinite(b.height)?'; height '+b.height.toFixed(1)+' m from map tags':'')+'). ESTIMATE: confirm on site.')})
     .catch(function(){say('Could not read the map (offline?). Type the usable roof area from your survey.',true)});
  }


  /* ---------- live wind cross-check (epc-livewind.js) ---------- */
  function liveWind(){
    var o=$('epcd_live'),lat=parseFloat($('epcd_lat').value),lon=parseFloat($('epcd_lon').value);
    if(!o)return;
    if(!(lat>=6&&lat<=37.5&&lon>=68&&lon<=98)){o.innerHTML='<div class="meta" style="color:var(--danger,#b3261e)">Enter the latitude and longitude first (or use Find place).</div>';return}
    if(!window.EPCLiveWind){o.textContent='Live wind module not loaded.';return}
    o.innerHTML='<div class="meta">Reading 25 years of daily wind gusts for this latitude and longitude…</div>';
    var vbIn=parseFloat($('epcd_vbIn').value),W=isFinite(vbIn)&&vbIn>0?{vb:vbIn,note:'entered by you'}:A.windSpeed(lat,lon);
    window.EPCLiveWind.fetchData(lat,lon).then(function(a){
      if(a.state!=='ok'){o.innerHTML='<div class="meta" style="color:var(--danger,#b3261e)">'+esc(a.msg)+'</div>';return}
      var d=a.dirs,mx=Math.max.apply(null,a.annual.map(function(x){return x[1]}));
      var bars=a.annual.map(function(x){return '<div title="'+x[0]+': '+x[1].toFixed(1)+' m/s" style="flex:1;min-width:3px;background:#0a6b4f;height:'+Math.max(2,Math.round(x[1]/mx*60))+'px"></div>'}).join('');
      var dir=d?'Strongest '+d.n+' days came mostly from the <b>'+d.top+'</b> ('+d.names.map(function(n,i){return n+' '+d.counts[i]}).join(', ')+').':'';
      o.innerHTML='<div class="panel" style="margin-top:10px"><b>Live wind check at '+lat.toFixed(4)+'°N, '+lon.toFixed(4)+'°E</b><div class="meta" style="margin:4px 0">Open-Meteo archive (ERA5 reanalysis), '+a.from+' to '+a.to+' ('+a.years+' complete years), gusts at 10 m.</div>'+
        '<div style="display:flex;gap:2px;align-items:flex-end;height:64px" role="img" aria-label="Highest daily gust in each year">'+bars+'</div>'+
        '<table style="font-size:13px;margin-top:6px"><tbody><tr><td>Highest gust in the record</td><td align="right"><b>'+a.maxObserved.toFixed(1)+' m/s</b> ('+esc(a.maxDate)+')</td></tr><tr><td>Average yearly maximum</td><td align="right">'+a.meanAnnualMax.toFixed(1)+' m/s</td></tr><tr><td>Estimated 50-year gust</td><td align="right"><b>'+a.gust50.toFixed(1)+' m/s</b></td></tr><tr><td>Basic wind speed in use</td><td align="right">'+W.vb+' m/s ('+(isFinite(vbIn)&&vbIn>0?'entered by you':'city table, estimate')+')</td></tr></tbody></table>'+
        '<p style="font-size:12.5px;margin:6px 0">'+dir+'</p><p style="font-size:12.5px;margin:6px 0">'+esc(window.EPCLiveWind.compare(a,W.vb))+'</p>'+
        '<p class="meta">Cross-check only. The model averages over about 9 km, so it reads lower than a real 3-second gust, and it is not IS 875 (Part 3) Vb. Nothing here is written into the design: type your confirmed Vb in the optional field above.</p></div>';
    }).catch(function(e){o.innerHTML='<div class="meta" style="color:var(--danger,#b3261e)">Could not read the wind service ('+esc(String(e.message||e))+'). Check the network and try again; the design is not affected.</div>'});
  }

  /* ---------- fill and size ---------- */
  function wait(ms){return new Promise(function(r){setTimeout(r,ms)})}
  function collect(){
    var v={};IN.forEach(function(f){var e=$('epcd_'+f[0]);v[f[0]]=f[2]==='number'?parseFloat(e.value):e.value});
    var miss=[];
    if(!v.name||!v.name.trim())miss.push('project name');
    if(!(v.lat>=6&&v.lat<=37.5))miss.push('latitude (inside India)');
    if(!(v.lon>=68&&v.lon<=98))miss.push('longitude (inside India)');
    if(!(v.kw>0))miss.push('target capacity');if(!(v.wp>=100))miss.push('module rating');
    if(!(v.ml>=500&&v.mw>=500))miss.push('module length and width');if(!(v.mkg>0))miss.push('module weight');
    if(v.vbIn!==undefined&&isFinite(v.vbIn)&&!(v.vbIn>=20&&v.vbIn<=60))miss.push('basic wind speed between 20 and 60 m/s (or leave it empty)');
    if(!(v.h>0))miss.push('building height');if(!(v.roofSqft>0))miss.push('usable roof area (type it or use the map button)');
    return {v:v,miss:miss};
  }
  function fillPlan(v){
    var rc=v.roofType==='RCC roof',W=isFinite(v.vbIn)&&v.vbIn>0?{vb:v.vbIn,city:'entered',km:null,entered:true,note:'Entered by you.'}:A.windSpeed(v.lat,v.lon),tilt=A.tiltFor(v.lat),terrain='2',k=A.k2(v.h+1,+terrain),warn=[];
    if(!isFinite(k))warn.push('Building height is above 50 m: k2 is outside the table. Not filled.');
    var low=rc?600:500,bl=A.blocks(v.kw,v.wp,2,low,14),gap=20,fsp=Math.round(2*(v.mw+gap)/10)*10,
        rp=2*(v.ml+gap)*Math.cos(tilt*Math.PI/180),csp=Math.max(1500,Math.min(3000,Math.round(rp/2/10)*10));
    var need=v.kw*80;if(v.roofSqft<need)warn.push('Usable roof area ('+Math.round(v.roofSqft)+' sq ft) is below the planning need of about '+Math.round(need)+' sq ft for '+v.kw+' kWp. Reduce the capacity or confirm the area.');
    return {W:W,tilt:tilt,terrain:terrain,k2:k,blocks:bl,gap:gap,fsp:fsp,csp:csp,low:low,warn:warn,rc:rc};
  }
  function applyCommon(v,p){
    /* Site */
    setv('#engSite',v.name);setv('#engLat',v.lat);setv('#engLon',v.lon);setv('#engCapacity',v.kw);setv('#engPanelW',v.wp);
    setv('#engRoof',Math.round(v.roofSqft));setv('#engTilt',p.tilt);setv('#engAzimuth',180);setv('#engMount',p.rc?'RCC rooftop':'Metal sheet rooftop');
    /* Auto Design module (metres) */
    setv('#epca_wp',v.wp);setv('#epca_module_l',(v.ml/1000).toFixed(3));setv('#epca_module_w',(v.mw/1000).toFixed(3));setv('#epca_orientation','portrait');
    /* Layout */
    var sv=function(k,x){setv('[data-k="'+k+'"]',x)};
    sv('module.wp',v.wp);sv('module.len',v.ml);sv('module.wid',v.mw);sv('module.orient','portrait');sv('gap',p.gap);sv('tilt',p.tilt);
    sv('frameSpacing',p.fsp);sv('colSpacingH',p.csp);sv('colInset',300);sv('rafterOvh',100);sv('purlinOvh',100);
    if(window.EPCLayout){var er=window.EPCLayout.setBlocks(p.blocks.list);if(er)throw new Error(er)}
    /* Wind */
    var w=function(k,x){setv('#epcw_'+k,x)};
    w('h',v.h);w('parapet',1);w('terrain',p.terrain);w('roofType',p.rc?'RCC roof':'Metal shed roof');
    w('Vb',p.W.vb);w('k1',1);w('k2',isFinite(p.k2)?p.k2:'');w('k3',1);w('k4',1);w('Kd',0.9);w('Ka',1);w('Kc',1);
    w('cUpF',1);w('cUpE',1.5);w('cDn',0.8);w('cLong',0.3);
    w('modKg',v.mkg);w('strKn',0.1);w('llKn',0.5);w('nPur',2);w('fy',250);w('lim',180);
    /* Analysis */
    var a=function(k,x){setv('#epca2_'+k,x)};
    a('base','Pinned');a('K',1);a('bclass','b');a('brcFrac',0.75);a('tieFrac',0.6);a('swayLim',150);
  }
  function applyLevel(L,bo){
    var P=A.LAD,pu=P.pur[L],ra=P.raf[L],co=P.col[L],br=P.brc[L],bt=A.bolt(bo[0],'4.6');
    var w=function(k,x){setv('#epcw_'+k,x)},a=function(k,x){setv('#epca2_'+k,x)};
    w('pType','RHS');w('pb',pu[0]);w('ph',pu[1]);w('pt',pu[2]);w('rType','RHS');w('rb',ra[0]);w('rh',ra[1]);w('rt',ra[2]);
    w('nb',bo[1]);w('tcap',bt.tcap.toFixed(1));w('vcap',bt.vcap.toFixed(1));
    a('colType','CHS');a('colB',co[0]);a('colT',co[1]);a('colH','');a('brcType','CHS');a('brcB',br[0]);a('brcT',br[1]);a('brcH','');
    return {pur:pu,raf:ra,col:co,brc:br,bolt:bo};
  }
  function setLayoutPipes(sel){
    var F=window.EPCFem,mk=function(k,type,a){var s=type==='RHS'?F.rhs(a[0]/1000,a[1]/1000,a[2]/1000):F.chs(a[0]/1000,a[1]/1000);
      setv('[data-k="pipes.'+k+'.label"]',secLabel(type,a));setv('[data-k="pipes.'+k+'.kg"]',kgm(s).toFixed(2))};
    mk('pur','RHS',sel.pur);mk('raf','RHS',sel.raf);mk('col','CHS',sel.col);mk('brc','CHS',sel.brc);
  }
  function runChecks(){
    var W=window.EPCWind.recalc();
    if(!W||W.state==='missing')return {state:'missing',missing:(W&&W.missing)||['Wind inputs']};
    var A2=window.EPCAnalysis.recalc();return A2;
  }
  function solve(){
    if(st.busy)return;var c=collect();save();
    if(c.miss.length){say('Still needed: '+c.miss.join(', ')+'.',true);return}
    st.busy=true;var v=c.v,p=fillPlan(v),prevSurvey=$('epcw_survey')?$('epcw_survey').checked:false;
    var btn=$('epcd_go');btn.disabled=true;say('Filling the details…');
    var trial=[];
    Promise.resolve().then(function(){applyCommon(v,p);setv('#epcw_survey',true);return wait(300)}).then(function(){
      var nL=A.LAD.pur.length,big=A.BOLTS[A.BOLTS.length-1],n=0,total=nL+A.BOLTS.length;
      function tryOne(L,bo){
        n++;var sel=applyLevel(L,bo);say('Sizing members: trial '+n+' (section level '+(L+1)+' of '+nL+', '+bo[1]+' x '+bo[0]+' bolts)…');
        return wait(30).then(function(){
          var r;try{r=runChecks()}catch(e){r={state:'error',text:e.message}}
          if(r.state==='missing')throw new Error('Inputs missing: '+(r.missing||[]).slice(0,3).join('; '));
          return {sel:sel,r:r,L:L,ok:r.state==='pass'};
        });
      }
      /* phase 1: lightest section level that passes with the strongest bolts; phase 2: lightest bolts that still pass at that level */
      function phase1(L){if(L>=nL)return Promise.resolve(null);return tryOne(L,big).then(function(x){return x.ok?x:phase1(L+1)})}
      function phase2(L,k){if(k>=A.BOLTS.length-1)return tryOne(L,big);return tryOne(L,A.BOLTS[k]).then(function(x){return x.ok?x:phase2(L,k+1)})}
      return phase1(0).then(function(x){if(!x)return {fail:true};return phase2(x.L,0)}).then(function(x){trial.length=n;return x});
    }).then(function(x){
      var fin=x;
      if(x.fail){var L=A.LAD.pur.length-1;fin={sel:applyLevel(L,A.BOLTS[A.BOLTS.length-1]),r:runChecks(),L:L,failed:true}}
      setLayoutPipes(fin.sel);
      setv('#epcw_survey',prevSurvey);
      st.res={p:p,v:v,fin:fin,trials:trial.length};
      st.busy=false;btn.disabled=false;say('');renderResult();
      try{if(window.EPCWind&&window.EPCWind.refreshLocks)window.EPCWind.refreshLocks();if(window.EPCSync&&window.EPCSync.refresh)window.EPCSync.refresh()}catch(e){}
    }).catch(function(e){st.busy=false;btn.disabled=false;setv('#epcw_survey',prevSurvey);say('Could not finish: '+e.message,true)});
  }
  function tag(s){return '<span class="meta" style="border:1px solid var(--line,#8884);border-radius:8px;padding:0 6px;margin-left:6px;font-size:11px">'+s+'</span>'}
  function renderResult(){
    var o=$('epcd_out');if(!o||!st.res)return;var r=st.res,p=r.p,f=r.fin,pass=!f.failed&&f.r.state==='pass',s=f.sel;
    var rows=[['Array tilt / azimuth',p.tilt+'° / 180° (south)','auto'],
      ['Modules / blocks',p.blocks.modules+' modules ('+p.blocks.list.map(function(b){return b.rows+'×'+b.perRow}).join(', ')+') = '+(p.blocks.modules*r.v.wp/1000).toFixed(2)+' kWp','auto'],
      ['Basic wind speed Vb',p.W.vb+' m/s. '+p.W.note+(p.W.entered?'':' Published summaries of the Appendix A table disagree for some cities, so type your confirmed value in the optional Vb field.'),p.W.entered?'entered by you':'estimate: confirm'],
      ['Terrain / k2 / other factors','Category '+p.terrain+', k2 '+(isFinite(p.k2)?p.k2.toFixed(2):'–')+', k1 1, k3 1, k4 1, Kd 0.9, Ka 1, Kc 1','estimate: confirm'],
      ['Pressure coefficients','uplift 1.0 field / 1.5 edge, down 0.8, along the rows 0.3 (default values, not from a code table)','estimate: confirm'],
      ['Purlin / rafter',secLabel('RHS',s.pur)+' / '+secLabel('RHS',s.raf),'auto-sized'],
      ['Column / brace and tie',secLabel('CHS',s.col)+' / '+secLabel('CHS',s.brc)+'; pinned bases','auto-sized'],
      ['Anchor bolts',s.bolt[1]+' × '+s.bolt[0]+' grade 4.6 per column (tension '+A.bolt(s.bolt[0],'4.6').tcap.toFixed(1)+' kN, shear '+A.bolt(s.bolt[0],'4.6').vcap.toFixed(1)+' kN design)','auto-sized']];
    var h='<div class="epca-warnings" style="margin-top:10px;border-color:'+(pass?'var(--ok,#1a7f4b)':'var(--danger,#b3261e)')+'"><b>'+(pass?'ESTIMATED DESIGN PASSES the preliminary checks':'NO STANDARD SECTION PASSES')+'</b> — '+(pass?'the lightest set on the section ladder that passes all IS 800 combinations ('+r.trials+' trial'+(r.trials>1?'s':'')+'). Not approved.':'the heaviest ladder set is filled in. Reduce the capacity, lower the tilt, or take it to a structural engineer.')+'</div>';
    h+='<table style="width:100%;font-size:13px;margin-top:8px"><tbody>'+rows.map(function(x){return '<tr><td style="padding:3px 6px 3px 0;vertical-align:top"><b>'+esc(x[0])+'</b></td><td style="padding:3px 0">'+esc(x[1])+tag(x[2])+'</td></tr>'}).join('')+'</tbody></table>';
    if(p.warn.length)h+='<div class="epca-warnings" style="margin-top:8px"><b>Check:</b> '+p.warn.map(esc).join(' ')+'</div>';
    var conf=lsGet('gs_epc_design_conf_'+(r.v.name||''))==='1';
    h+='<label style="display:flex;gap:8px;align-items:flex-start;margin:12px 0"><input type="checkbox" id="epcd_conf"'+(conf?' checked':'')+'><span>I confirm the roof measurements, wind speed, terrain and coefficients above for this site (this unlocks Analysis, Drawings, BOM and Documents). A structural engineer must still verify and sign off.</span></label>';
    h+='<div class="meta">Everything above is already filled in the detail tabs (use Review details to change any value). Changing a detail there overrides the auto value.</div>';
    o.innerHTML=h;
    $('epcd_conf').onchange=function(){lsSet('gs_epc_design_conf_'+(r.v.name||''),this.checked?'1':'0');setv('#epcw_survey',this.checked)};
    if(conf)setv('#epcw_survey',true);
  }

  /* ---------- mount ---------- */
  function mount(){
    var tabs=$('epc_tabs'),host=$('epc_p-site');if(!tabs||!host||$('epc_p-design'))return false;
    var adv=lsGet(ADV)==='1';
    var sec=document.createElement('section');sec.id='epc_p-design';sec.setAttribute('aria-label','EPC guided design');
    var h='<div class="panel"><h2>Design from the major details</h2><p class="lede">Enter the details below. Everything else (wind data, loads, member sizes, bolts, layout) is filled in and labelled, then checked. Estimates stay preliminary until you confirm them.</p><div style="display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:10px">';
    IN.forEach(function(f){
      if(f[2]==='sel')h+='<div class="field"><label for="epcd_'+f[0]+'">'+f[1]+'</label><select id="epcd_'+f[0]+'">'+f[3].map(function(o){return '<option>'+o+'</option>'}).join('')+'</select></div>';
      else h+='<div class="field"><label for="epcd_'+f[0]+'">'+f[1]+'</label><input id="epcd_'+f[0]+'" type="'+f[2]+'"'+(f[2]==='number'?' step="any" min="0"':'')+(f[4]?' placeholder="e.g. '+f[4]+'"':'')+'></div>'});
    h+='</div><div style="display:flex;gap:8px;flex-wrap:wrap;margin-top:10px"><button class="btn" type="button" id="epcd_find">Find place</button><button class="btn" type="button" id="epcd_roof">Get roof outline from map</button><button class="btn" type="button" id="epcd_live_go">Check wind with live data</button><button class="btn" type="button" id="epcd_drw">Upload / trace the roof drawing</button><button class="btn primary" type="button" id="epcd_go">Auto-design</button></div><div class="meta" id="epcd_msg" aria-live="polite" style="margin-top:8px"></div><div id="epcd_live" aria-live="polite"></div><div id="epcd_out" aria-live="polite"></div></div>';
    sec.innerHTML=h;host.parentNode.insertBefore(sec,host);
    var b=document.createElement('button');b.className='tab';b.setAttribute('role','tab');b.setAttribute('data-t','design');b.textContent='Design';tabs.insertBefore(b,tabs.firstChild);
    var DETAIL=['site','survey','autodesign','layout','wind','analysis','elec'];
    DETAIL.forEach(function(k){var t=tabs.querySelector('[data-t="'+k+'"]');if(t)t.classList.add('adv')});
    var tg=document.createElement('button');tg.className='tab';tg.type='button';tg.id='epcd_adv';tg.setAttribute('aria-pressed','false');tabs.appendChild(tg);
    var sty=document.createElement('style');sty.textContent='#epc_tabs.guided .tab.adv{display:none}#epc_tabs #epcd_adv{margin-left:auto;font-size:12px}';document.head.appendChild(sty);
    function mode(on){tabs.classList.toggle('guided',!on);tg.textContent=on?'Back to guided':'Review details ▾';lsSet(ADV,on?'1':'0')}
    tg.addEventListener('click',function(e){e.stopPropagation();var on=lsGet(ADV)!=='1';mode(on);if(!on){var cur=tabs.querySelector('.tab[aria-selected="true"]');if(cur&&cur.classList.contains('adv'))b.click()}});
    mode(adv);
    /* show the Design page: the layout code only knows its own pages, so hide/show ours around its handler */
    function showDesign(on){sec.hidden=!on}
    tabs.addEventListener('click',function(e){var t=e.target.getAttribute&&e.target.getAttribute('data-t');if(t===null||t===undefined||t==='')return;showDesign(t==='design');if(t==='design'){tabs.querySelectorAll('.tab').forEach(function(x){x.setAttribute('aria-selected',x===b?'true':'false')});['site','survey','layout','wind','analysis','draw','elec','bom','docs','autodesign'].forEach(function(k){var s=$('epc_p-'+k);if(s)s.hidden=true})}});
    if(!adv){b.click()}else{sec.hidden=true}
    load();IN.forEach(function(f){var e=$('epcd_'+f[0]);if(e&&st.vals[f[0]]!==undefined)e.value=st.vals[f[0]]});
    sec.addEventListener('input',save);
    $('epcd_find').onclick=findPlace;$('epcd_live_go').onclick=liveWind;$('epcd_roof').onclick=getRoof;$('epcd_go').onclick=solve;
    $('epcd_drw').onclick=function(){mode(true);var s=tabs.querySelector('[data-t="survey"]');if(s)s.click()};
    return true;
  }
  function init(){if(!mount()){setTimeout(init,300);return}}
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',function(){setTimeout(init,400)});else setTimeout(init,400);
  window.EPCDesign={solve:solve,state:function(){return st},setv:setv};
})();
