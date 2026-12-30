import bpy,sys,os,math,time,numpy as np
from mathutils import Matrix,Vector,Quaternion
from bvh import Bvh,WORK
bpy.ops.preferences.addon_enable(module='bl_ext.user_default.mpfb')
from bl_ext.user_default.mpfb.services.humanservice import HumanService
from bl_ext.user_default.mpfb.services.targetservice import TargetService
M='mixamorig:'
C=np.array([[0,0,1],[1,0,0],[0,1,0]],float)   # bvh (x left, y up, z forward) -> world (x forward, y left, z up)
MAP=dict(Hips='Hips',Spine='LowerBack',Spine1='Spine',Spine2='Spine1',Neck='Neck',Head='Head',**{s+b:s+b for s in('Left','Right') for b in('Shoulder','Arm','ForeArm','Hand','UpLeg','Leg','Foot','ToeBase')})
KID=dict(LeftArm='LeftForeArm',RightArm='RightForeArm',LeftForeArm='LeftHand',RightForeArm='RightHand',LeftUpLeg='LeftLeg',RightUpLeg='RightLeg',LeftLeg='LeftFoot',RightLeg='RightFoot')

def clean():
    for o in list(bpy.data.objects): bpy.data.objects.remove(o)

def human(muscle=.7,weight=.5,height=.6,prop=.8,race=(.33,.33,.33),age=.45,more={}):
    d=TargetService.get_default_macro_info_dict(); d.update(gender=1.,age=age,muscle=muscle,weight=weight,proportions=prop,height=height); d['race']=dict(asian=race[0],caucasian=race[1],african=race[2])
    o=HumanService.create_human(macro_detail_dict=d); T=WORK+'/mpfb2/src/mpfb/data/targets/'
    for k,v in more.items():
        for q in ([k] if '@' not in k else [k.replace('@','l'),k.replace('@','r')]): TargetService.load_target(o,T+q+'.target.gz',weight=v,name=q.split('/')[-1])
    rig=HumanService.add_builtin_rig(o,'mixamo')
    # shape keys baked, helpers dropped
    bpy.context.view_layer.objects.active=o; o.select_set(True)
    pass
    if o.data.shape_keys: bpy.ops.object.shape_key_remove(all=True,apply_mix=True)
    for m in list(o.modifiers):
        if m.type!='ARMATURE': o.modifiers.remove(m)
    return o,rig

def rest(rig):
    W=np.array(rig.matrix_world); r={}
    for b in rig.data.bones:
        m=W@np.array(b.matrix_local); r[b.name.replace(M,'')]=(m[:3,:3]/np.linalg.norm(m[:3,:3],axis=0),W[:3,:3]@np.array(b.head_local)+W[:3,3],W[:3,:3]@np.array(b.tail_local)+W[:3,3])
    return r

def minrot(a,b):
    a=Vector(a).normalized();b=Vector(b).normalized(); return np.array(a.rotation_difference(b).to_matrix())

F0=np.array([[0,1,0],[-1,0,0],[0,0,1]],float).T  # model rest faces -y; world facing is +x

def fist(rig,R,grip=1.,point=False):
    """Finger rotations in world axes at rest, relative to the hand: each finger curls about its own axis.
    grip: 1 a fist, 0 a flat hand. point: only the first two fingers open."""
    out={}; U=lambda v:v/np.linalg.norm(v)
    for s in('Left','Right'):
        h=R[f'{s}Hand'][1]; k=lambda f:R[f'{s}Hand{f}1'][1]; d=U((k('Middle')+k('Ring'))/2-h); a=k('Pinky')-k('Index'); a=U(a-d*(a@d)); p=np.cross(a,d)
        u=lambda q:U(R[q][2]-R[q][1])
        if p@(u(f'{s}HandMiddle3')-u(f'{s}HandMiddle1'))<0: p=-p
        for n,f in enumerate(('Index','Middle','Ring','Pinky')):
            lean=(1.5-n)*(.05+.12*(1-grip)); g_=grip if not point or n<2 else 1.
            for i,t in((1,78),(2,176),(3,246)):
                t=math.radians(t*g_); v=U(d*math.cos(t)+p*math.sin(t)+a*lean*(1 if i==1 else .3)); b=f'{s}Hand{f}{i}'
                # keep the finger's own back facing outwards: turn frame to frame, not just direction to direction
                r0=u(b); a0=U(a-r0*(a@r0)); p0=np.cross(r0,a0); a1=U(a-v*(a@v)); p1=np.cross(v,a1); out[b]=np.c_[v,a1,p1]@np.c_[r0,a0,p0].T
        for i,v in((1,(.62,.72,.10)),(2,(.55,.62,.52)),(3,(.02,.10,1.))):
            b=f'{s}HandThumb{i}'; w=U(d*v[0]+p*v[1]+a*v[2]); r0=u(b); g_=1. if point else grip; w=U(w*g_+(r0*.8+d*.2)*(1-g_)); out[b]=minrot(r0,w)
    return out

class Take:
    """A stretch of recorded motion as world rotations for the model's bones, facing +x."""
    def __init__(s,rig,name,a,b,fps=60,mirror=False,yaw=None,settle=60):
        m=Bvh(WORK+f'/bvh/{name}.bvh'); st=max(1,round(1/m.dt/fps)); fr=np.arange(a,min(b,m.n),st); R=rest(rig); s.fr=fr
        i=m.i; lr=(m.P[max(1,a):b,i['LeftArm']]-m.P[max(1,a):b,i['RightArm']]).mean(0); fw=C@np.cross(lr,[0,1,0]); y=-math.atan2(fw[1],fw[0]) if yaw is None else yaw; s.yaw=y
        Y=np.array(Matrix.Rotation(y,3,'Z')); s.rot={}
        scale=(R['LeftUpLeg'][1][2]-R['LeftFoot'][1][2])/abs(m.P[0,i['LeftUpLeg'],1]-m.P[0,i['LeftFoot'],1]); s.scale=scale
        P=np.einsum('ij,nkj->nki',Y@C,m.P[fr])*scale; h=P[:,i['Hips']].copy(); h[:,:2]-=h[0,:2]; s.hip=h
        for t,src in MAP.items():
            S=m.R[fr,i[src]]; S0=m.R[0,i[src]]; T0=F0@R[t][0]
            if t in KID or t.endswith('Hand'):
                q=t.replace('Hand','ForeArm') if t.endswith('Hand') else t; ds=C@(m.P[0,i[KID[q]]]-m.P[0,i[q]]); dt=F0@(R[KID[q]][1]-R[q][1]); A=minrot(dt,ds)
            else: A=np.eye(3)
            s.rot[t]=np.einsum('ij,njk->nik',Y@C,S@S0.T@C.T@A@T0)
        s.R=R; s.n=len(fr)

def key(rig,take,k,f,fists,q=None):
    """Sets the skeleton to frame k of a take and keys it at f."""
    R=take.R; W=np.array(rig.matrix_world)[:3,:3]; G={}
    for pb in rig.pose.bones:
        n=pb.name.replace(M,''); par=pb.parent.name.replace(M,'') if pb.parent else None
        if n in take.rot: G[n]=take.rot[n][k]
        elif n in fists: h=n[:4 if n[0]=='L' else 5]+'Hand'; G[n]=G[h]@(R[h][0].T@fists[n]@R[n][0])
        else: G[n]=G[par]@(R[par][0].T@R[n][0]) if par else R[n][0]
        L=R[n][0].T@R[par][0]@G[par].T@G[n] if par else R[n][0].T@G[n]
        pb.rotation_mode='QUATERNION'; Q=Matrix(L.tolist()).to_quaternion()
        if q is not None:
            if n in q and q[n].dot(Q)<0: Q.negate()
            q[n]=Q
        pb.rotation_quaternion=Q; pb.keyframe_insert('rotation_quaternion',frame=f)
        if n=='Hips': pb.location=Vector((R[n][0].T@(take.hip[k]-R[n][1])).tolist()); pb.keyframe_insert('location',frame=f)

def world(res=(640,760),samples=32):
    s=bpy.context.scene; s.render.engine='CYCLES'; c=s.cycles; c.device='CPU'; c.samples=samples; c.use_denoising=True; c.denoiser='OPENIMAGEDENOISE'; c.max_bounces=5; c.diffuse_bounces=2; c.glossy_bounces=2; c.transmission_bounces=2
    c.use_adaptive_sampling=True; c.adaptive_threshold=.03; s.render.film_transparent=True; s.render.resolution_x,s.render.resolution_y=res; s.render.threads_mode='FIXED'; s.render.threads=int(os.environ.get('THREADS','4')); s.render.use_persistent_data=True
    s.view_settings.view_transform='AgX'; s.view_settings.look='AgX - High Contrast'; s.view_settings.exposure=.25
    w=bpy.data.worlds.new('w'); s.world=w; w.use_nodes=True; w.node_tree.nodes['Background'].inputs[0].default_value=(.32,.38,.55,1); w.node_tree.nodes['Background'].inputs[1].default_value=.35
    def area(n,loc,size,power,col,at=(0,0,1.0)):
        l=bpy.data.lights.new(n,'AREA'); l.size=size; l.energy=power; l.color=col; o=bpy.data.objects.new(n,l); s.collection.objects.link(o); o.location=loc; o.rotation_euler=(Vector(at)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); return o
    area('key',(-1.6,-3.2,3.6),1.3,330,(1,.95,.88)); area('fill',(3,-3.5,1.2),3,55,(.7,.8,1)); area('rimL',(-2.6,2.4,2.8),1.0,420,(.62,.78,1)); area('rimR',(2.8,2.2,2.6),1.0,380,(1,.78,.62))
    cam=bpy.data.cameras.new('c'); cam.type='ORTHO'; cam.ortho_scale=2.6; o=bpy.data.objects.new('cam',cam); s.collection.objects.link(o); o.location=(0,-8,1.05); o.rotation_euler=(math.radians(90),0,0); s.camera=o; return o
