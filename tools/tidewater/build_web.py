# Step 6. Puts the packed assets into the page: python3 build.py <template> <assets dir> <output>
import sys,base64,os
t,a,o=sys.argv[1:4]; s=open(t).read(); b=''.join(f'<script type="application/octet-stream" id="b-{n.split(".")[0]}">{base64.b64encode(open(os.path.join(a,n),"rb").read()).decode()}</script>\n' for n in ['geo.bin']+[f for i in range(4) for f in(f'c{i}.webp',f'n{i}.jpg')])
assert s.count('/*GEO*/null')==1 and s.count('<!--BLOBS-->')==1
s=s.replace('/*GEO*/null',open(os.path.join(a,'geo.json')).read()).replace('<!--BLOBS-->',b); open(o,'w').write(s); print(o,round(len(s)/1e6,2),'MB')
