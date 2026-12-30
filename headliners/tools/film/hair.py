"""Golden hair for Z Mode, one for each head: spikes that stand on the hairline and hide the hair below. hair.py outdir"""
import sys; from wear import *
import random
# in pixels of a head 600 tall: width, middle and half width of the skull, height of the brow line's middle, how far it sinks at the temples, how much the head leans
HEADS=dict(flag=(420,215,176,128,120,0),bass=(481,258,196,84,150,4),red=(459,232,190,150,60,8))
def lock(root,way,long,thick,bend,rng,root_=.45):
    """One spike: a flat, curved, tapering strand."""
    n,m=18,16; way=Vector(way).normalized(); side=way.cross(Vector((0,-1,0))).normalized(); front=side.cross(way).normalized(); P=[]; tone=rng.random()
    for i in range(n+1):
        t=i/n; c=Vector(root)+way*(long*t)+side*(bend*long*t*t)+front*(.10*long*t*(1-t)); r=thick*min(root_+t*4.2,1.)*(1-t)**.92
        for j in range(m): a=2*math.pi*j/m; P.append(c+side*(r*math.cos(a)*(1+.07*math.cos(3*a+tone*9)+.04*math.cos(7*a+tone*5)))+front*(.5*r*math.sin(a)))
    F=[(i*m+j,i*m+(j+1)%m,(i+1)*m+(j+1)%m,(i+1)*m+j) for i in range(n) for j in range(m)]; me=bpy.data.meshes.new('lock'); me.from_pydata(P,[],F); me.update(); u=me.attributes.new('along','FLOAT','POINT'); u.data.foreach_set('value',[i/n for i in range(n+1) for _ in range(m)]); w=me.attributes.new('round','FLOAT','POINT'); w.data.foreach_set('value',[math.cos(2*math.pi*j/m) for _ in range(n+1) for j in range(m)])
    for f in me.polygons: f.use_smooth=True
    o=bpy.data.objects.new('lock',me); bpy.context.scene.collection.objects.link(o); s=o.modifiers.new('s','SUBSURF'); s.render_levels=1; return o
def gold():
    m=mat('gold',(.95,.60,.08),.38); n=N(m); al=n.new('ShaderNodeAttribute',attribute_name='along').outputs['Fac']; ro=n.new('ShaderNodeAttribute',attribute_name='round').outputs['Fac']; rnd=n.new('ShaderNodeObjectInfo').outputs['Random']
    v=n.new('ShaderNodeCombineXYZ')
    for i,x in enumerate((n.math('ADD',n.math('MULTIPLY',ro,9.),n.math('MULTIPLY',rnd,60.)),n.math('MULTIPLY',al,1.6),0.)): 
        if x: n.link(x,v.inputs[i])
    st=n.noise(1.,5,.62,vec=v.outputs[0]); hi=n.math('MULTIPLY',n.math('SUBTRACT',st,.36),3.2,clamp=True); c=n.mix(al,(.62,.27,.006),(1.,.70,.09)); c=n.mix(hi,n.mix(.55,c,(.42,.14,.002)),c); n.out(Base_Color=c,Normal=n.bump(st,.02,.55)); n.p.inputs['Emission Color'].default_value=(1.,.55,.05,1); n.p.inputs['Emission Strength'].default_value=.10; return m
if __name__=='__main__':
    out=sys.argv[1]
    for who,(wd,mx,hw,top,sink,roll) in HEADS.items():
        if len(sys.argv)>2 and who not in sys.argv[2:]: continue
        clean(); rng=random.Random(5); k=1/300; W_,H_=900,900; G=gold(); X=lambda x:(x-mx)*k
        Z=lambda y:(300-y)*k; roll=math.radians(roll)
        # up the skull from the front: height, how many, length, thickness, depth
        for up,num,long,thick,y in ((.80,6,1.0,.27,.50),(.50,7,.94,.25,.22),(.22,8,.78,.19,.0),(.02,11,.46,.115,-.18),(-.03,15,.30,.085,-.27)):
            for i in range(num):
                big=rng.uniform(.80,1.22); a=max(-.9,min(.9,-1+2*(i+.5)/num+rng.uniform(-.06,.06))); hx=a*hw*k*(1-.12*max(0,up)); base=Z(top)-abs(a)**2.6*sink*k*(1-.45*max(0,up))+up*.20; ang=a*.92+rng.uniform(-.16,.16)+.16
                o=lock((hx,y,base-.09),(math.sin(ang),-.06-.20*(1-up),math.cos(ang)),long*(1-.34*abs(a)**1.5)*big,thick*(.6+.4*big),rng.uniform(.02,.22)*(-1 if a>.1 else 1),rng,.45 if up>.1 else .08); o.data.materials.append(G)
        for a,l,b,w in((-.34,.52,.34,.10),(.20,.46,-.28,.085)):  # strands that fall over the brow
            o=lock((a*hw*k,-.30,Z(top)+.20),(.34 if a<0 else -.22,-.25,-1),l,w,b,rng,.1); o.data.materials.append(G)
        for o in bpy.data.objects:
            if o.name.startswith('lock'): o.matrix_world=Matrix.Rotation(roll,4,'Y')@o.matrix_world
        cam=world((W_,H_),40); s=bpy.context.scene; s.view_settings.view_transform='Standard'; s.view_settings.look='None'; s.view_settings.exposure=-.55; cam.data.ortho_scale=W_*k; cam.location=(0,-8,.75); s.render.use_border=False; s.render.filepath=f'{out}/gold_{who}.png'; bpy.ops.render.render(write_still=True)
