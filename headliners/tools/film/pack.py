"""pack.py filmdir [who...]: crops the pictures, notes where each one goes, and writes the .pak files the game reads."""
import sys,os,io,json,struct,glob; from concurrent.futures import ProcessPoolExecutor; from PIL import Image
D=sys.argv[1]; OUT=os.path.dirname(os.path.abspath(__file__))+'/../../src/main/assets/fighters/'; X0,Z1=-2.75/2,2.4; Q=int(os.environ.get('Q','80'))
def layer(a):
    path,px,u=a
    if not os.path.exists(path): return struct.pack('>ffi',0,0,0)
    im=Image.open(path).convert('RGBA'); box=im.getchannel('A').point(lambda v:255 if v>8 else 0).getbbox()
    if not box: return struct.pack('>ffi',0,0,0)
    b=io.BytesIO(); im.crop(box).save(b,'WEBP',quality=Q,method=4,alpha_quality=85); d=b.getvalue(); return struct.pack('>ffi',X0*u+box[0]/px,Z1*u-box[1]/px,len(d))+d
def pack(who,d,name,metas,ex):
    J=[]; 
    for m in metas:
        for t in (m['two'] if d else m['pics']):
            p=f"{D}/{who}{d}_{m['name']}_{t}"; J+=[(p+'.png',m['px'],m['u']),(p+'_f.png',m['px'],m['u'])]
    L=iter(ex.map(layer,J,chunksize=8)); o=struct.pack('>fi',metas[0]['px'],len(metas)); n=0
    for m in metas:
        N=m['name'].encode(); at=m['at2'] if d else m['at']; pics=m['two'] if d else m['pics']; cyc=m['cyc']*m['u'] if m['name'] in('walk','back') else m['cyc']; o+=struct.pack('>b',len(N))+N+struct.pack('>fh',cyc,len(at))+struct.pack(f'>{len(at)}h',*at)+struct.pack('>h',len(pics))
        for t in pics: f=m['frames'][str(t)]; u=m['u']; o+=struct.pack('>7f',f['head'][0]*u,f['head'][1]*u,f['head'][2],f['near'][0]*u,f['near'][1]*u,f['far'][0]*u,f['far'][1]*u)+next(L)+next(L); n+=1
    open(OUT+name+'.pak','wb').write(o); print(name,n,'pictures',len(o)//1024,'KB',flush=True)
if __name__=='__main__':
    with ProcessPoolExecutor(4) as ex:
        for who in sys.argv[2:] or('flag','bass','red'):
            M=[json.load(open(f)) for f in sorted(glob.glob(f'{D}/{who}_*.json'))]
            for d in(0,1): pack(who,d,('still_' if 'still' in D else '')+who+str(d),M,ex)
