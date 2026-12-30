from wear import *
import os
T_=WORK+'/mpfb2/src/mpfb/data/targets/'
def have(d): return {k:v for k,v in d.items() if os.path.exists(f"{T_}{k.replace('@','l')}.target.gz") or print('no',k)}
def attr(o,name,v): a=o.data.attributes.new(name,'FLOAT','POINT'); a.data.foreach_set('value',np.asarray(v,np.float32))
def co(o): return np.array([v.co for v in o.data.vertices])
def armpos(p,R):
    """How far along the arm each point lies: 0 at the shoulder, 1 elbow, 2 wrist, below 0 on the trunk."""
    out=np.full(len(p),-1.)
    for s,sg in(('Left',1),('Right',-1)):
        A,B,D=R[s+'Arm'][1],R[s+'ForeArm'][1],R[s+'Hand'][1]; t1=((p-A)@(B-A))/((B-A)@(B-A)); t2=((p-B)@(D-B))/((D-B)@(D-B)); t=np.where(t1<1,t1,1+np.maximum(0,t2)); m=p[:,0]*sg>abs(A[0])*.86; out[m]=np.maximum(out[m],t[m])
    return out
def sleeve(o):
    g=[v.index for v in o.vertex_groups if any(v.name.endswith(x) for x in('Arm','Hand'))]; a=np.zeros(len(o.data.vertices))
    for v in o.data.vertices: a[v.index]=sum(w.weight for w in v.groups if w.group in g)
    e=np.array([e.vertices for e in o.data.edges])
    for _ in range(6): t=np.zeros_like(a); c=np.zeros_like(a); np.add.at(t,e[:,0],a[e[:,1]]); np.add.at(t,e[:,1],a[e[:,0]]); np.add.at(c,e[:,0],1); np.add.at(c,e[:,1],1); a=(a+t/np.maximum(c,1))/2
    return a
def fabric(name,cols,bump='twill',rough=.8,sheen=.05,fade=0,extra=None,scale=1.):
    """Two materials alike but for colour."""
    r=[]
    for d,c in enumerate(cols):
        m=mat(f'{name}{d}',lin(c),rough,sheen); n=N(m); X,Y,Z=n.xyz(); b=lin(c)
        base=n.mix(n.math('MULTIPLY',n.math('SUBTRACT',n.noise(13,6),.36),2,clamp=True),tuple(x*.80 for x in b),tuple(min(1,x*1.12) for x in b))
        if fade: base=n.mix(n.math('MULTIPLY',n.math('SUBTRACT',n.noise(5,5),.45),fade*3,clamp=True),base,tuple(min(1,x*2.1+.03) for x in b))
        if bump=='twill': h=n.math('SINE',n.math('MULTIPLY',n.math('ADD',n.math('ADD',X,Y),n.math('MULTIPLY',Z,1.6)),2100*scale))
        elif bump=='knit': h=n.math('MULTIPLY',n.math('SINE',n.math('MULTIPLY',n.math('ADD',X,Y),1500*scale)),n.math('SINE',n.math('MULTIPLY',Z,1500*scale)))
        else: h=n.noise(300,3)
        if extra: base=extra(n,base,d,X,Y,Z)
        n.out(Base_Color=base,Normal=n.bump(n.math('ADD',n.math('MULTIPLY',h,.35),n.math('MULTIPLY',n.noise(55,4),.9)),.0011,.5)); r.append(m)
    return r
def dress_in(o,mats): o.data.materials.clear(); o.data.materials.append(mats[0]); o['dress']=[m.name for m in mats]; return o
def ring(name,rig,R,bone,prof,wob=0,n=64,centre=None,squash=1.,axis=None,groups=None):
    """A band round a limb or the neck. prof: (radius, height) pairs."""
    c=np.array(centre if centre is not None else R[bone][1],float); ax=np.array(axis if axis is not None else (0,0,1.)); ax=ax/np.linalg.norm(ax); u=np.cross(ax,[0,1,.01]); u/=np.linalg.norm(u); w=np.cross(ax,u); V=[]
    for r,h in prof:
        for i in range(n): a=2*math.pi*i/n; q=r*(1+wob*math.sin(3*a+h*40)); V.append(c+u*q*math.cos(a)+w*q*squash*math.sin(a)+ax*h)
    k=len(prof); o=mesh(name,V,[(j*n+i,j*n+(i+1)%n,((j+1)%k)*n+(i+1)%n,((j+1)%k)*n+i) for j in range(k) for i in range(n)]); bm=bmesh.new(); bm.from_mesh(o.data); bmesh.ops.recalc_face_normals(bm,faces=bm.faces); bm.to_mesh(o.data); bm.free(); remember(o)
    for f in o.data.polygons: f.use_smooth=True
    rigid(o,rig,groups(np.array(V)) if groups else {bone:np.ones(len(V))}); return o
def start(more={},**k):
    body,rig=human(more=have(more),**k); R=rest(rig); F=fist(rig,R); W=weights(body); g=W['body']>0; drop(body,g); return body,rig,R,F,{k:v[g] for k,v in W.items()}
def jz(g): z=co(g)[:,2]; return .030+.045*np.clip((.95-z)/.8,0,1)**2
def trousers(body,R,name,top,loose,hem=1.95):
    def off(c,n): leg=max(0,min(1,(top-.06-c[2])/.75)); return .010+loose*leg
    g=garment(body,name,R,sleeve=None,leg=hem,waist_low=top,level=1,off=off); p=co(g); pin=np.clip(.035+.95*np.exp(-((p[:,2]-top)/.05)**2),0,1); return g,pin

STRONG={'torso/torso-vshape-incr':.7,'torso/torso-muscle-pectoral-incr':.5,'torso/torso-muscle-dorsi-incr':.5,'arms/@-upperarm-shoulder-muscle-incr':.4,'arms/@-upperarm-muscle-incr':.4,'arms/@-lowerarm-muscle-incr':.5,'neck/neck-scale-horiz-incr':.2}
def flag():
    """Lean and fast: a black jumpsuit, sleeves cut short, the flag for a scarf."""
    body,rig,R,F,W=start(STRONG,muscle=.9,weight=.40,height=.62,prop=1.); nk=R['Neck'][1]
    def off(c,n): leg=max(0,min(1,(0.95-c[2])/.8)); arm=max(0,(abs(c[0])-.17)/.3); return .010+.013*leg+.012*min(1,arm)+(.006 if .95<c[2]<1.2 else 0)
    suit=garment(body,'suit',R,sleeve=.92,leg=1.93,neck=((0,nk[1],nk[2]-.02),(0,-.25,1)),level=1,off=off); p=co(suit); x=np.abs(p[:,0]); z=p[:,2]; pin=np.clip(.035+.5*np.exp(-((z-1.03)/.035)**2)*(x<.25)+.9*(z>nk[2]-.09)*(x<.16),0,1)
    def trim(n,base,d,X,Y,Z):
        fr=n.math('LESS_THAN',Y,0.); ax=n.math('ABSOLUTE',X); up=n.math('GREATER_THAN',Z,.97); f=n.math('MULTIPLY',fr,up); line=n.math('MULTIPLY',n.math('LESS_THAN',n.math('ABSOLUTE',n.math('SUBTRACT',ax,.022)),.0032),f); zp=n.math('MULTIPLY',n.math('LESS_THAN',ax,.0045),f)
        belt=n.math('LESS_THAN',n.math('ABSOLUTE',n.math('SUBTRACT',Z,1.03)),.017); c=n.mix(belt,base,((.028,.030,.036),(.06,.012,.03))[d]); c=n.mix(line,c,lin(('F0EDE6','F2DDB0')[d])); n.out(Metallic=zp); return n.mix(zp,c,(.45,.45,.48))
    dress_in(suit,fabric('suit',['1B1D25','6A1838'],'twill',.7,.05,extra=trim))
    parts,th=shoes(body,rig,R,W,mat('upper',(.012,.012,.014),.42),mat('sole',(.72,.71,.68),.6),mat('lace',(.75,.74,.72),.8)); parts.append(scarf(rig,R,['EFAE17','0F6B3A','F0EEE8','16307C']))
    return dict(who='flag',body=body,rig=rig,R=R,F=F,W=W,skin='A8734F',cloth=[(suit,np.clip(pin-.015,0,1),dict(slack=1.035,bend=.05,far=np.where(z<.95,.030+.045*np.clip((.95-z)/.8,0,1)**2,np.where(x>.3,.045,.028))))],parts=parts,sole=th)

HEAVY={'torso/torso-muscle-pectoral-incr':.6,'torso/torso-muscle-dorsi-incr':.6,'torso/torso-scale-horiz-incr':.35,'torso/torso-scale-depth-incr':.3,'arms/@-upperarm-shoulder-muscle-incr':.8,'arms/@-upperarm-muscle-incr':.6,'arms/@-lowerarm-muscle-incr':.6,'neck/neck-scale-horiz-incr':.6,'neck/neck-scale-depth-incr':.5,'hands/@-hand-scale-incr':.35}
def bass():
    """Broad and heavy: a varsity jacket hanging open over a white tee, loose jeans, chunky trainers."""
    body,rig,R,F,W=start(HEAVY,muscle=.95,weight=.70,height=.60,prop=.7); nk=R['Neck'][1]; hz=float(R['LeftUpLeg'][1][2])
    tee=garment(body,'tee',R,sleeve=.55,neck=((0,nk[1],nk[2]-.035),(0,-.35,1)),waist=hz+.035,level=0,off=lambda c,n:.012); s=tee.modifiers.new('sm','CORRECTIVE_SMOOTH'); s.iterations=8; s.use_only_smooth=False; dress_in(tee,fabric('tee',['E6E4E0','1B1D25'],'knit',.85)); s=tee.modifiers.new('t','SOLIDIFY'); s.thickness=.002; s.offset=1
    j=garment(body,'jacket',R,sleeve=1.93,neck=((0,nk[1],nk[2]-.012),(0,-.25,1)),waist=hz+.015,opening=-.035,level=1,off=lambda c,n:.030+(.012 if abs(c[0])>.25 else 0))
    p=co(j); a=armpos(p,R); attr(j,'arm',a); wa=sleeve(j); attr(j,'sleeve',wa); x=np.abs(p[:,0]); z=p[:,2]
    edge=(p[:,1]<nk[1]-.03)&(x<.13); pin=np.clip(.05+.9*(z>nk[2]-.075)*(x<.19)+.12*edge+.45*np.exp(-((z-hz-.02)/.03)**2)*(wa<.5)+.5*(a>1.86),0,1)
    def trim(n,base,d,X,Y,Z):
        at=n.new('ShaderNodeAttribute'); at.attribute_name='arm'; A=at.outputs['Fac']; at2=n.new('ShaderNodeAttribute'); at2.attribute_name='sleeve'; SL=at2.outputs['Fac']; slv=n.math('GREATER_THAN',SL,.5); trunk=n.math('LESS_THAN',SL,.5); c=n.mix(slv,base,lin(('1B2238','D9D2C0')[d])); cuff=n.math('MAXIMUM',n.math('GREATER_THAN',A,1.80),n.math('MULTIPLY',trunk,n.math('LESS_THAN',Z,hz+.075))); c=n.mix(cuff,c,lin(('191E33','15171F')[d]))
        k=n.math('MAXIMUM',n.math('LESS_THAN',n.math('ABSOLUTE',n.math('SUBTRACT',A,1.86)),.014),n.math('MULTIPLY',trunk,n.math('LESS_THAN',n.math('ABSOLUTE',n.math('SUBTRACT',Z,hz+.048)),.005))); c=n.mix(k,c,lin(('E9E2D0','E9E2D0')[d]))
        # a chenille letter on the chest: B
        u=n.math('SUBTRACT',X,.125); v=n.math('SUBTRACT',Z,1.345); fr=n.math('LESS_THAN',Y,-.02); L=n.math
        def box(cx,cz,w,h): return L('MULTIPLY',L('LESS_THAN',L('ABSOLUTE',L('SUBTRACT',u,cx)),w),L('LESS_THAN',L('ABSOLUTE',L('SUBTRACT',v,cz)),h))
        g=box(-.020,0,.007,.036)
        for q in(box(.0,.030,.022,.006),box(.0,.0,.022,.006),box(.0,-.030,.022,.006),box(.021,.0155,.006,.0105),box(.021,-.0155,.006,.0105)): g=L('MAXIMUM',g,q)
        return n.mix(L('MULTIPLY',g,fr),c,lin(('A8202C','E9E2D0')[d]))
    dress_in(j,fabric('jacket',['E2DAC6','2E5C4C'],'wool',.85,.25,extra=trim))
    je,pj=trousers(body,R,'jeans',hz+.075,.030); dress_in(je,fabric('jeans',['2A4260','5E5140'],'twill',.8,.05,fade=.5))
    parts,th=shoes(body,rig,R,W,mat('upper',lin('E4E2DC'),.45),mat('sole',lin('C9C9CC'),.6),mat('lace',lin('F4F4F2'),.8),grow=.010,thick=.030)
    col=ring('collar',rig,R,'Neck',[(.088,-.030),(.100,-.022),(.100,.010),(.094,.020),(.085,.016),(.083,-.010)],centre=nk+np.array([0,.004,-.012]),squash=1.02,axis=(0,-.32,1),groups=lambda v:{'Spine2':np.full(len(v),.7),'Neck':np.full(len(v),.3)}); dress_in(col,fabric('rib',['191E33','15171F'],'twill',.9)); parts+=[tee,col]
    f=R['LeftForeArm'][1];h=R['LeftHand'][1]; w=ring('watch',rig,R,'LeftForeArm',[(.036,-.012),(.040,-.010),(.040,.010),(.036,.012)],centre=h+(f-h)*.05,axis=h-f); dress_in(w,[mat('steel',(.6,.6,.62),.25,metal=1)]*2); parts.append(w)
    return dict(who='bass',body=body,rig=rig,R=R,F=F,W=W,skin='7C5540',cloth=[(j,np.clip(pin-.03,0,1),dict(clear=.019,slack=1.03,bend=.16,far=np.where(wa>.5,.045,.05+.05*np.clip((1.25-z)/.3,0,1)))),(je,pj*.9,dict(slack=1.045,bend=.09,far=jz(je)))],parts=parts,sole=th)

LEAN={'torso/torso-vshape-incr':.3,'arms/@-lowerarm-muscle-incr':.3}
def red():
    """Slim and loose, in a red puffer that is far too big for him."""
    body,rig,R,F,W=start(LEAN,muscle=.68,weight=.36,height=.60,prop=.9); nk=R['Neck'][1]; hz=float(R['LeftUpLeg'][1][2])
    q=garment(body,'puffer',R,sleeve=1.9,neck=((0,nk[1],nk[2]-.004),(0,-.25,1)),waist=hz-.055,level=2,smooth=14,off=lambda c,n:.020+.012*max(0,min(1,(hz+.2-c[2])/.15)))
    p=co(q); a=armpos(p,R); al=np.where(a<1,a,1+(a-1)*.95); band=np.where(a>0,al/.24,(p[:,2]-hz+.055)/.074); k=np.abs(np.sin(math.pi*band)); n=np.array([v.normal for v in q.data.vertices]); mid=np.exp(-(p[:,0]/.012)**2)*(p[:,1]<nk[1]); t=np.clip((a+.25)/.35,0,1); amp=(.024*(1-t)+.020*t)*(1-.75*mid)
    end=np.clip((p[:,2]-hz+.05)/.03,.3,1)*np.where(a>1.8,np.clip((1.92-a)/.1,.1,1),1); p=p+n*(amp*k**.55*end)[:,None]; q.data.vertices.foreach_set('co',p.ravel()); remember(q); attr(q,'seam',np.clip(1-k*4,0,1)); sk=q.shape_key_add(name='rest'); sk=q.shape_key_add(name='puff'); sk.data.foreach_set('co',(p+n*(.055*np.clip(k**.5,.2,1)*end)[:,None]).ravel().astype(np.float32)); sk.value=0; s=q.modifiers.new('sm','CORRECTIVE_SMOOTH'); s.iterations=10; s.use_only_smooth=False; s.factor=.6; bpy.context.view_layer.objects.active=q
    r=[]
    for d,c in enumerate(['B8121F','1B52B4']):
        m=mat(f'nylon{d}',lin(c),.46,.0,.4); n=N(m); X,Y,Z=n.xyz(); at=n.new('ShaderNodeAttribute'); at.attribute_name='seam'; ax=n.math('ABSOLUTE',X); zp=n.math('MULTIPLY',n.math('LESS_THAN',ax,.0055),n.math('LESS_THAN',Y,0.)); b=lin(c)
        cr=n.math('ADD',n.math('MULTIPLY',n.noise(26,5,.6),1.),n.math('MULTIPLY',at.outputs['Fac'],n.math('MULTIPLY',n.noise(90,3),1.3))); col_=n.mix(n.math('MULTIPLY',at.outputs['Fac'],.6),b,tuple(x*.45 for x in b)); n.out(Base_Color=n.mix(zp,col_,(.03,.03,.035)),Coat_Weight=.06,Coat_Roughness=.35,Normal=n.bump(cr,.012,.6)); r.append(m)
    dress_in(q,r); parts=[q]
    pr=[(.096+.022*math.cos(t),.014+.024*math.sin(t)) for t in np.linspace(0,2*math.pi,18)[:-1]]; col=ring('collar',rig,R,'Neck',pr,wob=.03,centre=nk+np.array([0,.006,-.012]),squash=1.0,axis=(0,-.30,1),groups=lambda v:{'Spine2':np.full(len(v),.75),'Neck':np.full(len(v),.25)}); attr(col,'seam',np.zeros(len(col.data.vertices))); dress_in(col,r); parts.append(col)
    for s in('Left','Right'):
        f=R[s+'ForeArm'][1];h=R[s+'Hand'][1]; c=ring('cuff'+s,rig,R,s+'ForeArm',[(.034,-.014),(.040,-.012),(.041,.012),(.034,.016)],centre=h+(f-h)*.07,axis=h-f); dress_in(c,fabric('cuff'+s,['7E0C15','123A80'],'twill',.9)); parts.append(c)
    hem=co(q); je,pj=trousers(body,R,'jeans',hz+.06,.016); dress_in(je,fabric('jeans',['8F7C67','C9BDA6'],'twill',.85,.05,fade=.3))
    sh,th=shoes(body,rig,R,W,mat('upper',lin('E8E6E2'),.4),mat('sole',lin('F2F0EC'),.55),mat('lace',lin('B8121F'),.8)); parts+=sh
    return dict(who='red',body=body,rig=rig,R=R,F=F,W=W,skin='A87453',cloth=[(je,pj*.9,dict(slack=1.045,bend=.08,far=jz(je)))],parts=parts,sole=th)

def dress(c):
    """Splits what is seen of the body from what the cloth rests on."""
    from mathutils.bvhtree import BVHTree
    b=c['body']; solid=copy(b,'solid'); tr=BVHTree.FromPolygons([tuple(v.co) for v in b.data.vertices],[tuple(f.vertices) for f in b.data.polygons])
    c['hang']=[]
    for g,pin,kw in c['cloth']:
        deep=np.array([tr.find_nearest(v.co)[3] or .01 for v in g.data.vertices]); clear=kw.pop('clear',.004); c['hang'].append((g,pin,np.maximum(.001,deep-clear),kw))
    solid.hide_render=True; solid.hide_viewport=True; b.data.materials.clear(); b.data.materials.append(skin(lin(c['skin']))); remember(b)
    for f in b.data.polygons: f.use_smooth=True
    nz=c['R']['Neck'][1][2]; W=c['W']; z=np.array([v.co.z for v in b.data.vertices]); headw=W['Head']; hd=copy(b,'headshade'); drop(hd,headw>.35); hd.visible_camera=False
    so=copy(b,'socks'); drop(so,(z<.19)&(z>.03)); so.data.materials.append(mat('sock',(.02,.02,.022) if c['who']!='red' else (.7,.7,.68),.9)); so.modifiers.new('s','SUBSURF').render_levels=1
    sub=b.modifiers.new('s','SUBSURF'); sub.levels=0; sub.render_levels=1
    hands=sum(v for k,v in W.items() if 'Hand' in k); fore=W['LeftForeArm']+W['RightForeArm']; arm=W['LeftArm']+W['RightArm']; keep=(hands>.05)|((z>nz-.07)&(headw<.6))
    if c['who']=='flag': keep|=(fore>.05)|((arm>.5)&(z<nz-.2))
    drop(b,keep); c['solid']=solid
