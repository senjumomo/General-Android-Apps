"""Reads motion capture. Everything downloaded or worked out along the way lives in the folder $FILM."""
import os
import numpy as np
WORK=os.path.abspath(os.environ.get('FILM','film_work'))
def rot(ax,d):
    d=np.radians(d); c,s=np.cos(d),np.sin(d); o=np.ones_like(d); z=np.zeros_like(d)
    m={'X':[[o,z,z],[z,c,-s],[z,s,c]],'Y':[[c,z,s],[z,o,z],[-s,z,c]],'Z':[[c,-s,z],[s,c,z],[z,z,o]]}[ax]
    return np.moveaxis(np.array(m),(0,1),(-2,-1))
class Bvh:
    """World rotations and positions of every joint, y up. Frame 0 is the T pose."""
    def __init__(s,path):
        t=open(path).read().split('MOTION'); s.names=[];s.par=[];s.off=[];s.ch=[];st=[];end=False
        for l in t[0].split('\n'):
            w=l.split()
            if not w: continue
            if w[0] in('ROOT','JOINT'): s.names.append(w[1]);s.par.append(st[-1] if st else -1);s.off.append(None);s.ch.append([]);cur=len(s.names)-1
            elif w[0]=='End': end=True; cur=None
            elif w[0]=='{': st.append(cur if cur is not None else -9)
            elif w[0]=='}': st.pop()
            elif w[0]=='OFFSET' and st[-1]!=-9: s.off[st[-1]]=np.array(list(map(float,w[1:4])))
            elif w[0]=='CHANNELS': s.ch[st[-1]]=w[2:]
        L=t[1].strip().split('\n'); s.dt=float(L[1].split()[-1]); D=np.array([list(map(float,l.split())) for l in L[2:] if l.strip()],np.float32); s.n=len(D)
        J=len(s.names); s.R=np.zeros((s.n,J,3,3)); s.P=np.zeros((s.n,J,3)); k=0
        for j in range(J):
            r=np.broadcast_to(np.eye(3),(s.n,3,3)); p=np.broadcast_to(s.off[j],(s.n,3)).copy()
            for c in s.ch[j]:
                if c.endswith('position'): 
                    if j==0: p[:,'XYZ'.index(c[0])]=D[:,k]
                else: r=r@rot(c[0],D[:,k])
                k+=1
            q=s.par[j]
            if q<0: s.R[:,j]=r;s.P[:,j]=p
            else: s.R[:,j]=s.R[:,q]@r; s.P[:,j]=s.P[:,q]+np.einsum('nij,nj->ni',s.R[:,q],p)
        s.i={n:i for i,n in enumerate(s.names)}
