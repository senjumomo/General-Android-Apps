from hl import *
import bmesh
def weights(o):
    n=len(o.data.vertices); W={g.name.replace(M,''):np.zeros(n) for g in o.vertex_groups}; nm=[g.name.replace(M,'') for g in o.vertex_groups]
    for v in o.data.vertices:
        for g in v.groups: W[nm[g.group]][v.index]=g.weight
    return W
def drop(o,keep):
    """Keeps only the vertices marked."""
    bm=bmesh.new(); bm.from_mesh(o.data); bm.verts.ensure_lookup_table(); bmesh.ops.delete(bm,geom=[v for v in bm.verts if not keep[v.index]],context='VERTS'); bm.to_mesh(o.data); bm.free()
def copy(o,name):
    c=o.copy(); c.data=o.data.copy(); c.name=name; bpy.context.scene.collection.objects.link(c); c.data.materials.clear(); return c
def dirs(R,s): 
    a,e,h=R[s+'Arm'][1],R[s+'ForeArm'][1],R[s+'Hand'][1]; return a,e,h
LEFT=lambda s:s=='Left'
def cut(bm,co,no,near,rad):
    """Cuts a limb clean across and throws away what lies beyond."""
    co=Vector(co);no=Vector(no).normalized(); f=[f for f in bm.faces if (f.calc_center_median()-Vector(near)).length<rad]; es={e for q in f for e in q.edges}; vs={v for q in f for v in q.verts}
    bmesh.ops.bisect_plane(bm,geom=list(f)+list(es)+list(vs),plane_co=co,plane_no=no,clear_outer=False,clear_inner=False)
    kill=[q for q in bm.faces if (q.calc_center_median()-co).dot(no)>0 and (q.calc_center_median()-Vector(near)).length<rad]; bmesh.ops.delete(bm,geom=kill,context='FACES')
def garment(body,name,R,sleeve=None,leg=None,neck=None,waist=None,waist_low=None,opening=None,level=1,smooth=8,off=lambda c,n:.01):
    """A garment cut from the body's own surface. sleeve and leg: how far down the limb (0 to 1 upper, 1 to 2 lower), None for none. waist: keeps above it, waist_low: keeps below it."""
    g=copy(body,name); bm=bmesh.new(); bm.from_mesh(g.data); dl=bm.verts.layers.deform.active; ix={v.name.replace(M,''):v.index for v in g.vertex_groups}
    for s in('Left','Right'):
        for (a,b,c),q,rad in(((s+'Arm',s+'ForeArm',s+'Hand'),sleeve,.6),((s+'UpLeg',s+'Leg',s+'Foot'),leg,1.2)):
            A,B,D=R[a][1],R[b][1],R[c][1]
            if q is None: continue
            p,d=(A+(B-A)*q,B-A) if q<=1 else (B+(D-B)*(q-1),D-B); d=d/np.linalg.norm(d); far=p+d*rad*.5
            cut(bm,p,d,far.tolist(),rad*.5+.10) if a.endswith('Arm') else cut(bm,p,(0,0,-1),(p+np.array([0,0,-.2])).tolist(),.33)
    if sleeve is None and waist_low is None:
        for s in('Left','Right'): A,B=R[s+'Arm'][1],R[s+'ForeArm'][1]; d=(B-A)/np.linalg.norm(B-A); cut(bm,A+d*.0,d,(A+d*.4).tolist(),.45)
    allg=lambda:list(bm.verts)+list(bm.edges)+list(bm.faces)
    if neck is not None: bmesh.ops.bisect_plane(bm,geom=allg(),plane_co=neck[0],plane_no=neck[1],clear_outer=True)
    if waist is not None: bmesh.ops.bisect_plane(bm,geom=allg(),plane_co=(0,0,waist),plane_no=(0,0,-1),clear_outer=True)
    if waist_low is not None: bmesh.ops.bisect_plane(bm,geom=allg(),plane_co=(0,0,waist_low),plane_no=(0,0,1),clear_outer=True)
    if opening is not None:
        for sg in(1,-1): bmesh.ops.bisect_plane(bm,geom=[g_ for g_ in allg()],plane_co=(sg*opening,0,0),plane_no=(1,-sg*opening*0,-.10*sg))
        kill=[f for f in bm.faces if f.calc_center_median().y<R['Neck'][1][1]-.02 and abs(f.calc_center_median().x)<opening-.0+.10*(f.calc_center_median().z)*1. and all(abs(v.co.x)<=opening+.10*v.co.z+1e-4 for v in f.verts)]; bmesh.ops.delete(bm,geom=kill,context='FACES')
    # only the largest piece
    seen=set(); best=[]
    for v in bm.verts:
        if v in seen: continue
        st=[v];seen.add(v);c=[]
        while st:
            w=st.pop();c.append(w)
            for e in w.link_edges:
                x=e.other_vert(w)
                if x not in seen: seen.add(x);st.append(x)
        if len(c)>len(best): best=c
    keep=set(best); bmesh.ops.delete(bm,geom=[v for v in bm.verts if v not in keep],context='VERTS')
    bmesh.ops.triangulate(bm,faces=[f for f in bm.faces if len(f.verts)>4]); bmesh.ops.subdivide_edges(bm,edges=list(bm.edges),cuts=level,use_grid_fill=True,smooth=.0) if level else None
    for _ in range(smooth): bmesh.ops.smooth_vert(bm,verts=[v for v in bm.verts if not v.is_boundary],factor=.5,use_axis_x=True,use_axis_y=True,use_axis_z=True)
    bm.normal_update(); mv=[(v,v.normal*off(np.array(v.co),np.array(v.normal))) for v in bm.verts]
    for v,d in mv: v.co+=d
    for _ in range(3): bmesh.ops.smooth_vert(bm,verts=[v for v in bm.verts if not v.is_boundary],factor=.5,use_axis_x=True,use_axis_y=True,use_axis_z=True)
    bm.to_mesh(g.data); bm.free(); remember(g)
    for f in g.data.polygons: f.use_smooth=True
    return g
def remember(g):
    """Where each point lies on the body at rest, for patterns that stay put on the cloth."""
    a=g.data.attributes.get('rest') or g.data.attributes.new('rest','FLOAT_VECTOR','POINT'); co=np.zeros(len(g.data.vertices)*3,np.float32); g.data.vertices.foreach_get('co',co); a.data.foreach_set('vector',co)
def collide(o,thick=.004):
    m=o.modifiers.new('hit','COLLISION'); o.collision.thickness_outer=thick; o.collision.thickness_inner=.02; o.collision.damping=.8; o.collision.cloth_friction=8
def cloth(g,pin,frames,mass=.25,bend=.6,tension=18,shrink=0.,quality=6,air=1.,selfhit=False,pressure=0,gap=.004):
    vg=g.vertex_groups.new(name='pin')
    for i,w in enumerate(pin):
        if w>0: vg.add([i],float(w),'REPLACE')
    m=g.modifiers.new('cloth','CLOTH'); s=m.settings; s.quality=quality; s.mass=mass; s.air_damping=air; s.bending_model='ANGULAR'; s.tension_stiffness=tension; s.compression_stiffness=tension; s.shear_stiffness=tension*.4; s.bending_stiffness=bend; s.tension_damping=8; s.compression_damping=8; s.shear_damping=8; s.bending_damping=.6
    s.vertex_group_mass='pin'; s.pin_stiffness=1.0; s.shrink_min=shrink
    if pressure: s.use_pressure=True; s.uniform_pressure_force=pressure
    c=m.collision_settings; c.use_collision=True; c.collision_quality=3; c.distance_min=gap; c.use_self_collision=selfhit; c.self_distance_min=.004
    m.point_cache.frame_start=1; m.point_cache.frame_end=frames; return m
# ---- materials
def mat(name,col,rough=.8,sheen=0,spec=.35,metal=0):
    m=bpy.data.materials.new(name); m.use_nodes=True; p=m.node_tree.nodes['Principled BSDF']; p.inputs['Base Color'].default_value=(*col,1); p.inputs['Roughness'].default_value=rough; p.inputs['Metallic'].default_value=metal; p.inputs['Specular IOR Level'].default_value=spec; p.inputs['Sheen Weight'].default_value=sheen; p.inputs['Sheen Roughness'].default_value=.4; return m
class N:
    """Shorthand for shader nodes."""
    def __init__(s,m): s.t=m.node_tree; s.p=s.t.nodes['Principled BSDF']; s.rest=s.new('ShaderNodeAttribute'); s.rest.attribute_name='rest'; s.pos=s.rest.outputs['Vector']
    def new(s,k,**kw):
        n=s.t.nodes.new(k)
        for a,b in kw.items(): setattr(n,a,b)
        return n
    def link(s,a,b): s.t.links.new(a,b)
    def math(s,op,a,b=None,c=None,clamp=False):
        n=s.new('ShaderNodeMath',operation=op,use_clamp=clamp)
        for i,x in enumerate((a,b,c)):
            if x is None: continue
            if isinstance(x,(int,float)): n.inputs[i].default_value=x
            else: s.link(x,n.inputs[i])
        return n.outputs[0]
    def noise(s,scale,detail=4,rough=.5,vec=None): n=s.new('ShaderNodeTexNoise'); n.inputs['Scale'].default_value=scale; n.inputs['Detail'].default_value=detail; n.inputs['Roughness'].default_value=rough; s.link(vec or s.pos,n.inputs['Vector']); return n.outputs[0]
    def xyz(s): n=s.new('ShaderNodeSeparateXYZ'); s.link(s.pos,n.inputs[0]); return n.outputs
    def mix(s,f,a,b):
        n=s.new('ShaderNodeMix',data_type='RGBA'); i=n.inputs
        for q,x in((i[0],f),(i[6],a),(i[7],b)):
            if isinstance(x,(int,float)): q.default_value=x
            elif isinstance(x,tuple): q.default_value=(*x,1)
            else: s.link(x,q)
        return n.outputs[2]
    def bump(s,h,dist=.002,strength=.6,prev=None): n=s.new('ShaderNodeBump'); n.inputs['Distance'].default_value=dist; n.inputs['Strength'].default_value=strength; s.link(h,n.inputs['Height']); prev and s.link(prev,n.inputs['Normal']); return n.outputs[0]
    def out(s,**k):
        for a,b in k.items():
            q=s.p.inputs[a.replace('_',' ')]
            if isinstance(b,(int,float)): q.default_value=b
            elif isinstance(b,tuple): q.default_value=(*b,1)
            else: s.link(b,q)
def skin(col):
    m=mat('skin',col,.46,0,.5); n=N(m); a=n.noise(9,5); b=n.noise(120,3); c=n.mix(n.math('MULTIPLY',n.math('SUBTRACT',a,.35),1.6,clamp=True),tuple(x*.80*k for x,k in zip(col,(1,.86,.84))),tuple(min(1,x*1.12) for x in col))
    n.out(Base_Color=c,Subsurface_Weight=.18,Subsurface_Scale=.012,Normal=n.bump(n.math('ADD',b,n.math('MULTIPLY',n.noise(420,2),.5)),.0007,.55),Roughness=n.math('ADD',n.math('MULTIPLY',b,.25),.36)); m.node_tree.nodes['Principled BSDF'].inputs['Subsurface Radius'].default_value=(1,.35,.2); return m
def lin(h): h=h.lstrip('#'); return tuple(((int(h[i:i+2],16)/255+.055)/1.055)**2.4 if int(h[i:i+2],16)>10 else int(h[i:i+2],16)/255/12.92 for i in(0,2,4))

def hull(pts):
    from scipy.spatial import ConvexHull
    h=ConvexHull(pts); return h
def rigid(o,rig,groups):
    """Hangs a part on the skeleton. groups: bone -> weights."""
    for b,w in groups.items():
        g=o.vertex_groups.new(name=M+b)
        for i,x in enumerate(w): x>0 and g.add([i],float(x),'REPLACE')
    m=o.modifiers.new('rig','ARMATURE'); m.object=rig; o.parent=rig
def mesh(name,v,f):
    d=bpy.data.meshes.new(name); d.from_pydata([tuple(x) for x in v],[],[tuple(x) for x in f]); d.update(); o=bpy.data.objects.new(name,d); bpy.context.scene.collection.objects.link(o); return o
def apply(o):
    dg=bpy.context.evaluated_depsgraph_get(); d=bpy.data.meshes.new_from_object(o.evaluated_get(dg)); o.modifiers.clear(); o.data=d
def shoes(body,rig,R,W,up,sole,lace,high=.105,grow=.007,thick=.026):
    """Trainers, moulded over the feet. Returns the parts and how far the ground has dropped."""
    from scipy.spatial import ConvexHull
    co=np.array([v.co for v in body.data.vertices]); out=[]
    for s in('Left','Right'):
        p=co[(co[:,2]<high)&(np.sign(co[:,0])==(1 if s=='Left' else -1))]; c=p.mean(0); toe=p[:,1].min(); heel=p[:,1].max(); ln=heel-toe
        # rounder toe box: a few extra points
        e=[]; mid=p[p[:,1]<toe+.05].mean(0)
        for a in np.linspace(-1,1,9):
            for h in(.012,.045): e.append((mid[0]+a*.040,toe-.014+.034*a*a,h))
        q=np.vstack([p,e]); h=ConvexHull(q); g=q[h.vertices]; rm={v:i for i,v in enumerate(h.vertices)}; o=mesh('shoe'+s,g,[[rm[i] for i in t] for t in h.simplices]); bm=bmesh.new(); bm.from_mesh(o.data); bmesh.ops.recalc_face_normals(bm,faces=bm.faces); bm.normal_update()
        for v in bm.verts: v.co+=v.normal*grow
        bm.to_mesh(o.data); bm.free(); m=o.modifiers.new('r','REMESH'); m.mode='VOXEL'; m.voxel_size=.0045; m=o.modifiers.new('s','SMOOTH'); m.iterations=14; m.factor=.6; apply(o)
        v=np.array([x.co for x in o.data.vertices]); 
        # dip the collar at the ankle and pinch the instep the way trainers do
        t=np.clip((v[:,1]-toe)/ln,0,1); top=np.clip((v[:,2]-.045)/.05,0,1); v[:,2]-=top*np.interp(t,[0,.25,.5,.75,1],[.012,.012,.006,.0,.0]); o.data.vertices.foreach_set('co',v.ravel()); remember(o)
        for f in o.data.polygons: f.use_smooth=True
        o.data.materials.append(up); tw=np.clip((R[s+'ToeBase'][1][1]+.01-v[:,1])/.03,0,1); rigid(o,rig,{s+'Foot':1-tw,s+'ToeBase':tw}); out.append(o)
        # sole
        b=v[v[:,2]<.03]; H=ConvexHull(b[:,:2]); r=b[H.vertices][:,:2]; k=np.linspace(0,1,73)[:-1]; d=np.r_[0,np.cumsum(np.linalg.norm(np.diff(np.vstack([r,r[:1]]),axis=0),axis=1))]; d/=d[-1]; rr=np.vstack([r,r[:1]]); r=np.c_[np.interp(k,d,rr[:,0]),np.interp(k,d,rr[:,1])]; cc=r.mean(0)
        for _ in range(3): r=(np.roll(r,1,0)+r*2+np.roll(r,-1,0))/4
        lv=[(-thick,.0),(-thick,.93),(-thick+.004,.985),(-thick*.5,1.0),(.004,1.01),(.014,.995),(.016,.96)]; V=[(*cc,-thick)]; Fc=[]; n=len(r)
        for z,sc in lv[1:]:
            lift=lambda y:max(0,(toe+.055-y))*.16
            V+=[(cc[0]+(x-cc[0])*sc*1.03,cc[1]+(y-cc[1])*sc*1.01,z+lift(y)) for x,y in r]
        for i in range(n): Fc.append((0,1+(i+1)%n,1+i))
        for L in range(len(lv)-2):
            for i in range(n): a=1+L*n+i;b2=1+L*n+(i+1)%n; Fc.append((a,b2,b2+n,a+n))
        so=mesh('sole'+s,V,Fc); remember(so)
        for f in so.data.polygons: f.use_smooth=True
        vv=np.array(V); so.data.materials.append(sole); tw=np.clip((R[s+'ToeBase'][1][1]+.01-vv[:,1])/.03,0,1); rigid(so,rig,{s+'Foot':1-tw,s+'ToeBase':tw}); out.append(so)
        # laces over the instep
        from mathutils.bvhtree import BVHTree
        tr=BVHTree.FromPolygons([tuple(x) for x in v],[tuple(f.vertices) for f in o.data.polygons]); cv=bpy.data.curves.new('lace','CURVE'); cv.dimensions='3D'; cv.bevel_depth=.0024; cv.bevel_resolution=2; cx=c[0]
        for i in range(6):
            y=toe+ln*(.30+i*.055); ax=np.interp(y,[toe,heel],[mid[0],p[p[:,1]>heel-.05].mean(0)[0]]); row=[]
            for a in np.linspace(-1,1,9):
                hit=tr.ray_cast(Vector((ax+a*.024,y+a*(.010 if i%2 else -.010),.3)),Vector((0,0,-1)))
                if hit[0]: row.append(hit[0]+hit[1]*.0012)
            sp=cv.splines.new('POLY'); sp.points.add(len(row)-1)
            for j,x in enumerate(row): sp.points[j].co=(*x,1)
        lo=bpy.data.objects.new('lace'+s,cv); bpy.context.scene.collection.objects.link(lo); dg=bpy.context.evaluated_depsgraph_get(); d2=bpy.data.meshes.new_from_object(lo.evaluated_get(dg)); bpy.data.objects.remove(lo); lo=bpy.data.objects.new('lace'+s,d2); bpy.context.scene.collection.objects.link(lo); lo.data.materials.clear(); lo.data.materials.append(lace); n_=len(d2.vertices); rigid(lo,rig,{s+'Foot':np.ones(n_)}); out.append(lo)
    return out,thick
def scarf(rig,R,cols):
    """The flag, wound round the neck and knotted at the front."""
    nk=R['Neck'][1]; rng=np.random.default_rng(4); A,B=96,40; V=[];C_=[]
    for j in range(B):
        t=j/(B-1); fold=math.sin(t*math.pi*5.2)*.010
        for i in range(A):
            a=2*math.pi*i/A; front=max(0,-math.sin(a))  # -y is the front
            r=.074+.040*math.sin(min(1,t*1.25)*math.pi*.62)+fold*(1+.5*math.sin(3*a+1.3))+.004*math.sin(7*a+9*t)
            z=.052-.088*t-.046*front**2*t+.010*math.sin(2*a+.7)*t+.004*math.sin(5*a+4*t)
            V.append((r*1.04*math.cos(a),nk[1]-.002+r*.98*math.sin(a)-.012*front,nk[2]+z)); C_.append(t)
    Fc=[(j*A+i,j*A+(i+1)%A,(j+1)*A+(i+1)%A,(j+1)*A+i) for j in range(B-1) for i in range(A)]
    # knot and two tails
    def tail(x,ln,ang,wd):
        o=len(V); m,n=26,12
        for i in range(m):
            u=i/(m-1)
            for j in range(n):
                w=(j/(n-1)-.5)*wd*(.35+.65*min(1,u*2.4)); V.append((x+math.sin(ang)*ln*u+w*math.cos(ang),nk[1]-.118-.030*math.sin(u*2.2)-.007*math.sin(j*1.5+u*4),nk[2]-.060-math.cos(ang)*ln*u+w*math.sin(ang)*.6)); C_.append(j/(n-1))
        for i in range(m-1):
            for j in range(n-1): a=o+i*n+j; Fc.append((a,a+1,a+n+1,a+n))
    tail(-.012,.17,-.30,.075); tail(.014,.13,.34,.07)
    o=len(V); 
    for i in range(12):
        for j in range(16):
            a=math.pi*i/11;b=2*math.pi*j/16; V.append((.030*math.sin(a)*math.cos(b),nk[1]-.118+.022*math.sin(a)*math.sin(b),nk[2]-.062+.026*math.cos(a)*(1+.12*math.sin(b*5)))); C_.append((i*.7+j*.02)%8/8)
    for i in range(11):
        for j in range(16): Fc.append((o+i*16+j,o+i*16+(j+1)%16,o+(i+1)*16+(j+1)%16,o+(i+1)*16+j))
    s=mesh('scarf',V,Fc); a=s.data.attributes.new('stripe','FLOAT','POINT'); a.data.foreach_set('value',np.array(C_,np.float32)); remember(s)
    for f in s.data.polygons: f.use_smooth=True
    m=mat('scarf',(1,1,1),.6,.3); n=N(m); at=n.new('ShaderNodeAttribute'); at.attribute_name='stripe'; rp=n.new('ShaderNodeValToRGB'); rp.color_ramp.interpolation='CONSTANT'; e=rp.color_ramp.elements
    K=len(cols)*2
    while len(e)<K: e.new(0)
    for i in range(K): e[i].position=i/K; e[i].color=(*lin(cols[i%len(cols)]),1)
    n.link(at.outputs['Fac'],rp.inputs[0]); X,Y,Z=n.xyz(); wv=n.math('MULTIPLY',n.math('SINE',n.math('MULTIPLY',X,2600)),n.math('SINE',n.math('MULTIPLY',Z,2600))); n.out(Base_Color=rp.outputs[0],Normal=n.bump(n.math('ADD',n.math('MULTIPLY',n.noise(38,4),3),n.math('MULTIPLY',wv,.15)),.002,.5)); s.data.materials.append(m)
    v=np.array(V); w=np.clip((v[:,2]-nk[2]-.01)/.05,0,.6); rigid(s,rig,{'Neck':w,'Spine2':1-w}); sd=s.modifiers.new('t','SOLIDIFY'); sd.thickness=.003; return s
