/* EPC thin-wall section properties: runs in the Python backend (solar_epc/thin.py). Same window.EPCThin API as before. */
(function(){
  "use strict";
  var R=(typeof window!=="undefined"&&window.EPCRemote)||require("./epc-remote.js");
  window.EPCThin=R.make('EPCThin',['rect','rho','ks','lam']);
  if(typeof module!=='undefined')module.exports=window.EPCThin;
})();
