# Step 0. Exposes the web page's internals to the export scripts: writes sea.html to the working directory
import pathlib; web=pathlib.Path(__file__).resolve().parents[2]/"web/coastal-raymarcher.html"
s=open(web).read()
a="(async () => {\n  if (!gl)"
assert s.count(a)==1
s=s.replace(a,"""window.T={use(...a){return use(...a)},tri,noise_(){return noise},HAZE,sunDir,sunCol,sunRefr,primeSky(i){if(!i){bakeSun();sunDirty=false;sunSharp=false}if(!sunSharp&&sharpenSky())sunSharp=true},opt,cam,aim,view,still,setSun,paint,render,TIERS,governor,HOME,touches,tilt,sheet,rockAt,gl,get low(){return low},get hist(){return hist},get frameNo(){return frameNo},set clock(v){clock=v},get clock(){return clock},get scaleNow(){return scaleNow},get capNow(){return capNow},set capNow(v){capNow=v},manual(){manual=true},get caustics(){return caustics},get waveA(){return waveA},get skyMap(){return skyMap}}; let manual=false;
"""+a)
s=s.replace("requestAnimationFrame(frame); setTimeout(() => load","window.T.ready=true; if(!manual)requestAnimationFrame(frame); setTimeout(() => load")
open('sea.html','w').write(s)
