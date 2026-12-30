"""film.py who move,move,... outdir : simulates the cloth and renders each picture in both outfits."""
import cast,json; from cast import *
import book
who,moves,out=sys.argv[1],sys.argv[2],sys.argv[3]; ONLY=[int(x) for x in os.environ['ONLY'].split(',')] if 'ONLY' in os.environ else None; SPP=int(os.environ.get('SPP','12'))
PX=float(os.environ.get('PX','1.8')); U=165.; W,H_=2.75,2.75; NEAR=.012; res=round(W*U*PX); os.makedirs(out,exist_ok=True)
BK={w:book.build(w) for w in who.split(',')}; s=bpy.context.scene; LIST=sorted(((w,n) for w in BK for n in (BK[w].m if moves=='all' else moves.split(','))),key=lambda q:(q[1] not in('idle','jab','walk'),-len(BK[q[0]].m[q[1]])))
for who,name in LIST:
    try: os.mkdir(f'{out}/{who}_{name}.lock')
    except FileExistsError: continue
    k=BK[who]
    T0=time.time(); bpy.ops.wm.read_factory_settings(use_empty=True); s=bpy.context.scene; bpy.ops.preferences.addon_enable(module='bl_ext.user_default.mpfb'); s.render.fps=60
    c=getattr(cast,who)(); dress(c); rig=c['rig']; R=c['R']; q=k.m[name]; n=len(q); loops=name in k.cyc and name!='win'; pics,at=book.keep(k,name,NEAR); two=pics[::2]; at2=[i//2 for i in at]
    D=q.R(); class_=type('T',(),{})(); class_.R=R; class_.hip=q.h; class_.rot={b:np.einsum('nij,jk->nik',D[:,i],F0@R[b][0]) for i,b in enumerate(book.BONES)}
    PRE=26; reps=2 if loops and n<90 else 1; last=PRE+n*reps; Q={}
    shut,point=k.grip.get(name,(np.ones((n,2)),False)); hold={}
    def F(t):
        o={}
        for i,x in enumerate(('Left','Right')):
            g=round(float(shut[t,i]),2)
            if g not in hold: hold[g]=fist(rig,R,g,point)
            o.update({b:v for b,v in hold[g].items() if b.startswith(x)})
        return o if name in k.grip else c['F']
    key(rig,class_,0,1,F(0),Q); key(rig,class_,0,PRE,F(0),Q)
    for r in range(reps):
        for t in range(n): key(rig,class_,t,PRE+r*n+t,F(t),Q)
    import drape; hung=[]
    for g,pin,deep,kw in c['hang']:
        o=g.copy(); o.data=g.data.copy(); o.modifiers.clear(); o.parent=None; o.vertex_groups.clear(); s.collection.objects.link(o); g.hide_render=True; g['dress']=[]; hung.append((g,o,drape.Drape(g,pin,deep,**kw)))
        so=o.modifiers.new('thick','SOLIDIFY'); so.thickness=.003; so.offset=1; sb=o.modifiers.new('sub','SUBSURF'); sb.levels=0; sb.render_levels=1
    if name=='puff':
        sk=bpy.data.objects['puffer'].data.shape_keys.key_blocks['puff']
        for t,v in((0,0),(3,.5),(6,1.),(29,1.),(40,0)): sk.value=v; sk.keyframe_insert('value',frame=PRE+t)
    s.frame_start=1; s.frame_end=last; cam=world((res,res),SPP); s.cycles.adaptive_threshold=float(os.environ.get('AT','.06')); s.cycles.max_bounces=int(os.environ.get('MB','5')); cam.data.ortho_scale=W; cam.location.z=H_/2-.35; X0=-W/2; Z1=H_-.35; meta=dict(name=name,n=n,cyc=k.cyc.get(name,0),at=at,at2=at2,pics=pics,two=two,px=PX,u=U,frames={}); dressed=[o for o in s.objects if o.get('dress')]
    if 'FRACT' in os.environ: ONLY=[pics[min(len(pics)-1,round(float(x)*(len(pics)-1)))] for x in os.environ['FRACT'].split(',')]
    for f in range(1,last+1):
        s.frame_set(f); t=f-PRE-n*(reps-1); dg=bpy.context.evaluated_depsgraph_get()
        for g,o,dr in hung:
            e=g.evaluated_get(dg).data; x=np.empty(len(e.vertices)*3,np.float32); e.vertices.foreach_get('co',x); x=x.reshape(-1,3); W4=np.array(g.matrix_world); y=dr.go(x@W4[:3,:3].T+W4[:3,3]); 
            if t in pics: o.matrix_world=Matrix.Identity(4); o.data.vertices.foreach_set('co',y.ravel().astype(np.float32)); o.data.update()
        if t not in pics or (ONLY and t not in ONLY): continue
        P=lambda b:(rig.matrix_world@rig.pose.bones[M+b].matrix); hb=P('Head'); u=hb.to_3x3()@Vector((0,1,0)); hc=hb.translation+u*.118; hands=[P(x+'HandMiddle1').translation for x in('Left','Right')]
        fr=dict(head=[hc[0],hc[2],math.degrees(math.atan2(u[0],u[2]))],near=[hands[1][0],hands[1][2]],far=[hands[0][0],hands[0][2]]); close=any((P(b).translation-hc).xz.length<.42 and P(b).translation.y<hc.y-.06 for b in('LeftHand','RightHand','LeftHandMiddle3','RightHandMiddle3','LeftForeArm','RightForeArm','LeftFoot','RightFoot','LeftToeBase','RightToeBase')); fr['front']=close
        for d in((0,1) if t in two and 'FRACT' not in os.environ else (0,)):
            for o in dressed: o.data.materials[0]=bpy.data.materials[o['dress'][d]]
            J_=book.Seq(q.b,q.q[t:t+1],q.h[t:t+1]).fk()[0]; s.render.use_border=True; s.render.use_crop_to_border=False; s.render.border_min_x=max(0,(J_[:,0].min()-.30-X0)/W); s.render.border_max_x=min(1,(J_[:,0].max()+.30-X0)/W); s.render.border_max_y=min(1,1-(Z1-J_[:,2].max()-.30)/H_); s.render.border_min_y=max(0,1-(Z1-J_[:,2].min()+.24)/H_); cam.data.clip_end=100; s.render.filepath=f'{out}/{who}{d}_{name}_{t}.png'; bpy.ops.render.render(write_still=True)
            if close:
                r=.25; s.render.use_border=True; s.render.use_crop_to_border=False; s.render.border_min_x=max(0,(hc[0]-r-X0)/W); s.render.border_max_x=min(1,(hc[0]+r-X0)/W); s.render.border_max_y=min(1,1-(Z1-hc[2]-r)/H_); s.render.border_min_y=max(0,1-(Z1-hc[2]+r)/H_); cam.data.clip_end=8+hc[1]-.085; s.render.filepath=f'{out}/{who}{d}_{name}_{t}_f.png'; bpy.ops.render.render(write_still=True)
        meta['frames'][t]=fr
    json.dump(meta,open(f'{out}/{who}_{name}.json','w')); print('DONE',SPP,who,name,len(pics),len(two),'of',n,round(time.time()-T0),'s',flush=True)
