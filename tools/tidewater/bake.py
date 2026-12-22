# Step 3. Decimates the mesh and path-traces the light on it with Cycles.  bake.py .15 96
import bpy,numpy as np,json,time,sys
t0=time.time(); RATIO=float(sys.argv[1]); SPP=int(sys.argv[2]); keys=json.load(open('sky.json')); d=np.load('hi.npz'); P,F=d['P'],d['F']
bpy.ops.wm.read_factory_settings(use_empty=True); sc=bpy.context.scene
B=np.stack([P[:,0],-P[:,2],P[:,1]],1)
def mk(name,V,F):
    m=bpy.data.meshes.new(name); m.vertices.add(len(V)); m.vertices.foreach_set('co',V.astype(np.float32).ravel()); m.loops.add(F.size); m.loops.foreach_set('vertex_index',F.astype(np.int32).ravel())
    m.polygons.add(len(F)); m.polygons.foreach_set('loop_start',np.arange(0,F.size,3,dtype=np.int32)); m.update(calc_edges=True); m.validate(); o=bpy.data.objects.new(name,m); sc.collection.objects.link(o); return o
o=mk('rock',B,F); bpy.context.view_layer.objects.active=o; o.select_set(True)
mod=o.modifiers.new('d','DECIMATE'); mod.ratio=RATIO; bpy.ops.object.modifier_apply(modifier='d'); m=o.data; m.shade_smooth()
nv=len(m.vertices); print('decimated',nv,len(m.polygons),round(time.time()-t0,1),flush=True)
co=np.empty(nv*3,np.float32); m.vertices.foreach_get('co',co); co=co.reshape(-1,3); y=co[:,2]
# what light bounces off: warm stone above water, sand seen through absorbing sea below
stone=np.array([.27,.225,.175]); sand=np.array([.42,.36,.26]); ext=np.exp(-np.array([.40,.085,.060])*np.maximum(-y,0)[:,None]*2.2)
w=np.clip((-1.7-y)*2,0,1)[:,None]; alb=(stone*(1-w)+sand*w)*ext
def attr(n,data=None):
    a=m.attributes.new(n,'FLOAT_COLOR','POINT')
    if data is not None: a.data.foreach_set('color',np.concatenate([data,np.ones((nv,1))],1).astype(np.float32).ravel())
    return a
attr('alb',alb); attr('out')
mat=bpy.data.materials.new('r'); mat.use_nodes=True; nt=mat.node_tree; nt.nodes.clear(); D=nt.nodes.new('ShaderNodeBsdfDiffuse'); A=nt.nodes.new('ShaderNodeAttribute'); A.attribute_name='alb'; O=nt.nodes.new('ShaderNodeOutputMaterial'); nt.links.new(A.outputs['Color'],D.inputs['Color']); nt.links.new(D.outputs['BSDF'],O.inputs['Surface']); m.materials.append(mat)
W=bpy.data.worlds.new('w'); sc.world=W; W.use_nodes=True; E=W.node_tree.nodes.new('ShaderNodeTexEnvironment'); BG=W.node_tree.nodes['Background']; W.node_tree.links.new(E.outputs['Color'],BG.inputs['Color'])
L=bpy.data.lights.new('s','SUN'); L.angle=.0093; Lo=bpy.data.objects.new('s',L); sc.collection.objects.link(Lo)
from mathutils import Vector
sc.render.engine='CYCLES'; c=sc.cycles; c.samples=SPP; c.max_bounces=5; c.diffuse_bounces=5; c.use_denoising=False; c.sample_clamp_indirect=60; sc.render.threads_mode='FIXED'; sc.render.threads=4
sc.render.bake.target='VERTEX_COLORS'; m.attributes.active_color_name='out'
sw,sh=512,256; u=(np.arange(sw)+.5)/sw; vv=(np.arange(sh)+.5)/sh; ph=-(u-.5)*2*np.pi; th=(vv-.5)*np.pi; PH,TH=np.meshgrid(ph,th); dx,dy,dz=np.cos(PH)*np.cos(TH),np.sin(PH)*np.cos(TH),np.sin(TH); X,Yy,Z=dx,dz,-dy
su=np.arctan2(Z,X)/(2*np.pi)+.5; e=np.arcsin(np.clip(Yy,-1,1))/(np.pi/2); sv=.5+.5*np.sign(e)*np.sqrt(np.abs(e))
ix,iy=(su*512).astype(int)%512,np.clip((sv*256).astype(int),0,255)
def bake(f,typ='DIFFUSE'):
    if typ=='AO': bpy.ops.object.bake(type='AO')
    else: bpy.ops.object.bake(type='DIFFUSE',pass_filter=f)
    a=np.empty(nv*4,np.float32); m.attributes['out'].data.foreach_get('color',a); return a.reshape(-1,4)[:,:3].copy()
ks=range(len(keys)) if len(sys.argv)<4 else [int(sys.argv[3])]; GI=np.zeros((len(keys),nv,3),np.float32)
img=bpy.data.images.new('e',sw,sh,float_buffer=True); img.colorspace_settings.name='Non-Color'; E.image=img
for k in ks:
    K=keys[k]; S=np.fromfile(f'sky{k}.f32',np.float32).reshape(256,512,3)[iy,ix]; img.pixels.foreach_set(np.concatenate([S,np.ones((sh,sw,1),np.float32)],2).astype(np.float32).ravel()); img.update(); img.pack()
    dr=K['dir']; dB=Vector((dr[0],-dr[2],dr[1])); Lo.rotation_euler=dB.to_track_quat('Z','Y').to_euler(); Lo.hide_render=True; BG.inputs['Strength'].default_value=1.
    a=bake({'DIRECT','INDIRECT'}); Lo.hide_render=False; BG.inputs['Strength'].default_value=0.; mx=max(K['col']); L.color=[x/mx for x in K['col']]; L.energy=mx; c.samples=max(SPP//2,16); b=bake({'INDIRECT'})
    if k==ks[0]:
        dd=bake({'DIRECT'}); up=(np.abs(co[:,0])>7.7); print('unit check: sun direct on flat bed',np.median(dd[up],0),'expected E/pi',np.array(K['col'])*dr[1]/np.pi)
    c.samples=SPP; GI[k]=(a+b)*np.pi; print(k,'sky',a.mean(0).round(3),'bounce',b.mean(0).round(3),round(time.time()-t0,1),flush=True)
c.samples=SPP; sc.world.light_settings.distance=3.; ao=bake(None,'AO')[:,0]
nr=np.empty(nv*3,np.float32); m.vertices.foreach_get('normal',nr); nr=nr.reshape(-1,3); tr=np.empty(len(m.polygons)*3,np.int32); m.loops.foreach_get('vertex_index',tr)
u3=lambda q:np.stack([q[:,0],q[:,2],-q[:,1]],1); np.savez(sys.argv[4] if len(sys.argv)>4 else 'baked.npz',P=u3(co),N=u3(nr),F=tr.reshape(-1,3),GI=GI,AO=ao); print('done',time.time()-t0)
