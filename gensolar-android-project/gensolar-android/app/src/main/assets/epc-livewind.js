/* EPC live wind check: statistics run in the Python backend (solar_epc/livewind.py); the Open-Meteo download stays in the page. Same window.EPCLiveWind API as before. */
(function(){
  "use strict";
  var R=(typeof window!=="undefined"&&window.EPCRemote)||require("./epc-remote.js");
  var o=R.make('EPCLiveWind',['analyse','sectors','compare']);
  o.gumbel=function(maxima,T){var g=R.call('EPCLiveWind','gumbel',[maxima,T]);if(!g)return null;g.level=function(t){return g.mu-g.beta*Math.log(-Math.log(1-1/t))};return g};
  o.fetchData=function(lat,lon,fx){
    var f=fx||window.fetch,y1=new Date().getFullYear()-1,y0=y1-24;
    var u='https://archive-api.open-meteo.com/v1/archive?latitude='+lat.toFixed(4)+'&longitude='+lon.toFixed(4)+'&start_date='+y0+'-01-01&end_date='+y1+'-12-31&daily=wind_gusts_10m_max,wind_speed_10m_max,wind_direction_10m_dominant&wind_speed_unit=ms&timezone=auto';
    return f(u).then(function(r){if(!r.ok)throw new Error('HTTP '+r.status);return r.json()}).then(function(j){if(j&&j.error)throw new Error(j.reason||'service error');return o.analyse(j.daily)});
  };
  window.EPCLiveWind=o;
  if(typeof module!=='undefined')module.exports=window.EPCLiveWind;
})();
