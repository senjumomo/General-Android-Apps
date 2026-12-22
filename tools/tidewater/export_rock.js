// Step 1. Reads the rock's distance field out of ../../web/coastal-raymarcher.html (made testable by expose.py) into vol.f16
const {chromium}=require('playwright');const fs=require('fs');(async()=>{const b=await chromium.launch();const p=await b.newPage({viewport:{width:64,height:64}});p.on('pageerror',e=>console.log('ERR',e.message));
await p.goto('file://'+process.cwd()+'/sea.html');await p.evaluate(()=>T.manual());await p.waitForFunction(()=>T.ready,null,{timeout:120000});
const [W,H,D]=[384,240,384];await p.evaluate(([W,H])=>{const g=T.gl;const t=g.createTexture();g.bindTexture(g.TEXTURE_2D,t);g.texStorage2D(g.TEXTURE_2D,1,g.RGBA32F,W,H);window.F=g.createFramebuffer();g.bindFramebuffer(g.FRAMEBUFFER,F);g.framebufferTexture2D(g.FRAMEBUFFER,g.COLOR_ATTACHMENT0,g.TEXTURE_2D,t,0);console.log(g.checkFramebufferStatus(g.FRAMEBUFFER))},[W,H]);
const f=fs.openSync('vol.f16','w');const t0=Date.now();
for(let z=0;z<D;z+=16){const s=await p.evaluate(([W,H,D,z])=>{const g=T.gl,n=W*H,o=new Int16Array(n*16),a=new Float32Array(n*4);for(let k=0;k<16;k++){const P=T.use('rock',{uNoise:T.noise_()});g.bindFramebuffer(g.FRAMEBUFFER,F);g.viewport(0,0,W,H);P.u.uZ((z+k+.5)/D);T.tri();g.readPixels(0,0,W,H,g.RGBA,g.FLOAT,a);for(let i=0;i<n;i++)o[k*n+i]=Math.max(-32000,Math.min(32000,a[i*4]*8000))}
const u=new Uint8Array(o.buffer);let r='';for(let i=0;i<u.length;i+=32768)r+=String.fromCharCode.apply(null,u.subarray(i,i+32768));return btoa(r)},[W,H,D,z]);fs.writeSync(f,Buffer.from(s,'base64'))}
console.log('s',(Date.now()-t0)/1000);await b.close()})()
