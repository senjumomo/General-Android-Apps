# Step 2. Distance field to mesh, plus real relief from the scanned displacement maps in tex/
import numpy as np, time
from scipy import ndimage as nd
from skimage import measure
from PIL import Image; Image.MAX_IMAGE_PIXELS=None
t=time.time(); W,H,D=384,240,384
v=np.fromfile('vol.f16',np.int16).reshape(D,H,W).astype(np.float32)/8000
# keep only what is joined to the sea floor
lab,n=nd.label(v<.0); keep=lab[D//2,2,W//2] or lab[4,2,4]; loose=(lab>0)&(lab!=keep); v[nd.binary_dilation(loose,iterations=2)&(lab!=keep)]=.1
air,_=nd.label(v>0); top=air[D//2,H-2,W//2]; hid=(air>0)&(air!=top); v[hid]=-.02; print('sealed voids',hid.sum())
print('components',n,'removed',loose.sum(),time.time()-t)
V,F,_,_=measure.marching_cubes(nd.gaussian_filter(v,.45),0.)
P=np.stack([(V[:,2]+.5)/W*16-8,(V[:,1]+.5)/H*10-4,(V[:,0]+.5)/D*16-8],1).astype(np.float32); F=F.astype(np.int32)
def normals(P,F):
    a,b,c=P[F[:,0]],P[F[:,1]],P[F[:,2]]; n=np.cross(b-a,c-a); N=np.zeros_like(P)
    for k in range(3):
        for j in range(3): N[:,j]+=np.bincount(F[:,k],n[:,j],len(P))
    return N/np.maximum(np.linalg.norm(N,axis=1,keepdims=True),1e-9)
N=normals(P,F)
if ((N[:,1])[P[:,1]<-2.2].mean())<0: F=F[:,::-1]; N=-N
# real scanned relief pushed into the surface, projected from three sides
def tex(n):
    i=np.asarray(Image.open(f'tex/{n}_disp.png')).astype(np.float32); i=i if i.ndim==2 else i[...,0]; i=nd.zoom(i,512/i.shape[0],order=1) if i.shape[0]!=512 else i
    lo,hi=np.percentile(i,[1,99]); return np.clip((i-lo)/(hi-lo),0,1)-.5
def tri(T,P,N,s):
    w=np.abs(N)**4; w/=w.sum(1,keepdims=True); S=T.shape[0]; o=0
    for k,(a,b) in enumerate([(2,1),(0,2),(0,1)]): o=o+w[:,k]*nd.map_coordinates(T,[(-P[:,b]/s%1)*S,(P[:,a]/s%1)*S],order=1,mode='wrap')
    return o
A,B,C=tex('rock_face_03'),tex('rock_boulder_dry'),tex('coast_sand_03')
bed=np.clip((-1.9-P[:,1])*3,0,1)*np.clip(N[:,1]*3-1,0,1)
d=(1-bed)*(.17*tri(A,P,N,3.1)+.05*tri(B,P,N,1.7))+bed*.05*tri(C,P,N,2.5)
P=P+N*d[:,None]; print('mesh',P.shape,F.shape,time.time()-t); np.savez('hi.npz',P=P,F=F)
