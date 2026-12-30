"""Recorded motion, cut and joined into fight moves. World axes: x forward, y left (away from the camera), z up; metres."""
import sys,math,numpy as np
from bvh import Bvh,WORK
from scipy.spatial.transform import Rotation as Q, Slerp
C=np.array([[0,0,1],[1,0,0],[0,1,0]],float); F0=np.array([[0,1,0],[-1,0,0],[0,0,1]],float).T
BONES=['Hips','Spine','Spine1','Spine2','Neck','Head']+[s+b for s in('Left','Right') for b in('Shoulder','Arm','ForeArm','Hand','UpLeg','Leg','Foot','ToeBase')]
SRC=dict(Hips='Hips',Spine='LowerBack',Spine1='Spine',Spine2='Spine1',Neck='Neck',Head='Head',**{b:b for b in BONES[6:]})
PAR={'Hips':None,'Spine':'Hips','Spine1':'Spine','Spine2':'Spine1','Neck':'Spine2','Head':'Neck'}
for s in('Left','Right'): PAR.update({s+'Shoulder':'Spine2',s+'Arm':s+'Shoulder',s+'ForeArm':s+'Arm',s+'Hand':s+'ForeArm',s+'UpLeg':'Hips',s+'Leg':s+'UpLeg',s+'Foot':s+'Leg',s+'ToeBase':s+'Foot'})
KID={s+a:s+b for s in('Left','Right') for a,b in(('Arm','ForeArm'),('ForeArm','Hand'),('UpLeg','Leg'),('Leg','Foot'))}
I={b:i for i,b in enumerate(BONES)}; J=len(BONES)
UP=[I[b] for b in BONES if not any(k in b for k in('Leg','Foot','Toe','Hips'))]; ARMS=[I[b] for b in BONES if any(k in b for k in('Shoulder','Arm','Hand'))]
def arm(s): return [I[s+b] for b in('Shoulder','Arm','ForeArm','Hand')]
def leg(s): return [I[s+b] for b in('UpLeg','Leg','Foot','ToeBase')]
_c={}
def clip(n):
    if n not in _c: _c[n]=Bvh(WORK+f'/bvh/{n}.bvh')
    return _c[n]
def minrot(a,b):
    a=a/np.linalg.norm(a);b=b/np.linalg.norm(b); v=np.cross(a,b); c=a@b; K=np.array([[0,-v[2],v[1]],[v[2],0,-v[0]],[-v[1],v[0],0]]); return np.eye(3)+K+K@K/(1+c+1e-9)
def ease(t): t=np.clip(t,0,1); return t*t*(3-2*t)
class Body:
    """The rest skeleton of one fighter, turned to face along x."""
    def __init__(s,who):
        z=np.load(WORK+f'/rest_{who}.npz'); s.sole=float(z['sole']); s.H={b:F0@z[b][0] for b in BONES}; s.H.update({k:F0@z[k][0] for k in z.files if k not in s.H and k!='sole'}); s.off=np.array([s.H[b]-(s.H[PAR[b]] if PAR[b] else 0) for b in BONES]); s.tip={x:F0@z[x+'ToeBase'][1]-s.H[x+'ToeBase'] for x in('Left','Right')}; s.leg=s.H['LeftUpLeg'][2]-s.H['LeftFoot'][2]
        s.heel={x:np.array([-.055,0,-s.H[x+'Foot'][2]]) for x in('Left','Right')}; s.ball={x:np.array([.0,0,-s.H[x+'ToeBase'][2]]) for x in('Left','Right')}; s.toe={x:np.array([s.tip[x][0]*.8,s.tip[x][1]*.8,-s.H[x+'ToeBase'][2]]) for x in('Left','Right')}
class Seq:
    """q: how far each bone is turned from rest, in the world. h: where the hips are."""
    def __init__(s,body,q,h): s.b=body; s.q=q; s.h=h
    def copy(s): return Seq(s.b,s.q.copy(),s.h.copy())
    def __len__(s): return len(s.h)
    def R(s): return Q.from_quat(s.q.reshape(-1,4)).as_matrix().reshape(len(s),J,3,3)
    def put(s,R): s.q=Q.from_matrix(R.reshape(-1,3,3)).as_quat().reshape(len(R),J,4); return s
    def fk(s,R=None):
        R=s.R() if R is None else R; P=np.zeros((len(s),J,3)); P[:,0]=s.h
        for i in range(1,J): p=I[PAR[BONES[i]]]; P[:,i]=P[:,p]+np.einsum('nij,j->ni',R[:,p],s.b.off[i])
        return P
    def at(s,b,P=None): return (s.fk() if P is None else P)[:,I[b]]
    def pick(s,k): k=np.atleast_1d(k); return Seq(s.b,s.q[k].copy(),s.h[k].copy())
    def hold(s,k,n): return s.pick(np.full(n,k))
    def __add__(s,o): return Seq(s.b,np.concatenate([s.q,o.q]),np.concatenate([s.h,o.h]))
    def turn(s,deg,about=None,mask=None):
        """Turns the whole body about the upright axis."""
        r=Q.from_euler('z',deg,degrees=True); q=s.copy(); q.q=(r*Q.from_quat(s.q.reshape(-1,4))).as_quat().reshape(s.q.shape); q.h=r.apply(s.h); return q
    def flip(s):
        """Left for right."""
        R=s.R(); M=np.diag([1,-1,1.]); o=[I[b.replace('Left','#').replace('Right','Left').replace('#','Right')] for b in BONES]; q=s.copy(); q.put(M@R[:,o]@M); q.h=s.h*[1,-1,1]; return q
    def time(s,keys,n):
        """Plays the frames named in keys [(out, in)...] over n ticks."""
        k=np.interp(np.arange(n),[a for a,_ in keys],[b for _,b in keys]); return s.sample(k)
    def sample(s,k):
        k=np.clip(k,0,len(s)-1); a=np.floor(k).astype(int); b=np.minimum(a+1,len(s)-1); return Seq.mix(s.pick(a),s.pick(b),k-a)
    @staticmethod
    def mix(a,b,w,bones=None,hips=True):
        w=np.broadcast_to(np.asarray(w,float),(len(a),)); qa,qb=a.q,b.q; sg=np.sign((qa*qb).sum(-1,keepdims=True)); sg[sg==0]=1; W=w[:,None,None]
        if bones is not None: m=np.zeros(J); m[bones]=1; W=W*m[None,:,None]; 
        d=np.clip(np.abs((qa*qb).sum(-1,keepdims=True)),0,1); t=np.arccos(d); sn=np.maximum(np.sin(t),1e-6); near=t<1e-3; wa=np.where(near,1-W,np.sin((1-W)*t)/sn); wb=np.where(near,W,np.sin(W*t)/sn); q=wa*qa+wb*sg*qb; q/=np.linalg.norm(q,axis=-1,keepdims=True)
        hw=w[:,None] if (bones is None or 0 in bones) and hips else 0; return Seq(a.b,q,a.h*(1-hw)+b.h*hw)
    def lean(s,bone_deg):
        """Extra turning for named chains. bone_deg: {'Spine1':(roll x, pitch y, yaw z)} in degrees, per frame or fixed; carried on to everything beyond."""
        o=s.copy(); R=o.R()
        for b,a in bone_deg.items():
            a=np.broadcast_to(np.asarray(a,float),(len(s),3)); r=Q.from_euler('xyz',a,degrees=True).as_matrix(); kids=[i for i in range(J) if s._under(BONES[i],b)]; R[:,kids]=r[:,None]@R[:,kids]
        return o.put(R)
    @staticmethod
    def _under(c,b):
        while c: 
            if c==b: return True
            c=PAR[c]
        return False
    def reach(s,end,target,w=1.,bend=None,keep=True):
        """Bends one limb so that its end comes to target (n,3 or 3). bend: which way the elbow or knee should point."""
        side='Left' if end.startswith('Left') else 'Right'; hand=end.endswith('Hand'); a,b,c=(side+'Arm',side+'ForeArm',side+'Hand') if hand else (side+'UpLeg',side+'Leg',side+'Foot'); o=s.copy(); R=o.R(); P=o.fk(R); A,B,D=P[:,I[a]],P[:,I[b]],P[:,I[c]]; T=np.broadcast_to(np.asarray(target,float),(len(s),3)); w=np.broadcast_to(np.asarray(w,float),(len(s),)); T=D*(1-w[:,None])+T*w[:,None]
        l1,l2=np.linalg.norm(s.b.off[I[b]]),np.linalg.norm(s.b.off[I[c]]); d=T-A; L=np.linalg.norm(d,axis=1); m=np.clip(L,abs(l1-l2)+.02,(l1+l2)*.995); u=d/L[:,None]; T=A+u*m[:,None]
        for n in range(len(s)):
            if w[n]<=0: continue
            pole=B[n]-A[n] if bend is None else (B[n]-A[n])*(1-w[n])*3+np.asarray(bend if np.ndim(bend)==1 else bend[n],float)*w[n]*.4; pole=pole-u[n]*(pole@u[n]); pole/=np.linalg.norm(pole)+1e-9; x=(l1*l1-l2*l2+m[n]**2)/(2*m[n]); y=math.sqrt(max(0,l1*l1-x*x)); E=A[n]+u[n]*x+pole*y
            r1=minrot(B[n]-A[n],E-A[n]); R[n,I[a]]=r1@R[n,I[a]]; mid=r1@(D[n]-B[n]); r2=minrot(mid,T[n]-E)@r1; R[n,I[b]]=r2@R[n,I[b]]
            if hand or not keep:
                for z in((c,) if hand else (c,side+'ToeBase')): R[n,I[z]]=r2@R[n,I[z]]
        return o.put(R)
    def palm(s,side,w,fingers,normal):
        """Turns a hand: which way its fingers point and which way its palm looks. w: how much, per frame."""
        h=s.b.H; n=side+'Hand'; un=lambda v:v/(np.linalg.norm(v,axis=-1,keepdims=True)+1e-9); d=un((h[n+'Middle1']+h[n+'Ring1'])/2-h[n]); a=h[n+'Pinky1']-h[n+'Index1']; a=un(a-d*(a@d)); p=np.cross(a,d); q=h[n+'Middle3']-h[n+'Middle1']
        if p@(h[n+'Thumb3']-h[n+'Thumb1'])<0: p=-p
        A=np.stack([d,p,np.cross(d,p)],1); D=un(np.broadcast_to(np.asarray(fingers,float),(len(s),3))); N=np.broadcast_to(np.asarray(normal,float),(len(s),3)); N=un(N-D*(N*D).sum(1,keepdims=True)); T=np.stack([D,N,np.cross(D,N)],2)@A.T
        g=s.copy(); R=g.R(); R[:,I[n]]=T; g.put(R); return Seq.mix(s,g,w,[I[n]],hips=False)
    def soles(s,R=None,P=None):
        """Lowest point of each shoe."""
        R=s.R() if R is None else R; P=s.fk(R) if P is None else P; o=[]
        for x in('Left','Right'):
            f,t=I[x+'Foot'],I[x+'ToeBase']; o.append(np.stack([P[:,f]+np.einsum('nij,j->ni',R[:,f],s.b.heel[x]),P[:,t]+np.einsum('nij,j->ni',R[:,t],s.b.ball[x]),P[:,t]+np.einsum('nij,j->ni',R[:,t],s.b.toe[x])],1))
        return np.stack(o,1)
    def ground(s,air=None,smooth=2):
        """Stands the body on the floor: the lower shoe touches it, or is as far above it as air says."""
        o=s.copy(); z=s.soles()[...,2].min((1,2)); 
        if smooth and len(z)>4: k=np.exp(-.5*(np.arange(-4,5)/smooth)**2); k/=k.sum(); z=np.maximum(np.convolve(np.pad(z,4,'edge'),k,'valid'),z-.02) if False else np.convolve(np.pad(z,4,'edge'),k,'valid')
        o.h[:,2]-=z-(0 if air is None else air); return o
    def flat(s,most=1.):
        """Puts feet that are nearly down flat down, so nobody tiptoes on air."""
        z=s.soles(); o=s
        for k,x in enumerate(('Left','Right')):
            R=o.R(); f,t=I[x+'Foot'],I[x+'ToeBase']; low=z[:,k,:,2].min(1); w=(1-ease((low-.03)/.12))*most; fw=R[:,f]@np.array([1.,0,0]); pitch=np.degrees(np.arcsin(np.clip(fw[:,2],-1,1))); want=pitch*(1-w); ax=np.cross(fw,[0,0,1.]); ax/=np.linalg.norm(ax,axis=1)[:,None]+1e-9; r=Q.from_rotvec(np.radians(want-pitch)[:,None]*ax).as_matrix(); P=o.fk(); a=P[:,f].copy(); R[:,f]=r@R[:,f]; R[:,t]=R[:,f]; o=o.copy().put(R)
        return o
    def centre(s,x=0.): o=s.copy(); o.h[:,:2]-=o.h[:1,:2]; o.h[:,0]+=x; return o
def take(body,name,a,b,face=None,at=None,mirror=False,step=2):
    """Frames a to b of a recording at 60 a second. face: 'chest', 'hips' or a limb whose reach at frame `at` points forward."""
    m=clip(name); fr=np.arange(max(1,a),min(b,m.n),step); i=m.i; k=body.leg/abs(m.P[0,i['LeftUpLeg'],1]-m.P[0,i['LeftFoot'],1])
    if face in(None,'chest'): lr=(m.P[fr,i['LeftArm']]-m.P[fr,i['RightArm']]).mean(0); f=np.cross(lr,[0,1,0])
    elif face=='hips': lr=(m.P[fr,i['LeftUpLeg']]-m.P[fr,i['RightUpLeg']]).mean(0); f=np.cross(lr,[0,1,0])
    elif face=='go': f=m.P[fr[-1],i['Hips']]-m.P[fr[0],i['Hips']]
    elif face.endswith('Foot'): f=m.P[at,i[face]]-m.P[at,i['Hips']]
    else: f=m.P[at,i[face]]-m.P[at,i['Neck']]
    f=C@f; y=-math.atan2(f[1],f[0]); Y=Q.from_euler('z',y).as_matrix(); R=np.zeros((len(fr),J,3,3))
    for b_ in BONES:
        s_=SRC[b_]
        if b_ in KID or b_.endswith('Hand'): q=b_.replace('Hand','ForeArm') if b_.endswith('Hand') else b_; ds=C@(m.P[0,i[SRC[KID[q]]]]-m.P[0,i[SRC[q]]]); A=minrot(body.H[KID[q]]-body.H[q],ds)
        else: A=np.eye(3)
        R[:,I[b_]]=Y@C@m.R[fr,i[s_]]@m.R[0,i[s_]].T@C.T@A
    h=np.einsum('ij,nj->ni',Y@C,m.P[fr,i['Hips']])*k; h[:,:2]-=h[0,:2]; s=Seq(body,None,h).put(R); return s.flip() if mirror else s
def loop(s,lo,hi,fade=14,least=40):
    """The stretch between lo and hi ticks long that closes best on itself, joined softly."""
    P=s.fk(); P=P-P[:,:1]*[1,1,0]; V=np.gradient(P,axis=0)*4; best=(1e9,)
    for a in range(0,len(s)-lo-fade,2):
        for n in range(lo,min(hi,len(s)-a-fade),2):
            d=np.linalg.norm(P[a]-P[a+n],axis=1).mean()+np.linalg.norm(V[a]-V[a+n],axis=1).mean()
            if d<best[0]: best=(d,a,n)
    d,a,n=best; o=s.pick(np.arange(a,a+n)); f=min(fade,n//2); o.h[:,:2]-=np.linspace(0,1,n)[:,None]*(s.h[a+n,:2]-s.h[a,:2]); o.h[:,:2]-=o.h[:1,:2]
    tail=s.pick(np.arange(a+n,a+n+f)); tail.h[:,:2]-=tail.h[:1,:2]; m=Seq.mix(tail,o.pick(np.arange(f)),ease(np.arange(f)/f)); o.q[:f]=m.q; o.h[:f]=m.h; print('loop',round(d,3),'at',a,'length',n); return o
def join(a,b,n):
    """b follows a, the last n ticks of a melting into the start of b."""
    if n<=0: return a+b
    m=Seq.mix(a.pick(np.arange(len(a)-n,len(a))),b.pick(np.arange(n)),ease((np.arange(n)+1)/(n+1))); return a.pick(np.arange(len(a)-n))+m+b.pick(np.arange(n,len(b)))
