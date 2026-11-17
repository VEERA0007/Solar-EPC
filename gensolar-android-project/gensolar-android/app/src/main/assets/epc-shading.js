/* EPC near-shading ray casting: runs in the Python backend (solar_epc/shading.py). Same window.EPCShading API as before; the Survey and Shadow engine arguments the old signatures took are not needed and are not sent. */
(function(){
  "use strict";
  var R=(typeof window!=="undefined"&&window.EPCRemote)||require("./epc-remote.js");
  var o=R.make('EPCShading',[{n:'scene',drop:[1]},'makeModule','sunVec','dni','hitsPrism','hitsModule','shadedFraction','sunStep',{n:'analyse',drop:[2,3]},{n:'factorTable',drop:[2]},'csvHourly','csvFactor',{n:'daeScene',drop:[1]}],true);
  o.analyseAsync=function(res,inp,SV,SE,opts,onProgress){
    return R.callAsync('EPCShading','analyse',[res,inp,opts||{}]).then(function(r){if(onProgress)onProgress(1);return r});
  };
  window.EPCShading=o;
  if(typeof module!=='undefined')module.exports=window.EPCShading;
})();
