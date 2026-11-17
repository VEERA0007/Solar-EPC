/* EPC Survey 3D steel members and schedule: runs in the Python backend (solar_epc/struct3d.py). Same window.EPCStruct3D API as before. */
(function(){
  "use strict";
  var R=(typeof window!=="undefined"&&window.EPCRemote)||require("./epc-remote.js");
  window.EPCStruct3D=R.make('EPCStruct3D',['members'],true);
  if(typeof module!=='undefined')module.exports=window.EPCStruct3D;
})();
