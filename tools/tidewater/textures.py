# Step 5. Shrinks the Poly Haven scans in tex/ to what the renderers load.  textures.py <assets dir>
import sys,os; out=sys.argv[1]
import numpy as np
from PIL import Image
def L(n): return Image.open(n).convert('RGB').resize((1024,1024),Image.LANCZOS)
tot=0
for i,(a,g) in enumerate([('rock_face_03',1.0),('rock_boulder_dry',1.0),('rock_face_04',1.0),('coast_sand_03',1.0)]):
    d=L(f'tex/{a}_diff.jpg'); n=np.asarray(L(f'tex/{a}_nor.png')).copy(); arm=np.asarray(L(f'tex/{a}_arm.jpg')); 
    lin=(np.asarray(d)/255.)**2.2; print(a,'albedo',lin.mean((0,1)).round(3),'rough',(arm[...,1]/255).mean().round(2))
    n[...,2]=arm[...,1]
    d.save(f'{out}/c{i}.webp',quality=82,method=6); Image.fromarray(n).save(f'{out}/n{i}.jpg',quality=86,subsampling=0,optimize=True); tot+=os.path.getsize(f'{out}/c{i}.webp')+os.path.getsize(f'{out}/n{i}.jpg'); print(os.path.getsize(f'{out}/c{i}.webp'),os.path.getsize(f'{out}/n{i}.jpg'))
print(tot)
