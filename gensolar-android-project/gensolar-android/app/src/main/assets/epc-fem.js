/* EPC 3D frame solver: runs in the Python backend (solar_epc/fem.py). Same window.EPCFem API as before. */
(function(){
  "use strict";
  var R=(typeof window!=="undefined"&&window.EPCRemote)||require("./epc-remote.js");
  window.EPCFem=R.make('EPCFem',['solve','combine','stations','rhs','chs','axes','solveSecond'],true);
  if(typeof module!=='undefined')module.exports=window.EPCFem;
})();
