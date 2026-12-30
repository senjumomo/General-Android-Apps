"""Writes down each fighter's skeleton at rest, which book.py fits the recordings to. Run again after changing a body in cast.py."""
from cast import *
for who in ('flag','bass','red'):
    clean(); c=globals()[who](); np.savez(WORK+f'/rest_{who}.npz',**{k:np.stack([v[1],v[2]]) for k,v in c['R'].items()},sole=c['sole'])
