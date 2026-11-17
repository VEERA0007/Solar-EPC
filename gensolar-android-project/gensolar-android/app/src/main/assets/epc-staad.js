/* EPC STAAD export: runs in the Python backend (solar_epc/staad.py). Same window.EPCStaad API as before. */
(function(){
  "use strict";
  var R=(typeof window!=="undefined"&&window.EPCRemote)||require("./epc-remote.js");
  window.EPCStaad=R.make('EPCStaad',[{n:'build',pick:[{arg:0,keys:['c','P','ULS','SLS']}]}]);
  if(typeof module!=='undefined')module.exports=window.EPCStaad;
})();
