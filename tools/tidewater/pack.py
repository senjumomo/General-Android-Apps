# Step 4. Quantises, delta-codes and deflates mesh and light.  pack.py baked.npz <assets dir>
import numpy as np,struct,zlib,json,sys,io,bpy
from PIL import Image
from scipy.spatial import cKDTree
from scipy import ndimage as nd
d=np.load(sys.argv[1] if len(sys.argv)>1 else 'baked.npz'); P,N,F,GI,AO=[d[k] for k in('P','N','F','GI','AO')]; out=sys.argv[2] if len(sys.argv)>2 else '.'
lo,size=np.array([-8.25,-4.25,-8.25]),16.5
def smooth(F,A,it):                       # path-tracing noise averages away between neighbours
    E=np.concatenate([F[:,[0,1]],F[:,[1,2]],F[:,[2,0]]]); E=np.concatenate([E,E[:,::-1]]); n=A.shape[0]; c=np.bincount(E[:,0],minlength=n)[:,None]+1e-9
    for _ in range(it): A=.5*A+.5*np.stack([np.bincount(E[:,0],A[E[:,1],k],n) for k in range(A.shape[1])],1)/c
    return A
nv=len(P); G=smooth(F,GI.transpose(1,0,2).reshape(nv,-1),3); AO=np.clip(smooth(F,AO[:,None],1)[:,0]/max(np.percentile(AO,99.5),1e-6),0,1)
def morton(q): 
    q=(q*1023).astype(np.uint64); r=np.zeros(len(q),np.uint64)
    for b in range(10):
        for k in range(3): r|=((q[:,k]>>np.uint64(b))&np.uint64(1))<<np.uint64(3*b+k)
    return r
def order(P,F):
    c=(P[F].mean(1)-lo)/size; F=F[np.argsort(morton(np.clip(c,0,1)),kind='stable')]; u,i=np.unique(F.ravel(),return_index=True); perm=u[np.argsort(i)]; inv=np.empty(len(P),np.int64); inv[perm]=np.arange(len(perm)); return perm,inv[F]
def oct8(n):
    n=np.nan_to_num(n)+1e-6; n=n/np.abs(n).sum(1,keepdims=True); s=np.where(n>=0,1,-1); xy=np.where(n[:,[1]]<0,(1-np.abs(n[:,[2,0]]))*s[:,[0,2]],n[:,[0,2]]); return np.clip(np.round(xy*127),-127,127).astype(np.int8)
P=P.astype(np.float64); N=np.nan_to_num(N)
parts,head=[],{}
def add(name,a): 
    b=a.tobytes(); head[name]=[sum(len(x) for x in parts),len(b)]; parts.append(b); 
    while len(parts[-1])%4: parts[-1]+=b'\0'
gmax=np.percentile(G.reshape(nv,-1,3),99.9,axis=(0,2))
def emit(tag,P,F,N,G,AO,clusters):
    p,F=order(P,F); P,N,G,AO=P[p],N[p],G[p],AO[p]; n=len(P)
    q=np.clip(np.round((P-lo)/size*65535),0,65535).astype(np.uint16); add(tag+'P',np.diff(q.astype(np.int32),axis=0,prepend=0).astype(np.uint16).T.copy())
    add(tag+'N',np.concatenate([oct8(N),np.zeros((n,1),np.int8)],1)[:,:2].T.copy()); add(tag+'A',np.round(AO*255).astype(np.uint8))
    g=np.sqrt(np.clip(G.reshape(n,-1,3)/gmax[None,:,None],0,1)); g=np.round(g*255).astype(np.int16); add(tag+'G',np.diff(g,axis=0,prepend=0).astype(np.uint8).transpose(1,2,0).copy())
    # indices: distance below the highest index so far, zig-zag, two byte planes
    f=F.ravel(); hi=np.maximum.accumulate(np.concatenate([[-1],f[:-1]])); dl=hi+1-f; assert dl.min()>=0
    dl=dl.astype(np.uint32); add(tag+'I',np.stack([(dl>>s)&255 for s in(0,8,16)]).astype(np.uint8))
    cl=[]; s=int(np.ceil(len(F)/clusters))
    for i in range(0,len(F),s): v=P[F[i:i+s]].reshape(-1,3); cl.append([i*3,min(s,len(F)-i)*3]+[round(float(x),2) for x in (*v.min(0),*v.max(0))])
    head[tag]={'nv':n,'ni':int(f.size),'cl':cl}; print(tag,n,len(F))
# drop triangles nobody can see: buried in the sea floor's rim
emit('m',P,F,N,G,AO,72)
# light version for reflections and the probe
bpy.ops.wm.read_factory_settings(use_empty=True); me=bpy.data.meshes.new('l'); me.from_pydata(P.tolist(),[],F.tolist()); o=bpy.data.objects.new('l',me); bpy.context.scene.collection.objects.link(o); bpy.context.view_layer.objects.active=o; o.select_set(True); mo=o.modifiers.new('d','DECIMATE'); mo.ratio=26000/len(F); bpy.ops.object.modifier_apply(modifier='d')
me=o.data; Pl=np.empty(len(me.vertices)*3,np.float32); me.vertices.foreach_get('co',Pl); Pl=Pl.reshape(-1,3); Fl=np.array([p.vertices[:] for p in me.polygons]); Nl=np.array([v.normal[:] for v in me.vertices]); _,i=cKDTree(P).query(Pl); emit('l',Pl,Fl,Nl,G[i],AO[i],1)
# how far each patch of sea is from rock at the waterline, and how deep the floor is there
v=np.fromfile('vol.f16',np.int16).reshape(384,240,384)/8000.; j=int(4.0*24); w=(v[:,j-3:j+4,:].min(1)<0); dist=nd.distance_transform_edt(~w)/24-nd.distance_transform_edt(w)/24
top=np.where((v[:,:j]<0).any(1),(j-1-np.argmax((v[:,:j]<0)[:,::-1],1))/24-4,-2.6); m=np.stack([np.clip(dist/6+.2,0,1),np.clip(-top/3.2,0,1)],2); m=m.reshape(192,2,192,2,2).mean((1,3)); add('shore',np.round(m*255).astype(np.uint8).transpose(2,0,1).copy())
sd=np.clip((nd.distance_transform_edt(v>=0)-nd.distance_transform_edt(v<0))/24*51+51,0,255); add('near',np.round(sd.reshape(48,8,30,8,48,8).mean((1,3,5))).astype(np.uint8))
rim=np.abs(P[:,[0,2]]).max(1)>7.6; head['bed']=[[round(float(x),3) for x in np.sqrt(np.clip(G.reshape(nv,-1,3)[rim,k].mean(0)/gmax[k],0,1))] for k in range(len(gmax))]
head['lo']=lo.tolist(); head['size']=size; head['gmax']=[float(x) for x in gmax]; head['keys']=[k['t'] for k in json.load(open('sky.json'))]
raw=b''.join(parts); c=zlib.compressobj(9,zlib.DEFLATED,-15); z=c.compress(raw)+c.flush(); open(out+'/geo.bin','wb').write(z); json.dump(head,open(out+'/geo.json','w')); print('raw',len(raw),'deflated',len(z),'gmax',gmax.round(2))
