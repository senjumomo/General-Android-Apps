"""Cloth that cannot leave the body: every point is held within reach of where the skinned garment has it, and never sinks below the skin."""
import numpy as np, numba as nb
@nb.njit(cache=True,fastmath=True)
def normals(p,tri,n):
    n[:]=0
    for k in range(len(tri)):
        a,b,c=tri[k]; ux,uy,uz=p[b]-p[a]; vx,vy,vz=p[c]-p[a]; x=uy*vz-uz*vy;y=uz*vx-ux*vz;z=ux*vy-uy*vx
        for i in(a,b,c): n[i,0]+=x;n[i,1]+=y;n[i,2]+=z
    for i in range(len(n)): l=(n[i,0]**2+n[i,1]**2+n[i,2]**2)**.5+1e-12; n[i]/=l
@nb.njit(cache=True,fastmath=True)
def step(p,v,s0,s1,n0,n1,E,L,kE,B,LB,kB,pin,deep,far,sub,it,g,damp):
    N=len(p); q=p.copy(); dt=1/60/sub
    for u in range(sub):
        w=(u+1)/sub; pw=u/sub
        for i in range(N):
            for c in range(3): q[i,c]=p[i,c]; v[i,c]*=damp; 
            v[i,2]-=g*dt
            for c in range(3): p[i,c]+=v[i,c]*dt
        for _ in range(it):
            for k in range(len(B)):
                a,b=B[k]; dx=p[b,0]-p[a,0];dy=p[b,1]-p[a,1];dz=p[b,2]-p[a,2]; l=(dx*dx+dy*dy+dz*dz)**.5+1e-9; m=.5*kB*(l-LB[k])/l; p[a,0]+=dx*m;p[a,1]+=dy*m;p[a,2]+=dz*m;p[b,0]-=dx*m;p[b,1]-=dy*m;p[b,2]-=dz*m
            for k in range(len(E)):
                a,b=E[k]; dx=p[b,0]-p[a,0];dy=p[b,1]-p[a,1];dz=p[b,2]-p[a,2]; l=(dx*dx+dy*dy+dz*dz)**.5+1e-9; m=.5*(1. if l>L[k] else kE)*(l-L[k])/l; p[a,0]+=dx*m;p[a,1]+=dy*m;p[a,2]+=dz*m;p[b,0]-=dx*m;p[b,1]-=dy*m;p[b,2]-=dz*m
            for i in range(N):
                d=0.;r=0.; D=np.empty(3)
                for c in range(3): s=s0[i,c]+(s1[i,c]-s0[i,c])*w; D[c]=(p[i,c]-s)*(1-pin[i]); 
                nn=n0[i]*(1-w)+n1[i]*w; d=D[0]*nn[0]+D[1]*nn[1]+D[2]*nn[2]
                if d<-deep[i]:
                    for c in range(3): D[c]+=nn[c]*(-deep[i]-d)
                r=(D[0]**2+D[1]**2+D[2]**2)**.5
                if r>far[i]:
                    for c in range(3): D[c]*=far[i]/r
                for c in range(3): p[i,c]=s0[i,c]+(s1[i,c]-s0[i,c])*w+D[c]
        for i in range(N):
            # what rests on the skin is carried along with it
            nn=n1[i]; d=0.
            for c in range(3): d+=(p[i,c]-(s0[i,c]+(s1[i,c]-s0[i,c])*w))*nn[c]
            f=.5 if d<-deep[i]*.7 else .06
            for c in range(3): v[i,c]=((p[i,c]-q[i,c])*(1-f)+(s1[i,c]-s0[i,c])/sub*f)/dt
class Drape:
    def __init__(s,o,pin,deep,far,slack=1.02,press=.25,bend=.05,grav=6.,sub=5,it=7,damp=.985):
        m=o.data; s.n=len(m.vertices); m.calc_loop_triangles(); s.tri=np.array([t.vertices for t in m.loop_triangles],np.int64); E=np.array([e.vertices for e in m.edges],np.int64); x=np.array([v.co for v in m.vertices],np.float64)
        ed={}
        for t in s.tri:
            for i in range(3): a,b,c=t[i],t[(i+1)%3],t[(i+2)%3]; ed.setdefault((min(a,b),max(a,b)),[]).append(c)
        have=set(map(tuple,np.sort(E,1))); extra=[(min(v),max(v)) for v in ed.values() if len(v)==2]; diag=[k for k in ed if k not in have]
        nb_=[[] for _ in range(s.n)]
        for a,b in E: nb_[a].append(b); nb_[b].append(a)
        far2=[]  # two steps along the weave, for stiffness
        for i,l in enumerate(nb_):
            for a in range(len(l)):
                for b in range(a+1,len(l)):
                    u=x[l[a]]-x[i];w=x[l[b]]-x[i]
                    if u@w<-.8*np.linalg.norm(u)*np.linalg.norm(w): far2.append((l[a],l[b]))
        s.E=np.concatenate([E,np.array(diag,np.int64).reshape(-1,2)]); s.B=np.array(far2+[e for e in extra if e in have],np.int64).reshape(-1,2); s.L=np.linalg.norm(x[s.E[:,0]]-x[s.E[:,1]],axis=1)*slack; s.LB=np.linalg.norm(x[s.B[:,0]]-x[s.B[:,1]],axis=1)*slack
        s.pin=1-(1-np.asarray(pin,np.float64))**(1/ (sub*it)); s.deep=np.asarray(deep,np.float64); s.far=np.asarray(far,np.float64); s.k=(press,bend,grav,sub,it,damp); s.p=None; s.nn=np.zeros((s.n,3))
    def go(s,x):
        x=x.astype(np.float64); n=np.zeros((s.n,3)); normals(x,s.tri,n)
        if s.p is None: s.p=x.copy(); s.v=np.zeros_like(x); s.x=x; s.nn=n
        pr,be,g,sub,it,da=s.k; step(s.p,s.v,s.x,x,s.nn,n,s.E,s.L,pr,s.B,s.LB,be,s.pin,s.deep,s.far,sub,it,g,da); s.x=x; s.nn=n; return s.p
