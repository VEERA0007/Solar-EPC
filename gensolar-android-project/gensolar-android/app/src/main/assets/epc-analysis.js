/* EPC Analysis engine (frame builder, IS 800 checks, P-delta, anchors): runs in the Python backend (solar_epc/analysis.py). Same window.EPCAnalysisEngine API as before. */
(function(){
  "use strict";
  var R=(typeof window!=="undefined"&&window.EPCRemote)||require("./epc-remote.js");
  window.EPCAnalysisEngine=R.make('EPCAnalysisEngine',['geometry','build','analyse','fcd','section',{n:'pieceRows',pick:[{arg:0,keys:['pieces']}]}],true);
  if(typeof module!=='undefined')module.exports=window.EPCAnalysisEngine;
})();
