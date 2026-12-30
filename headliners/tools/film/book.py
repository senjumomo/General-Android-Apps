"""Every move of every fighter, one tick a frame."""
from motion import *
from scipy.interpolate import PchipInterpolator
YAW=-16
def ch(keys,n):
    """Numbers set at certain ticks, eased between."""
    t=np.array([k for k,_ in keys],float); v=np.array([np.atleast_1d(x) for _,x in keys],float)
    if len(t)==1: return np.repeat(v,n,0)
    return PchipInterpolator(t,v,axis=0,extrapolate=False)(np.clip(np.arange(n),t[0],t[-1]))
def act(s,hands={},feet={},lean={},hip=None,bend={}):
    """hands, feet: side -> [(tick, weight, (x,y,z))]. lean: bone -> [(tick,(roll,pitch,yaw))]. hip: [(tick,(x,y,z))] added on."""
    n=len(s); o=s
    if hip: o=o.copy(); o.h=o.h+ch(hip,n)
    if lean: o=o.lean({b:ch(k,n) for b,k in lean.items()})
    for side,k in feet.items(): o=o.reach(side+'Foot',ch([(t,p) for t,_,p in k],n),np.clip(ch([(t,w) for t,w,_ in k],n)[:,0],0,1),bend.get(side+'Foot'))
    for side,k in hands.items(): o=o.reach(side+'Hand',ch([(t,p) for t,_,p in k],n),np.clip(ch([(t,w) for t,w,_ in k],n)[:,0],0,1),bend.get(side+'Hand'))
    return o
def calm(s,a,b):
    """Between two ticks the trunk and arms drift from one pose to the other and only the legs go on boxing."""
    n=b-a+1; w=ease(np.arange(n)/(n-1)); o=s.copy(); o.q[a:b+1]=np.where(np.isin(np.arange(J),UP)[None,:,None],Seq.mix(s.hold(a,n),s.hold(b,n),w).q,s.q[a:b+1]); return o
class Book:
    def __init__(s,who): s.who=who; s.b=Body(who); s.m={}; s.cyc={}; s.grip={}; getattr(s,who)(); s.zed()
    def cut(s,name,a,b,**k): return take(s.b,name,a,b,**k)
    def strike(s,name,imp,limb,su,ac,rec,back,on,ret,mirror=False,fade=.5,keep=False,at=None,stay=.35,grounded=True,out=None):
        """A recorded blow whose far point, frame imp, comes just as the move turns active. back, on, ret: how many recorded frames of wind-up, follow-through and return are used."""
        a=imp-back; c=s.cut(name,a,imp+on+ret+2,face=limb,at=at or imp,mirror=mirror,step=1); n=su+ac+rec; I0=back
        s_=c.time([(0,0),(su,I0),(su+ac*stay,I0+on*.25),(su+ac,I0+on),(n-1,I0+on+ret)],n); s_=s_.centre()
        return s.home(s_,round(su*fade),round(rec*.62),grounded)
    def home(s,q,i,o,grounded=True,to=None):
        """Leaves from the guard and comes back to it."""
        n=len(q); g=s.guard.hold(0,n); e=(to or s.guard).hold(0,n); t=np.arange(n)
        if i>0: q=Seq.mix(g,q,ease((t+1)/(i+1)))
        if o>0: q=Seq.mix(q,e,ease((t-(n-o))/(o-1)))
        return q.flat(.8).ground(smooth=1) if grounded else q
    def low(s,name,a,b,mirror,deep): c=s.cut(name,a,b,mirror=mirror,face='chest'); return c.pick(int(np.argmin(c.h[:,2]))).centre()
    # ---- what all three do much alike
    def common(s,crouch,spread=0.):
        g=s.guard; b=s.b; s.squat=crouch.flat().ground(smooth=0); q=s.squat; n=10
        s.m['crouch']=Seq.mix(g.hold(0,n),q.hold(0,n),ease((np.arange(n)+1)/n)).flat(.7).ground(smooth=0)
        # leaving the ground, the top, and coming down: 41 ticks for the jump's 40
        j=s.cut('13_42',160,268,face='hips',step=1); k=j.time([(0,8),(7,28),(20,52),(33,76),(40,96)],41).centre(); k=Seq.mix(k,g.hold(0,41),.85,UP); k.h[:]=g.h[0]; k.h[:,2]+=ch([(0,-.06),(8,.03),(30,.0),(40,-.07)],41)[:,0]; hx=float(g.h[0,0])
        k=act(k,feet={'Left':[(0,.2,(hx+.18,.10,.14)),(9,1,(hx+.22,.11,.36)),(22,1,(hx+.20,.11,.42)),(33,.9,(hx+.20,.11,.20)),(40,.5,(hx+.20,.11,.12))],'Right':[(0,.2,(hx-.16,-.11,.14)),(9,1,(hx-.30,-.12,.30)),(22,1,(hx-.34,-.12,.34)),(33,.9,(hx-.22,-.12,.18)),(40,.5,(hx-.18,-.12,.12))]},bend={'LeftFoot':(1,.2,.2),'RightFoot':(1,-.2,-.1)},lean={'Hips':[(0,(0,8,0)),(20,(0,-2,0)),(40,(0,8,0))]})
        s.jump=k; s.m['jump']=k
        # struck: the head goes first, the body after it
        n=22; w=lambda *v:[(t,x) for t,x in v]
        s.m['hurt']=act(g.hold(0,n),lean={'Spine':w((0,(0,-9,-6)),(3,(6,-30,-22)),(11,(3,-16,-12)),(21,(0,-1,0))),'Neck':w((0,(0,-14,-8)),(3,(0,-24,-14)),(9,(0,4,-4)),(21,(0,0,0)))},hip=w((0,(-.03,0,0)),(4,(-.14,0,-.05)),(12,(-.10,0,-.03)),(21,(0,0,0))),hands={'Left':[(0,.3,(.42,.16,1.18)),(4,.8,(.50,.22,1.10)),(21,0,(.4,.1,1.3))],'Right':[(0,.3,(.10,-.30,1.12)),(4,.8,(.02,-.42,1.06)),(21,0,(.2,-.2,1.2))]},feet={'Right':[(0,0,(-.35,-.15,.1)),(5,.9,(-.46,-.16,.10)),(13,.9,(-.46,-.16,.10)),(21,0,(-.35,-.15,.10))]}).flat(.6).ground(smooth=1)
        s.m['hurtLow']=act(q.hold(0,n),lean={'Spine':w((0,(0,-8,-6)),(3,(3,-20,-14)),(21,(0,-1,0))),'Neck':w((0,(0,-12,-8)),(3,(0,-22,-12)),(21,(0,0,0)))},hip=w((0,(-.02,0,0)),(4,(-.07,0,0)),(21,(0,0,0)))).ground(smooth=1)
        # off his feet, then the floor, then up
        f=s.cut('90_18',70,190,face='chest',step=1); f=f.time([(0,2),(8,22),(20,46),(27,60)],28); f=Seq.mix(s.m['hurt'].hold(3,28),f,ease((np.arange(28)+2)/9)); f=act(f,lean={'Head':[(0,(0,0,0)),(27,(0,14,0))]},feet={'Right':[(0,0,(.3,-.12,.5)),(8,.5,(.50,-.14,.75)),(20,.7,(.72,-.14,.62)),(27,.3,(.80,-.12,.4))]}); s.lay(f); s.m['fall']=f
        d=s.cut('90_18',134,260,face='chest',step=1); d=d.time([(0,0),(8,20),(22,70)],23).centre(); d=Seq.mix(d.hold(22,23),d,1-ease((np.arange(23)-3)/12)); d=act(d,lean={'Head':[(0,(0,16,0)),(22,(0,6,0))]},hip=[(0,(0,0,0)),(4,(0,0,.07)),(9,(0,0,0)),(22,(0,0,0))],feet={'Right':[(0,.6,(.62,-.12,.46)),(6,.6,(.66,-.12,.30)),(12,.9,(.50,-.13,.10)),(22,.9,(.48,-.13,.10))]}); s.lay(d,[(0,0),(4,.05),(8,0),(11,.012),(14,0)]); s.m['down']=d
        r=s.cut('140_08',300,700,face='chest',step=1); r=r.time([(0,20),(6,205),(12,268),(19,350)],20).centre(); r=Seq.mix(d.hold(22,20),r,ease((np.arange(20)+1)/5)); r=Seq.mix(r,q.hold(0,20),ease((np.arange(20)-8)/5)); r=Seq.mix(r,g.hold(0,20),ease((np.arange(20)-12)/7)); s.lay(r); s.m['rise']=r
        h=act(g.hold(0,24),lean={'Spine':[(0,(3,-10,4)),(12,(-4,-14,-4)),(23,(3,-10,4))],'Neck':[(0,(0,-10,6)),(12,(0,-4,-8)),(23,(0,-10,6))]},hands={x:[(0,1,(.30,.09*y,1.38)),(23,1,(.30,.09*y,1.38))] for x,y in(('Left',1),('Right',-1))},feet={'Left':[(0,1,(.12,.1,.26)),(12,1,(-.02,.12,.30)),(23,1,(.12,.1,.26))],'Right':[(0,1,(-.12,-.1,.30)),(12,1,(.06,-.12,.24)),(23,1,(-.12,-.1,.30))]}); h.h[:]=g.h[0]; s.m['held']=h; s.cyc['held']=1
        # beaten on points
        n=70; c=s.cut('79_71',230,370,face='chest',step=1).time([(0,0),(69,139)],n).centre(); c=Seq.mix(g.hold(0,n),c,ease((np.arange(n)+1)/26)); s.m['lose']=c.flat().ground()
        # taking hold, and the throw over the hip
        n=27; gr=act(g.hold(0,n),lean={'Spine':[(0,(0,4,0)),(5,(0,14,10)),(9,(0,14,10)),(26,(0,0,0))]},hip=[(0,(0,0,0)),(5,(.10,0,-.05)),(9,(.10,0,-.05)),(26,(0,0,0))],hands={'Left':[(0,.2,(.5,.14,1.3)),(4,1,(.74,.13,1.36)),(9,1,(.70,.10,1.34)),(26,0,(.5,.1,1.3))],'Right':[(0,.2,(.4,-.2,1.25)),(4,1,(.72,-.12,1.34)),(9,1,(.68,-.08,1.32)),(26,0,(.4,-.1,1.3))]}); s.m['grab']=gr.flat(.7).ground()
        n=24; th=act(g.hold(0,n),lean={'Spine':[(0,(0,12,10)),(8,(0,-8,20)),(16,(0,-18,24)),(23,(0,22,-20))]},hip=[(0,(.10,0,-.05)),(8,(.04,0,-.14)),(17,(.02,0,.02)),(23,(.14,0,-.05))],hands={'Left':[(0,1,(.66,.12,1.32)),(8,1,(.50,.16,1.46)),(17,1,(.40,.16,1.86)),(23,1,(.80,.16,1.35))],'Right':[(0,1,(.64,-.10,1.30)),(8,1,(.48,-.12,1.42)),(17,1,(.36,-.12,1.84)),(23,1,(.78,-.12,1.30))]}); s.m['throw']=th.flat(.7).ground()
        # low spinning kick: down on one leg, the other scythes round
        n=31; sw=act(q.hold(0,n),lean={'Spine':[(0,(0,4,6)),(7,(0,16,26)),(12,(-10,-6,-34)),(30,(0,0,0))],'Hips':[(0,(0,0,10)),(8,(0,-8,-20)),(12,(0,-8,-34)),(30,(0,0,0))]},hip=[(0,(0,0,-.02)),(8,(-.06,0,-.06)),(12,(-.06,0,-.06)),(30,(0,0,0))],feet={'Right':[(0,0,(-.40,-.2,.1)),(4,1,(-.20,-.55,.14)),(8,1,(.86,-.34,.13)),(12,1,(.90,.02,.13)),(18,.9,(.30,-.36,.12)),(30,0,(-.35,-.2,.1))]},hands={'Left':[(0,0,(.3,.3,.9)),(8,.8,(-.04,.42,.95)),(13,.8,(-.04,.42,.95)),(30,0,(.3,.3,.9))],'Right':[(0,0,(.3,-.2,.9)),(8,.8,(-.32,-.34,.62)),(13,.8,(-.32,-.34,.62)),(30,0,(.3,-.2,.9))]}); s.m['sweep']=sw.ground()
        # in the air: a punch down, legs tucked
        n=45; a=s.jump.time([(0,16),(44,32)],n); a=act(a,lean={'Spine':[(0,(0,0,-22)),(5,(0,20,28)),(16,(0,18,24)),(44,(0,6,0))]},hands={'Right':[(0,.5,(-.10,-.34,1.40)),(3,1,(.05,-.32,1.42)),(6,1,(.68,-.06,1.02)),(18,1,(.66,-.06,1.02)),(44,.2,(.4,-.1,1.2))]}); s.m['airpunch']=a
    def lay(s,q,up=None):
        """Lets a falling or lying body rest on whatever part is lowest."""
        P=q.fk(); th={'Hips':.115,'Spine1':.12,'Spine2':.13,'Head':.06,'LeftArm':.07,'RightArm':.07,'LeftForeArm':.05,'RightForeArm':.05,'LeftHand':.04,'RightHand':.04,'LeftLeg':.06,'RightLeg':.06}; z=np.min([P[:,I[b],2]-t for b,t in th.items()],0); z=np.minimum(z,q.soles(P=P)[...,2].min((1,2))); q.h[:,2]-=z-(ch(up,len(q))[:,0] if up else 0)
    def stepping(s,fwd,cycle,speed,lift,name):
        """The boxer's step: one foot goes, the other follows, and neither slides. speed: metres a tick."""
        n=cycle; g=s.guard; P=g.fk()[0]; t=np.arange(n)/n; o=g.hold(0,n); D=speed*n*fwd
        def foot(x,ph): 
            u=(t+ph)%1; a=.42; p=np.where(u<a,-.5+ease(u/a),.5-(u-a)/(1-a)); up=np.where(u<a,np.sin(np.pi*np.clip(u/a,0,1))*lift,0); b=P[I[x+'Foot']]; return np.stack([b[0]+p*D*(1-a),np.full(n,b[1]),b[2]+up],1)
        o.h[:,2]+=.018*np.cos(4*np.pi*t)-.035; o=o.lean({'Spine':np.stack([np.zeros(n),np.full(n,4.*fwd),6*np.sin(2*np.pi*t)],1)}); o=o.reach('LeftFoot',foot('Left',0 if fwd>0 else .5)).reach('RightFoot',foot('Right',.5 if fwd>0 else 0)); s.m[name]=o.flat(.5); s.cyc[name]=abs(D)
    def strut(s,clipname,a,b,sway,name,lo=50,hi=80,low=0.):
        """A recorded walk below, the guard above it."""
        c=s.cut(clipname,a,b,face='go'); w=loop(c,lo,hi,8); n=len(w); d=abs(np.linalg.norm(c.h[-1,:2]-c.h[0,:2]))/len(c)*n; g=s.guard.hold(0,n); hy=w.h[:,2].copy(); m=Seq.mix(w,g,1.,UP,hips=False); ph=2*np.pi*np.arange(n)/n; m=m.lean({'Spine':np.stack([2*np.sin(ph),np.full(n,3.),sway*np.sin(ph+.6)],1)}); m.h[:,2]=hy-low; m=m.ground(smooth=2); s.m[name]=m; s.cyc[name]=float(d); r=m.pick(np.arange(n)[::-1]); s.m['back']=r; s.cyc['back']=float(d)
    # ---- one by one
    def flag(s):
        b=s.b; i=loop(s.cut('14_01',4590,4790,face='chest'),56,84,14); i=calm(i,27,57); i=i.flat(.6).ground(smooth=1); s.guard=i.pick(0); s.m['idle']=i; s.cyc['idle']=1
        s.common(s.low('14_02',1440,1539,True,0)); m=s.m
        s.stepping(1,20,.0333,.05,'walk'); s.stepping(-1,20,.0333,.05,'back')
        m['jab']=s.strike('14_01',996,'LeftHand',4,3,8,9,4,16); m['cross']=s.strike('14_01',1038,'RightHand',5,3,11,12,5,18); m['hook']=s.strike('14_03',1734,'LeftHand',7,4,17,18,6,14)
        m['kick']=s.strike('135_07',119,'RightFoot',9,4,16,34,6,42,mirror=True); m['axe']=s.strike('90_06',447,'LeftFoot',17,4,17,60,8,46,grounded=False); s.leap(m['axe'],447-60,'90_06',[(0,0),(9,.0),(17,.16),(24,.05),(30,0),(37,0)])
        m['upper']=s.strike('17_10',2171,'RightHand',6,5,21,24,6,20); a=s.cut('75_16',206,262,face='RightFoot',at=252,step=1,mirror=True).centre(); s.fly(a,46,7,45)
        block=act(s.guard.hold(0,6),hip=[(0,(0,0,0)),(5,(-.05,0,-.02))],lean={'Spine':[(0,(0,0,0)),(5,(0,8,-6))]},hands={'Left':[(0,.3,(.30,.10,1.50)),(3,1,(.27,.07,1.56)),(5,1,(.27,.07,1.56))],'Right':[(0,.3,(.24,-.10,1.46)),(3,1,(.24,-.05,1.50)),(5,1,(.24,-.05,1.50))]},feet={'Left':[(0,.2,(.3,.08,.2)),(4,1,(.30,.05,.56)),(5,1,(.30,.05,.58))]}); m['block']=block.ground(smooth=0)
        m['blockLow']=act(s.squat.hold(0,6),lean={'Spine':[(0,(0,0,0)),(5,(0,6,0))]},hands={'Left':[(0,.3,(.36,.10,.95)),(5,1,(.36,.08,1.02))],'Right':[(0,.3,(.30,-.10,.95)),(5,1,(.32,-.04,.98))]}).ground(smooth=0)
        m['whip']=s.strike('13_17',2089,'RightHand',13,5,16,30,14,40); s.dive(50,12,32); s.rocket(45,5,21); n=104
        up=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(14,(0,-10,-14)),(88,(0,-10,-14)),(103,(0,0,0))],'Neck':[(0,(0,0,0)),(16,(0,-10,0)),(88,(0,-10,0)),(103,(0,0,0))]},hip=[(0,(0,0,0))]+[(16+k*10,(0,0,-.05 if k%2 else .015)) for k in range(8)]+[(103,(0,0,0))],hands={'Left':[(0,0,(.3,.2,1.4)),(15,1,(.24,.42,1.98)),(88,1,(.24,.42,1.98)),(103,0,(.3,.2,1.4))],'Right':[(0,0,(.2,-.2,1.4))]+[(16+k*10,1,(-.34 if k%2 else -.22,-.50,1.80 if k%2 else 1.93)) for k in range(8)]+[(103,0,(.2,-.2,1.4))]}); m['finale']=up.flat().ground()
        s.dash('127_04',18); n=96; h=lambda k:1.98 if k%2 else 1.72
        w=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(14,(0,-8,-20)),(95,(0,-8,-20))]},hip=[(0,(0,0,0))]+[(14+k*9,(0,0,.02 if k%2 else -.055)) for k in range(10)],hands={'Left':[(0,0,(.3,.3,1.4))]+[(14+k*9,1,(.16,.40,h(k))) for k in range(10)],'Right':[(0,0,(.2,-.3,1.4))]+[(14+k*9,1,(-.30,-.50,h(k)-.05)) for k in range(10)]}); s.m['win']=w.flat().ground(); s.cyc['win']=36
    def bass(s):
        b=s.b; i=s.cut('13_17',1500,1760,face='chest'); i=loop(i,50,90,16); n=len(i); i=i.sample(np.arange(0,n,.62)); n=len(i); P=i.fk(); lf,rf=P[:,I['LeftFoot']].mean(0),P[:,I['RightFoot']].mean(0); mid=(lf+rf)/2; ph=2*np.pi*np.arange(n)/n
        # stands like a door: feet wide, elbows out, fists low, breathing
        i=i.hold(0,n); i.h[:,:2]=mid[:2]+np.stack([.018*np.sin(ph),.012*np.cos(ph)],1); i.h[:,2]=i.h[:,2].mean()-.03+.008*np.sin(2*ph); i=i.lean({'Spine':np.stack([1.5*np.sin(ph),5+1.6*np.sin(2*ph),-40+5*np.sin(ph)],1)}); z=b.H['LeftFoot'][2]
        i=i.reach('LeftFoot',(mid[0]+.31,.13,z),1.,(.5,.35,0)).reach('RightFoot',(mid[0]-.33,-.17,z),1.,(.4,-.5,0)); c=i.fk()[:,I['Spine2']]; w=lambda x,y,q,k:c+np.stack([np.full(n,x)+.012*np.sin(ph+k),np.full(n,y),np.full(n,q)+.018*np.sin(2*ph+k)],1)
        i=i.reach('LeftHand',w(.44,.17,.00,0),1.,(0,.8,-.5)).reach('RightHand',w(.30,-.22,-.05,1.2),1.,(-.2,-.9,-.4)); i=i.flat().ground(smooth=1); i=i.centre(); s.guard=i.pick(0); s.m['idle']=i; s.cyc['idle']=1
        s.common(act(s.low('17_10',680,789,True,0),feet={'Left':[(0,1,(.30,.18,z))],'Right':[(0,1,(-.28,-.20,z+.03))]})); m=s.m; s.strut('137_42',250,700,13,'walk',50,78,.02)
        m['jab']=s.strike('14_01',5337,'LeftHand',4,3,8,12,4,14); m['cross']=s.strike('13_17',2620,'RightHand',5,3,11,14,5,22); m['hook']=s.strike('13_17',2089,'RightHand',7,4,17,18,12,34); m['kick']=s.strike('135_04',815,'RightFoot',9,4,16,38,5,48,mirror=True); m['upper']=s.strike('17_10',2171,'RightHand',6,5,21,28,6,20)
        n=38; ax=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(12,(0,-24,-8)),(18,(0,34,6)),(24,(0,38,6)),(37,(0,0,0))]},hip=[(0,(0,0,0)),(12,(-.02,0,.02)),(18,(.16,0,-.14)),(24,(.16,0,-.15)),(37,(0,0,0))],hands={'Left':[(0,0,(.4,.1,1.3)),(6,1,(.34,.08,1.72)),(12,1,(-.24,.08,1.94)),(15,1,(.40,.05,1.86)),(18,1,(.86,.04,1.12)),(23,1,(.80,.04,.90)),(37,0,(.4,.1,1.2))],'Right':[(0,0,(.3,-.1,1.3)),(6,1,(.32,-.02,1.70)),(12,1,(-.30,-.10,1.90)),(15,1,(.38,-.04,1.84)),(18,1,(.84,-.05,1.12)),(23,1,(.78,-.05,.90)),(37,0,(.3,-.1,1.2))]}); m['axe']=ax.flat().ground()
        a=s.cut('75_16',206,262,face='RightFoot',at=252,step=1,mirror=True).centre(); s.fly(a,46,7,45)
        for k,q,z1,z2,o in(('block',s.guard,1.42,1.50,0),('blockLow',s.squat,.92,1.0,0)): m[k]=act(q.hold(0,6),hip=[(0,(0,0,0)),(5,(-.05,0,-.05 if k=='block' else 0))],lean={'Spine':[(0,(0,0,0)),(5,(0,12,0))]},hands={'Left':[(0,.3,(.40,.10,z1)),(3,1,(.36,-.03,z2)),(5,1,(.35,-.03,z2))],'Right':[(0,.3,(.40,-.10,z1)),(3,1,(.42,.05,z2-.04)),(5,1,(.41,.05,z2-.04))]},bend={'LeftHand':(0,.9,-.5),'RightHand':(0,-.9,-.5)}).flat().ground(smooth=0)
        n=48; d=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(12,(0,-22,0)),(20,(0,44,0)),(28,(0,46,0)),(47,(0,0,0))],'Neck':[(0,(0,0,0)),(20,(0,-22,0)),(28,(0,-22,0)),(47,(0,0,0))]},hip=[(0,(0,0,0)),(5,(0,0,-.16)),(13,(.02,0,.30)),(20,(.05,0,-.40)),(28,(.05,0,-.41)),(47,(0,0,0))],hands={'Left':[(0,0,(.4,.2,1.2)),(6,1,(.2,.30,1.2)),(13,1,(-.10,.30,2.20)),(17,1,(.45,.16,1.7)),(20,1,(.56,.14,.13)),(28,1,(.56,.14,.13)),(47,0,(.4,.2,1.2))],'Right':[(0,0,(.3,-.2,1.2)),(6,1,(.1,-.36,1.2)),(13,1,(-.26,-.34,2.12)),(17,1,(.42,-.18,1.7)),(20,1,(.52,-.16,.13)),(28,1,(.52,-.16,.13)),(47,0,(.3,-.2,1.2))]},feet={'Left':[(0,1,(.31,.13,z)),(6,1,(.30,.14,z)),(13,1,(.20,.16,z+.34)),(20,1,(.30,.22,z)),(28,1,(.30,.22,z)),(47,1,(.31,.13,z))],'Right':[(0,1,(-.33,-.17,z)),(6,1,(-.32,-.17,z)),(13,1,(-.22,-.16,z+.30)),(20,1,(-.32,-.22,z)),(28,1,(-.32,-.22,z)),(47,1,(-.33,-.17,z))]}); m['drop']=d.flat()
        r=s.cut('127_04',330,452,face='go',step=1); k=r.time([(0,0),(12,20),(31,96),(48,120)],49).centre(); k.h[:,:2]=0; k=Seq.mix(k,s.guard.hold(0,49),.75,UP); k=act(k,lean={'Spine':[(0,(0,0,0)),(10,(0,30,38)),(32,(0,32,42)),(48,(0,0,0))],'Neck':[(0,(0,0,0)),(10,(0,-14,-26)),(32,(0,-14,-26)),(48,(0,0,0))]}); q=s.home(k,8,14,False); m['charge']=q.ground(smooth=1)
        op=lambda t,x,y,z_:(t,1,(x,y,z_)); n=43; m['hug']=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(8,(0,-8,0)),(12,(0,12,0)),(42,(0,0,0))]},hip=[(0,(0,0,0)),(10,(.10,0,-.03)),(14,(.10,0,-.03)),(42,(0,0,0))],hands={'Left':[(0,0,(.4,.2,1.2)),op(7,.32,.66,1.42),op(12,.62,.16,1.30),(42,0,(.4,.2,1.2))],'Right':[(0,0,(.3,-.2,1.2)),op(7,.26,-.70,1.38),op(12,.60,-.18,1.24),(42,0,(.3,-.2,1.2))]}).flat().ground()
        n=28; sq=lambda t,a:(t,(0,a,0)); m['hugging']=act(s.guard.hold(0,n),lean={'Spine':[sq(0,8),sq(7,-12),sq(14,8),sq(21,-12),sq(27,8)]},hip=[(0,(.08,0,-.02))],hands={'Left':[op(0,.50,-.02,1.26),op(7,.44,-.05,1.32),op(14,.50,-.02,1.26),op(21,.44,-.05,1.32),op(27,.5,-.02,1.26)],'Right':[op(0,.50,.04,1.12),op(7,.44,.06,1.18),op(14,.50,.04,1.12),op(21,.44,.06,1.18),op(27,.5,.04,1.12)]}).flat().ground(); s.cyc['hugging']=1
        n=102; m['wall']=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(18,(0,-14,-8)),(25,(0,14,0))]+[(30+k*6,(0,12+3*(k%2),0)) for k in range(9)]+[(101,(0,0,0))]},hip=[(0,(0,0,0)),(18,(-.05,0,0)),(25,(.08,0,-.10)),(80,(.07,0,-.10)),(101,(0,0,0))],hands={'Left':[(0,0,(.4,.2,1.2)),op(18,.05,.55,1.62),op(25,.66,.30,1.42),op(80,.66,.30,1.42),(101,0,(.4,.2,1.2))],'Right':[(0,0,(.3,-.2,1.2)),op(18,-.05,-.62,1.60),op(25,.62,-.34,1.20),op(80,.62,-.34,1.20),(101,0,(.3,-.2,1.2))]}).flat().ground()
        s.dash('127_04',14); n=96; m['win']=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(18,(0,-10,-24))]+[(30+k*11,((-3 if k%2 else 3),-10,-24)) for k in range(6)]+[(95,(3,-10,-24))]},hands={'Left':[(0,0,(.4,.2,1.2)),op(18,.12,.52,1.78)]+[op(30+k*11,.10,.50 if k%2 else .54,1.82 if k%2 else 1.76) for k in range(6)]+[op(95,.1,.52,1.78)],'Right':[(0,0,(.3,-.2,1.2)),op(18,-.34,-.58,1.74)]+[op(30+k*11,-.34,-.62 if k%2 else -.58,1.74 if k%2 else 1.80) for k in range(6)]+[op(95,-.34,-.6,1.77)]},bend={'LeftHand':(.1,.9,-.4),'RightHand':(.1,-.9,-.4)}).flat().ground(); s.cyc['win']=66
    def red(s):
        b=s.b; c=s.cut('14_02',5000,5190,face='chest',mirror=True); i=loop(c,56,86,14); n=len(i); ph=2*np.pi*np.arange(n)/n; z=b.H['LeftFoot'][2]
        # loose and swaying, the bucket hanging from one hand, the other open and low
        i=i.lean({'Hips':np.stack([3*np.sin(ph),0*ph,-14+5*np.sin(ph)],1),'Spine':np.stack([-6*np.sin(ph),-7+2*np.sin(2*ph),-18+7*np.sin(ph+.8)],1),'Neck':np.stack([5*np.sin(ph+.5),2+0*ph,0*ph],1)}); i.h[:,1]+=.035*np.sin(ph); q=i.fk(); c=q[:,I['Spine2']]
        i=i.reach('RightHand',c+np.stack([.14+.05*np.sin(ph+.6),-.36-.02*np.sin(ph),-.33+.012*np.sin(2*ph)],1),1.,(-.6,-.6,-.2)); i=i.reach('LeftHand',c+np.stack([.42+.04*np.sin(ph+2),.13+0*ph,-.10+.05*np.sin(2*ph+1)],1),1.,(0,.6,-.6)); i=i.flat(.6).ground(smooth=1); s.guard=i.pick(0); s.m['idle']=i; s.cyc['idle']=1
        s.common(s.low('14_02',1440,1539,True,0)); m=s.m; s.strut('91_12',560,1000,16,'walk',50,80)
        m['jab']=s.strike('14_03',2847,'LeftHand',4,3,8,10,4,14); m['cross']=s.strike('14_01',4974,'RightHand',5,3,11,14,5,18); m['hook']=s.strike('14_01',2383,'LeftHand',7,4,17,18,6,16); m['kick']=s.strike('135_11',611,'RightFoot',9,4,16,34,6,46,mirror=True); m['upper']=s.strike('17_10',2171,'RightHand',6,5,21,24,6,20)
        m['axe']=s.strike('88_06',84,'LeftFoot',17,4,17,62,9,44,at=70,grounded=False); s.leap(m['axe'],22,'88_06',[(0,0),(8,0),(17,.38),(21,.12),(25,0),(37,0)]); a=s.cut('90_06',404,452,face='RightFoot',at=411,step=1).centre(); s.fly(a,43,7,45)
        for k,q,z1 in(('block',s.guard,1.36),('blockLow',s.squat,.90)): m[k]=act(q.hold(0,6),hip=[(0,(0,0,0)),(5,(-.06,0,-.03 if k=='block' else 0))],lean={'Spine':[(0,(0,0,0)),(5,(0,4,22))]},hands={'Right':[(0,.3,(.3,-.2,z1)),(3,1,(.40,-.10,z1+.16)),(5,1,(.40,-.10,z1+.16))],'Left':[(0,.3,(.3,.1,z1)),(3,1,(.36,.08,z1+.14)),(5,1,(.36,.08,z1+.14))]}).flat().ground(smooth=0)
        op=lambda t,x,y,z_:(t,1,(x,y,z_)); n=31; m['toss']=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(8,(0,8,-34)),(13,(0,-6,26)),(17,(0,-8,30)),(30,(0,0,0))]},hip=[(0,(0,0,0)),(8,(-.10,0,-.06)),(13,(.12,0,0)),(17,(.12,0,0)),(30,(0,0,0))],hands={'Right':[(0,0,(.1,-.3,1.)),op(7,-.52,-.40,1.12),op(10,-.05,-.42,.86),op(13,.70,-.14,1.40),op(17,.60,-.10,1.62),(30,0,(.1,-.3,1.))],'Left':[(0,0,(.4,.1,1.2)),op(8,.40,.22,1.32),op(14,-.05,.40,1.22),(30,0,(.4,.1,1.2))]}).flat().ground()
        n=45; k=np.arange(n); sw=np.sin((k-8)/24*6*np.pi+1.2)*ease((k-3)/5)*ease((34-k)/6); g=s.guard.hold(0,n).lean({'Hips':np.stack([0*sw,0*sw,18*sw-6],1),'Spine':np.stack([0*sw,6+0*sw,34*sw-8],1)}); w_=ease(k/7)*ease((44-k)/10); an=np.radians(75*sw-8); c=g.fk()[:,I['RightArm']]; m['swing']=g.reach('RightHand',c+np.stack([.60*np.cos(an),.60*np.sin(an)-.05,-.02+0*an],1),w_).flat(.8).ground()
        n=42; m['puff']=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(4,(0,-14,-22)),(29,(0,-14,-22)),(41,(0,0,0))]},hip=[(0,(0,0,0)),(4,(0,0,-.05)),(29,(0,0,-.05)),(41,(0,0,0))],hands={'Left':[(0,0,(.4,.1,1.2)),op(4,.18,.60,1.42),op(29,.18,.60,1.42),(41,0,(.4,.1,1.2))],'Right':[(0,0,(.1,-.3,1.)),op(4,-.08,-.66,1.38),op(29,-.08,-.66,1.38),(41,0,(.1,-.3,1.))]},feet={'Left':[(0,0,(.3,.1,z)),(4,1,(.34,.16,z)),(29,1,(.34,.16,z)),(41,0,(.3,.1,z))],'Right':[(0,0,(-.3,-.1,z)),(4,1,(-.36,-.18,z)),(29,1,(-.36,-.18,z)),(41,0,(-.3,-.1,z))]}).flat().ground()
        n=74; m['ice']=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(10,(0,6,-14)),(20,(0,-14,-10)),(28,(0,18,10)),(50,(0,16,10)),(73,(0,0,0))]},hip=[(0,(0,0,0)),(10,(0,0,-.10)),(20,(0,0,.02)),(28,(.12,0,-.05)),(50,(.12,0,-.05)),(73,(0,0,0))],hands={'Right':[(0,0,(.1,-.3,1.)),op(10,.05,-.34,.95),op(20,-.22,-.34,1.90),op(25,.30,-.24,1.86),op(29,.64,-.12,1.50),op(50,.64,-.12,1.48),(73,0,(.1,-.3,1.))],'Left':[(0,0,(.4,.1,1.2)),op(10,.16,.10,.98),op(20,.02,.20,1.94),op(25,.34,.18,1.88),op(29,.62,.12,1.52),op(50,.62,.12,1.50),(73,0,(.4,.1,1.2))]}).flat().ground()
        s.dash('127_04',18); n=96; m['win']=act(s.guard.hold(0,n),lean={'Hips':[(0,(0,0,0))]+[(14+k*9,((-5 if k%2 else 5),0,(-10 if k%2 else 10)-10)) for k in range(10)],'Spine':[(0,(0,0,0))]+[(14+k*9,((8 if k%2 else -8),-6,(12 if k%2 else -12)-8)) for k in range(10)]},hip=[(0,(0,0,0))]+[(14+k*9,(0,.05 if k%2 else -.05,-.03)) for k in range(10)],hands={'Right':[(0,0,(.1,-.3,1.))]+[op(14+k*9,-.30+(.10 if k%2 else -.08),-.48,1.90) for k in range(10)],'Left':[(0,0,(.4,.1,1.2))]+[op(14+k*9,.30,.38+(.12 if k%2 else -.02),1.30+(.16 if k%2 else 0)) for k in range(10)]}).flat().ground(); s.cyc['win']=36
    # ---- Z Mode
    def zed(s):
        """Energy moves. grip: how closed each hand is at every tick, and whether two fingers point."""
        m=s.m; g=s.guard; op=lambda t,x,y,z_:(t,1,(x,y,z_)); no=lambda t,x,y,z_:(t,0,(x,y,z_)); L0,R0=(.4,.12,1.25),(.25,-.22,1.15)
        P=g.fk()[0]; lf,rf=P[I['LeftFoot']],P[I['RightFoot']]; wide=lambda a,b,n,x=0.:dict(Left=[(0,1,lf),(a,1,lf+[.06+x,.04,0]),(b,1,lf+[.06+x,.04,0]),(n-1,1,lf)],Right=[(0,1,rf),(a,1,rf+[-.08,-.05,0]),(b,1,rf+[-.08,-.05,0]),(n-1,1,rf)])
        def put(name,q,hands,point=False): m[name]=q.flat().ground(smooth=1); s.grip[name]=(np.stack([ch(hands['Left'],len(q))[:,0],ch(hands['Right'],len(q))[:,0]],1),point)
        w=lambda n,*k:np.clip(ch(k,n)[:,0],0,1); FL,FR,FWD=(.15,.30,.95),(.15,-.30,.95),(1,0,.12)
        # three quick blasts, a palm at a time
        n=39; q=act(g.hold(0,n),lean={'Spine':[(0,(0,0,0)),(4,(0,2,-26)),(8,(0,10,22)),(16,(0,10,-26)),(24,(0,10,22)),(29,(0,8,16)),(38,(0,0,0))]},hip=[(0,(0,0,0)),(7,(.07,0,-.09)),(28,(.07,0,-.09)),(38,(0,0,0))],feet=wide(6,28,n),
            hands={'Right':[no(0,*R0),op(4,-.05,-.36,1.25),op(8,.86,-.12,1.30),op(11,.82,-.12,1.30),op(16,.05,-.34,1.24),op(20,.05,-.34,1.24),op(24,.86,-.12,1.30),op(28,.82,-.12,1.30),no(38,*R0)],'Left':[no(0,*L0),op(4,.38,.20,1.30),op(8,.16,.30,1.26),op(12,.16,.30,1.26),op(16,.88,.08,1.30),op(19,.84,.08,1.30),op(24,.20,.30,1.26),op(29,.20,.30,1.26),no(38,*L0)]})
        o=w(n,(0,0),(5,1),(29,1),(37,0)); q=q.palm('Right',o,FR,FWD).palm('Left',o,FL,FWD); put('ki',q,{x:[(0,1),(5,.08),(29,.08),(37,1)] for x in('Left','Right')})
        # cupped at the hip, then both palms thrown forward
        n=104; A=40; B=86; q=act(g.hold(0,n),lean={'Spine':[(0,(0,0,0)),(12,(0,10,-46)),(35,(0,13,-52)),(41,(0,12,10)),(B,(0,14,10)),(n-1,(0,0,0))],'Neck':[(0,(0,0,0)),(12,(0,-6,30)),(35,(0,-8,34)),(41,(0,-8,-4)),(B,(0,-8,-4)),(n-1,(0,0,0))]},hip=[(0,(0,0,0)),(12,(-.06,0,-.13)),(35,(-.09,0,-.17)),(41,(.12,0,-.15)),(B,(.08,0,-.16)),(n-1,(0,0,0))],feet=wide(10,B,n,.05),
            hands={'Right':[no(0,*R0),op(12,-.06,-.36,1.00),op(35,-.12,-.36,.97),op(38,.25,-.22,1.15),op(41,.92,-.06,1.24),op(B,.88,-.06,1.24),no(n-1,*R0)],'Left':[no(0,*L0),op(12,.05,-.33,1.10),op(35,-.01,-.34,1.08),op(38,.32,-.12,1.22),op(41,.92,.05,1.26),op(B,.88,.05,1.26),no(n-1,*L0)]},bend={'LeftHand':(.5,.5,-.7),'RightHand':(-.5,-.7,-.3)})
        c=w(n,(0,0),(10,1),(35,1),(38,0),(n-1,0)); f=w(n,(0,0),(35,0),(40,1),(B,1),(n-6,0)); q=q.palm('Right',c,(.75,.35,-.35),(.25,.35,.9)).palm('Left',c,(.45,-.8,.1),(.1,-.35,-.93)).palm('Right',f,FR,FWD).palm('Left',f,FL,FWD); put('kame',q,{x:[(0,1),(9,.22),(35,.22),(40,.06),(B,.06),(n-6,1)] for x in('Left','Right')})
        # fists low, everything tensed; ticks 8 to 29 come round again
        n=40; t=np.arange(n); q=act(g.hold(0,n),lean={'Spine':[(0,(0,0,0)),(8,(0,-10,-10)),(29,(0,-10,-10)),(39,(0,0,0))],'Neck':[(0,(0,0,0)),(8,(0,-10,0)),(29,(0,-10,0)),(39,(0,0,0))]},hip=[(0,(0,0,0)),(8,(0,0,-.17)),(13,(0,0,-.145)),(19,(0,0,-.17)),(24,(0,0,-.145)),(30,(0,0,-.17)),(39,(0,0,0))],feet=wide(7,30,n),
            hands={'Right':[no(0,*R0),op(8,.10,-.47,1.00),op(13,.10,-.49,1.03),op(19,.10,-.47,1.00),op(24,.10,-.49,1.03),op(30,.10,-.47,1.00),no(39,*R0)],'Left':[no(0,*L0),op(8,.20,.42,1.02),op(13,.20,.44,1.05),op(19,.20,.42,1.02),op(24,.20,.44,1.05),op(30,.20,.42,1.02),no(39,*L0)]},bend={'LeftHand':(-.6,.6,-.3),'RightHand':(-.7,-.5,-.3)}); put('power',q,{x:[(0,1)] for x in('Left','Right')})
        # two fingers to the brow, and gone
        H=P[I['Head']]; brow=(H[0]+.13,H[1]-.10,H[2]+.10); n=25; q=act(g.hold(0,n),lean={'Spine':[(0,(0,0,0)),(6,(0,-2,6)),(15,(0,-2,6)),(24,(0,0,0))]},hands={'Right':[no(0,*R0),op(6,*brow),op(15,*brow),no(24,*R0)],'Left':[no(0,*L0),op(6,.16,.26,1.02),op(15,.16,.26,1.02),no(24,*L0)]},bend={'RightHand':(.5,-.6,-.6)}); put('warp',q.palm('Right',w(n,(0,0),(5,1),(15,1),(23,0)),(-.35,.25,.9),(-.6,.75,.1)),{'Left':[(0,1)],'Right':[(0,1),(5,0),(16,0),(23,1)]},True)
        if s.who=='flag':
            n=92; sway=[(16+k*10,(0,.02 if k%2 else -.02,-.02 if k%2 else .01)) for k in range(4)]; q=act(g.hold(0,n),lean={'Spine':[(0,(0,0,0)),(16,(0,-10,-12)),(52,(0,-12,-12)),(59,(0,-22,-14)),(65,(0,20,8)),(72,(0,22,8)),(91,(0,0,0))],'Neck':[(0,(0,0,0)),(16,(0,-14,0)),(56,(0,-14,0)),(65,(0,-6,0)),(91,(0,0,0))]},hip=[(0,(0,0,0))]+sway+[(59,(-.06,0,-.06)),(65,(.12,0,-.10)),(72,(.12,0,-.10)),(91,(0,0,0))],feet=wide(12,72,n),
                hands={'Left':[no(0,*L0),op(9,.30,.30,1.62),op(16,.18,.32,2.08),op(52,.18,.32,2.10),op(59,.00,.32,2.06),op(62,.36,.26,1.86),op(65,.95,.16,1.30),op(72,.92,.16,1.24),no(91,*L0)],'Right':[no(0,*R0),op(9,-.08,-.50,1.50),op(16,-.24,-.44,1.98),op(52,-.24,-.44,2.00),op(59,-.36,-.40,1.92),op(62,.24,-.36,1.80),op(65,.92,-.16,1.26),op(72,.88,-.16,1.20),no(91,*R0)]})
            u=w(n,(0,0),(8,0),(15,1),(58,1),(63,0),(91,0)); f=w(n,(0,0),(60,0),(65,1),(74,1),(86,0)); q=q.palm('Right',u,(-.9,-.25,.35),(.25,0,1)).palm('Left',u,(-.8,.45,.35),(.25,0,1)).palm('Right',f,FR,FWD).palm('Left',f,FL,FWD); put('bomb',q,{x:[(0,1),(12,.08),(74,.08),(88,1)] for x in('Left','Right')})
        if s.who=='bass':
            n=106; B=84; q=act(g.hold(0,n),lean={'Spine':[(0,(0,0,0)),(16,(0,-14,-4)),(31,(0,-17,-4)),(38,(0,14,0)),(B,(0,16,0)),(n-1,(0,0,0))],'Neck':[(0,(0,0,0)),(16,(0,-4,0)),(38,(0,-8,0)),(B,(0,-8,0)),(n-1,(0,0,0))]},hip=[(0,(0,0,0)),(16,(-.05,0,-.08)),(31,(-.07,0,-.10)),(38,(.12,0,-.16)),(B,(.08,0,-.17)),(n-1,(0,0,0))],feet=wide(12,B,n,.05),
                hands={'Left':[no(0,*L0),op(16,.10,.74,1.46),op(31,.06,.76,1.48),op(35,.42,.44,1.40),op(38,.95,.06,1.30),op(B,.90,.06,1.29),no(n-1,*L0)],'Right':[no(0,*R0),op(16,-.12,-.74,1.42),op(31,-.16,-.76,1.44),op(35,.32,-.46,1.38),op(38,.95,-.07,1.28),op(B,.90,-.07,1.27),no(n-1,*R0)]},bend={'LeftHand':(-.2,.8,-.5),'RightHand':(-.2,-.8,-.5)})
            c=w(n,(0,0),(14,1),(31,1),(36,0),(n-1,0)); f=w(n,(0,0),(32,0),(38,1),(B,1),(n-6,0)); q=q.palm('Right',c,(.1,-.3,.95),(.2,-1,-.1)).palm('Left',c,(.1,.3,.95),(.2,1,-.1)).palm('Right',f,FR,FWD).palm('Left',f,FL,FWD); put('flash',q,{x:[(0,1),(12,.10),(B,.06),(n-6,1)] for x in('Left','Right')})
        if s.who=='red':
            n=76; B=54; q=act(g.hold(0,n),lean={'Spine':[(0,(0,0,0)),(9,(0,-6,-18)),(24,(0,-8,-24)),(30,(0,10,28)),(B,(0,8,26)),(n-1,(0,0,0))],'Neck':[(0,(0,0,0)),(9,(0,0,14)),(24,(0,0,16)),(30,(0,-4,-16)),(B,(0,-4,-16)),(n-1,(0,0,0))]},hip=[(0,(0,0,0)),(9,(-.05,0,-.05)),(24,(-.08,0,-.08)),(30,(.12,0,-.10)),(B,(.08,0,-.11)),(n-1,(0,0,0))],feet=wide(8,B,n,.04),
                hands={'Right':[no(0,*R0),op(9,brow[0]-.03,brow[1]-.03,brow[2]),op(24,brow[0]-.10,brow[1]-.04,brow[2]-.02),op(27,.35,-.22,1.46),op(30,.90,-.08,1.36),op(B,.86,-.08,1.35),no(n-1,*R0)],'Left':[no(0,*L0),op(9,.30,.20,1.18),op(24,.24,.20,1.20),op(30,.36,-.02,1.26),op(B,.34,-.02,1.26),no(n-1,*L0)]},bend={'RightHand':(.4,-.7,-.5)})
            c=w(n,(0,0),(8,1),(24,1),(28,0),(n-1,0)); f=w(n,(0,0),(25,0),(30,1),(B,1),(n-5,0)); q=q.palm('Right',c,(-.35,.25,.9),(-.6,.75,.1)).palm('Right',f,(1,0,.02),(0,.5,-.85)); put('cannon',q,{'Left':[(0,1)],'Right':[(0,1),(8,0),(B,0),(n-5,1)]},True)
    # ---- shared parts
    def leap(s,q,_,__,air):
        z=q.soles()[...,2].min((1,2)); q.h[:,2]-=z-ch(air,len(q))[:,0]
    def fly(s,a,imp,su,n):
        """A flying kick held out until the ground comes."""
        k=a.time([(0,max(0,imp-24)),(su,imp),(n-1,imp+1)],n); k.h[:]=s.guard.h[0]; k.h[:,2]+=.02; sd='Left' if a.fk()[imp,I['RightFoot'],2]>a.fk()[imp,I['LeftFoot'],2] else 'Right'; hx=float(k.h[0,0]); k=k.reach(sd+'Foot',(hx-.16,.10 if sd=='Left' else -.10,.44),.95,(1,0,-.3),keep=False); j=s.jump.time([(0,14),(n-1,30)],n); t=np.arange(n); q=Seq.mix(j,k,ease((t+1)/(su-1))); q=Seq.mix(q,j,ease((t-26)/12)); s.m['airkick']=q
    def dive(s,n,su,go):
        """Off the stage, belly first, arms out."""
        j=s.jump.time([(0,2),(su,12),(n-1,34)],n); q=act(j,lean={'Hips':[(0,(0,10,0)),(su-4,(0,16,0)),(su+4,(0,72,0)),(go-3,(0,80,0)),(go+7,(0,14,0)),(n-1,(0,0,0))],'Neck':[(0,(0,0,0)),(su+4,(0,-46,0)),(go-3,(0,-50,0)),(go+8,(0,0,0))]},hip=[(0,(0,0,-.10)),(su-4,(0,0,-.22)),(su+4,(0,0,.0)),(go,(0,0,-.10)),(n-1,(0,0,0))]); P=q.fk(); c=P[:,I['Spine2']]; w=ease((np.arange(n)-su+5)/6)*ease((go+4-np.arange(n))/7)
        q=q.reach('LeftHand',c+[.52,.16,.12],w,(0,1,0)).reach('RightHand',c+[.50,-.18,.10],w,(0,-1,0)); hp=q.h; q=q.reach('LeftFoot',hp+[-.80,.12,.16],w,(0,0,-1),keep=False).reach('RightFoot',hp+[-.72,-.14,.02],w,(0,0,-1),keep=False); q=s.home(q,4,10,False); q.h[:,2]-=np.where(np.arange(n)<su-2,q.soles()[...,2].min((1,2)),0); t=np.arange(n); e=ease((t-go-2)/6); q.h[:,2]-=q.soles()[...,2].min((1,2))*e; s.m['surf']=q
    def rocket(s,n,su,go):
        """Straight up, one fist first."""
        u=s.strike('17_10',2171,'RightHand',su,go-su,n-go,22,3,18,grounded=False); j=s.jump.time([(0,2),(su+2,12),(n-1,36)],n); q=Seq.mix(u,j,ease((np.arange(n)-2)/5)*ease((n-6-np.arange(n))/8),[I['Hips']]+leg('Left')+leg('Right')); q=act(q,lean={'Spine':[(0,(0,6,-16)),(su+2,(0,-12,30)),(go+4,(0,-10,26)),(n-1,(0,0,0))]},hands={'Right':[(0,.4,(-.05,-.3,.95)),(su,1,(.34,-.12,1.75)),(su+4,1,(.20,-.10,2.12)),(go+4,1,(.20,-.10,2.10)),(n-1,0,(.2,-.2,1.3))]}); q.h[:]=s.guard.h[0]; q.h[:,2]+=ch([(0,-.22),(su,-.02),(su+6,.03),(n-1,0)],n)[:,0]; z=q.soles()[...,2].min((1,2)); q.h[:,2]-=np.where(np.arange(n)<su,z,0); s.m['pyro']=q
    def dash(s,name,lean):
        n=16; r=s.cut(name,336,420,face='go',step=1).time([(0,0),(15,62)],n).centre(); r.h[:,:2]=0; r=Seq.mix(r,s.guard.hold(0,n),.7,UP); r=act(r,lean={'Spine':[(0,(0,4,0)),(5,(0,lean,8)),(15,(0,4,0))]}); s.m['dash']=s.home(r,4,6,False).ground(smooth=1)
        P=s.guard.fk()[0]; l,r_=P[I['LeftFoot']],P[I['RightFoot']]; q=act(s.guard.hold(0,n),lean={'Spine':[(0,(0,0,0)),(4,(0,-12,-10)),(11,(0,-6,-6)),(15,(0,0,0))]},hip=[(0,(0,0,-.05)),(5,(-.05,0,.03)),(11,(-.04,0,-.07)),(15,(0,0,0))],feet={'Left':[(0,1,l),(4,1,l+[.16,0,.13]),(9,1,l+[.02,0,.06]),(12,1,l),(15,1,l)],'Right':[(0,1,r_),(3,1,r_+[-.05,0,.02]),(7,1,r_+[-.14,0,.08]),(11,1,r_),(15,1,r_)]}); s.m['hop']=q.flat(.6)
def build(who):
    k=Book(who)
    for n in k.m: k.m[n]=k.m[n].turn(YAW)
    return k

def keep(k,name,near):
    """Which ticks need a picture of their own: a new one whenever something has moved far enough. Gives the picture for every tick."""
    q=k.m[name]; R=q.R(); P=q.fk(R)[:,:,[0,2]]; P=np.concatenate([P,q.soles(R)[...,2,[0,2]]],1); m=[0]; at=[]
    for t in range(len(q)):
        if t and np.linalg.norm(P[t]-P[m[-1]],axis=1).max()>near: m.append(t)
        at.append(len(m)-1)
    return m,at
if __name__=='__main__':
    for w in('flag','bass','red'):
        k=build(w); print(w,{n:len(keep(k,n,.012)[0]) for n in k.m},*[sum(len(keep(k,n,d)[0]) for n in k.m) for d in(.008,.012,.016,.024)],'ticks',sum(map(len,k.m.values())))
