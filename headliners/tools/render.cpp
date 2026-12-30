// Renders the Headliners fighters: signed-distance bodies, ray marched and lit, one sprite per pose.
// Usage: render jobs.txt   each line: out who dress scale puff pose[15]     (who: 0 flag, 1 bass, 2 red, 10+ props)
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <functional>
#include <sstream>
#include <string>
#include <vector>
#include <algorithm>
using namespace std;
typedef float F;
struct V { F x=0,y=0,z=0; V(){} V(F a,F b,F c):x(a),y(b),z(c){} };
static inline V operator+(V a,V b){return V(a.x+b.x,a.y+b.y,a.z+b.z);} static inline V operator-(V a,V b){return V(a.x-b.x,a.y-b.y,a.z-b.z);}
static inline V operator*(V a,F k){return V(a.x*k,a.y*k,a.z*k);} static inline V operator*(V a,V b){return V(a.x*b.x,a.y*b.y,a.z*b.z);}
static inline F dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;} static inline F len(V a){return sqrtf(dot(a,a));} static inline V norm(V a){return a*(1/max(1e-6f,len(a)));}
static inline V cross(V a,V b){return V(a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x);} static inline F cl(F x,F a=0,F b=1){return x<a?a:x>b?b:x;}
static inline F mixf(F a,F b,F k){return a+(b-a)*k;} static inline V mixv(V a,V b,F k){return a+(b-a)*k;} static inline F ss(F a,F b,F x){x=cl((x-a)/(b-a));return x*x*(3-2*x);}
static inline F smin(F a,F b,F k){F h=max(k-fabsf(a-b),0.f)/k;return min(a,b)-h*h*k*.25f;}
static F hsh(int x,int y,int z){unsigned n=x*374761393u+y*668265263u+z*2147483647u; n=(n^(n>>13))*1274126177u; return ((n^(n>>16))&0xffffff)/16777215.f;}
static F noise(V p){int x=floorf(p.x),y=floorf(p.y),z=floorf(p.z);F u=p.x-x,v=p.y-y,w=p.z-z;u=u*u*(3-2*u);v=v*v*(3-2*v);w=w*w*(3-2*w);
 auto L=[&](int k){return mixf(mixf(hsh(x,y,z+k),hsh(x+1,y,z+k),u),mixf(hsh(x,y+1,z+k),hsh(x+1,y+1,z+k),u),v);};return mixf(L(0),L(1),w);}
static F fbm(V p,int n=4){F s=0,a=.5f;for(int i=0;i<n;i++){s+=a*noise(p);p=V(p.x*2.03f+7,p.y*2.01f+3,p.z*2.02f+5);a*=.5f;}return s;}
static V hex(unsigned c){auto f=[](F v){return powf(v/255.f,2.2f);};return V(f(c>>16&255),f(c>>8&255),f(c&255));}

struct Fr{V o,x,y,z;V in(V p)const{V d=p-o;return V(dot(d,x),dot(d,y),dot(d,z));}V out(V p)const{return o+x*p.x+y*p.y+z*p.z;}};
enum T{RC,EL,BX,TO,PAIL,CYL};
struct P{T t;V a,b;F r0,r1;Fr f;V h;V c;F br;};
enum M{SKIN,SHIRT,TEE,COAT,PUFFER,SLEEVE,PANTS,SHOE,SOLE,BAND,METAL,CLOTH,CORD,PLASTIC,WATER,HAIR,LENS,BLACK,CONE,PATCH,LEATHER};
struct G{int m;F k;vector<P> p;Fr f;Fr f2;F l0=52,l1=52;int tag=0;V c;F br=0;function<F(V,F)> warp;};

static F rcone(V p,V a,V b,F r1,F r2){V ba=b-a;F l2=dot(ba,ba),rr=r1-r2,a2=l2-rr*rr,il2=1/l2;V pa=p-a;F y=dot(pa,ba),z=y-l2;V q=pa*l2-ba*y;F x2=dot(q,q),y2=y*y*l2,z2=z*z*l2;
 F k=(rr>0?1:-1)*rr*rr*x2;if((z>0?1:-1)*a2*z2>k)return sqrtf(x2+z2)*il2-r2;if((y>0?1:-1)*a2*y2<k)return sqrtf(x2+y2)*il2-r1;return(sqrtf(x2*a2*il2)+y*rr)*il2-r1;}
static F prim(const P&q,V p){switch(q.t){
 case RC:return rcone(p,q.a,q.b,q.r0,q.r1);
 case EL:{V l=q.f.in(p);V s(l.x/q.h.x,l.y/q.h.y,l.z/q.h.z);F k0=len(s);V s2(s.x/q.h.x,s.y/q.h.y,s.z/q.h.z);F k1=len(s2);return k1<1e-6f?-min(q.h.x,min(q.h.y,q.h.z)):k0*(k0-1)/k1;}
 case BX:{V l=q.f.in(p);V d(fabsf(l.x)-q.h.x+q.r0,fabsf(l.y)-q.h.y+q.r0,fabsf(l.z)-q.h.z+q.r0);V m(max(d.x,0.f),max(d.y,0.f),max(d.z,0.f));return len(m)+min(max(d.x,max(d.y,d.z)),0.f)-q.r0;}
 case TO:{V l=q.f.in(p);F a=sqrtf(l.x*l.x/(q.h.x*q.h.x)+l.z*l.z/(q.h.z*q.h.z));F R=(a-1)*min(q.h.x,q.h.z);return sqrtf(R*R+l.y*l.y)-q.r0;}
 case PAIL:{V l=q.f.in(p);F r=sqrtf(l.x*l.x+l.z*l.z);F R=mixf(q.r1,q.r0,cl(l.y/q.h.y));F w=fabsf(r-R+1.2f)-1.2f;F o=max(w*.97f,max(-l.y,l.y-q.h.y));F bot=max(r-q.r1,fabsf(l.y-1.5f)-1.5f);return min(o,bot);}
 case CYL:{V l=q.f.in(p);F r=sqrtf(l.x*l.x+l.z*l.z)-q.h.x+q.r0,y=fabsf(l.y)-q.h.y+q.r0;return min(max(r,y),0.f)+sqrtf(max(r,0.f)*max(r,0.f)+max(y,0.f)*max(y,0.f))-q.r0;}
 }return 1e9;}

struct Dress{V skin,top,under,trim,legs,shoe,sole,hair,prop;};
static Dress dress(int w,int d){
 static unsigned c[3][2][9]={{{0x94664A,0x1B1D25,0x343846,0xF0EDE6,0x17181E,0x121318,0xE4E1DA,0x1C1412,0x1E8E4E},{0x94664A,0x6A1838,0x8E2C52,0xF2DDB0,0x2A2838,0xE4E1DA,0xB9B4C4,0x1C1412,0x1E8E4E}},
 {{0x7C5540,0xE9E2D0,0xF1F0EE,0x191E33,0x22374F,0xEFEEEA,0xD8D9DD,0x151010,0xB9BDC9},{0x7C5540,0x2E5C4C,0x23252E,0x15171F,0x5E5140,0x23252E,0xE4E1DA,0x151010,0xB9BDC9}},
 {{0xA87453,0xB8121F,0x8F7C67,0x16181F,0x2F3846,0x1D1F27,0xE4E1DA,0x151010,0xD8261B},{0xA87453,0x1B52B4,0xC9BDA6,0x16181F,0x2C2D36,0xE4E1DA,0xB9B4C4,0x151010,0xE08E12}}};
 unsigned*q=c[w][d];Dress r;V*o=&r.skin;for(int i=0;i<9;i++)o[i]=hex(q[i]);return r;}

struct Scene{vector<G> g;Dress d;int who=0;F puff=0;Fr torso;Fr headF;F headR=0;bool raised=false;V light[3];
 G&add(int m,F k=1,int tag=0){g.emplace_back();g.back().m=m;g.back().k=k;g.back().tag=tag;return g.back();}
 void done(){for(auto&q:g){V lo(1e9,1e9,1e9),hi(-1e9,-1e9,-1e9);for(auto&p:q.p){if(p.t==RC){p.c=(p.a+p.b)*.5f;p.br=len(p.a-p.b)*.5f+max(p.r0,p.r1);}else if(p.t==PAIL){p.c=p.f.out(V(0,p.h.y/2,0));p.br=p.h.y*.5f+p.r0+4;}else if(p.t==TO){p.c=p.f.o;p.br=max(p.h.x,p.h.z)+p.r0;}else{p.c=p.f.o;p.br=len(p.h);}
  p.br+=q.k*.3f;V r(p.br,p.br,p.br);V a=p.c-r,b=p.c+r;lo=V(min(lo.x,a.x),min(lo.y,a.y),min(lo.z,a.z));hi=V(max(hi.x,b.x),max(hi.y,b.y),max(hi.z,b.z));}q.c=(lo+hi)*.5f;q.br=0;for(auto&p:q.p)q.br=max(q.br,len(p.c-q.c)+p.br);q.br+=6;}}
 static F raw(const G&q,V p){F d=1e9;for(auto&r:q.p)d=d>1e8?prim(r,p):smin(d,prim(r,p),q.k);return q.warp?q.warp(p,d):d;}
 F map(V p,const vector<int>&s,int*id=nullptr)const{F d=1e9;for(int i:s){const G&q=g[i];F b=len(p-q.c)-q.br;if(b>d)continue;if(b>12){d=min(d,b+3);continue;}F e=raw(q,p);if(e<d){d=e;if(id)*id=i;}}return d;}
};
static P rc(V a,V b,F r0,F r1){P p;p.t=RC;p.a=a;p.b=b;p.r0=r0;p.r1=r1;if(len(a-b)<.01f)p.b=a+V(0,.02f,0);return p;}
static P el(Fr f,V o,V h){P p;p.t=EL;p.f=f;p.f.o=f.out(o);p.h=h;return p;}
static P bx(Fr f,V o,V h,F r){P p;p.t=BX;p.f=f;p.f.o=f.out(o);p.h=h;p.r0=r;return p;}
static P to(Fr f,V o,F rx,F rz,F r){P p;p.t=TO;p.f=f;p.f.o=f.out(o);p.h=V(rx,r,rz);p.r0=r;return p;}
static P cyl(Fr f,V o,F r,F h,F rd){P p;p.t=CYL;p.f=f;p.f.o=f.out(o);p.h=V(r,h,r);p.r0=rd;return p;}
static Fr along(V a,V b,V up){Fr f;f.o=a;f.y=norm(b-a);f.x=norm(cross(f.y,up));f.z=cross(f.x,f.y);return f;}
static Fr turn(Fr f,V o,F ax,F ay,F az){Fr r=f;r.o=f.out(o);auto rot=[](V&a,V&b,F t){V c=a*cosf(t)+b*sinf(t),d=b*cosf(t)-a*sinf(t);a=c;b=d;};rot(r.y,r.z,ax);rot(r.z,r.x,ay);rot(r.x,r.y,az);return r;}

static void joint(F x0,F y0,F x1,F y1,F a,F b,F bend,F&kx,F&ky){F dx=x1-x0,dy=y1-y0,L=max(1.f,hypotf(dx,dy)),d=cl(L,1,a+b-.5f);F al=(a*a-b*b+d*d)/(2*d),out=sqrtf(max(0.f,a*a-al*al))*bend,ux=dx/L,uy=dy/L;kx=x0+ux*al-uy*out;ky=y0+uy*al+ux*out;}

static void body(Scene&s,int who,const F*v,F puff){
 s.who=who;s.puff=puff;const F big=who==1?1.13f:1,arm=who==1?1.16f:who==0?1.03f:1;
 F hx=v[0],hy=v[1],th=v[2]*M_PI/180,sp=v[14]*M_PI/180;
 auto W=[&](F x,F y,F z){F dx=x-hx,dy=y-hy;return V(hx+dx*cosf(sp)+dy*sinf(sp),hy+dy*cosf(sp)-dx*sinf(sp),z);}; // clockwise spin about the hips
 auto D=[&](V a){return V(a.x*cosf(sp)+a.y*sinf(sp),a.y*cosf(sp)-a.x*sinf(sp),a.z);};
 auto lx=[&](F x,F u){return hx+x*cosf(th)+u*sinf(th);};auto ly=[&](F x,F u){return hy+u*cosf(th)-x*sinf(th);};
 F yaw=v[15]*M_PI/180;Fr t;t.o=W(hx,hy,0);t.y=D(V(sinf(th),cosf(th),0));V fw=D(V(cosf(th),-sinf(th),0));t.z=norm(fw*sinf(yaw)+V(0,0,1)*cosf(yaw));t.x=norm(cross(t.y,t.z));s.torso=t; // x: his left, away from us
 Fr pel=t;{F tp=th*.35f;pel.y=D(V(sinf(tp),cosf(tp),0));V f2=D(V(cosf(tp),-sinf(tp),0));F py=mixf(.70f,yaw,.55f);pel.z=norm(f2*sinf(py)+V(0,0,1)*cosf(py));pel.x=norm(cross(pel.y,pel.z));}
 // ---- limbs, placed exactly where the game thinks they are
 F cx=lx(0,80),cy=ly(0,80);struct L{V s,e,h;}A[2];
 for(int i=0;i<2;i++){F so=i?30.5f*cosf(yaw):-35*cosf(yaw),sx=lx(so,i?78:76),sy=ly(so,i?78:76),x=cx+v[i?6:4],y=cy+v[i?7:5];F l=hypotf(x-sx,y-sy);if(l>103){x=sx+(x-sx)/l*103;y=sy+(y-sy)/l*103;}
  F ex,ey;joint(sx,-sy,x,-y,52,52,1,ex,ey);ey=-ey;F c=cosf(th),q=sinf(th);F rx=(x-hx)*c-(y-hy)*q,ru=(x-hx)*q+(y-hy)*c;F ov=expf(-powf((rx+2)/46,2))*ss(-20,10,ru)*(1-ss(82,112,ru));
  F hz=i?-16-10*ov:22+(who==1?34:26)*ov;F erx=(ex-hx)*c-(ey-hy)*q;F eo=expf(-powf(erx/40,2));F eu=(ex-hx)*q+(ey-hy)*c;F hiE=ss(86,100,eu)*ss(44,30,fabsf(erx-8)),hiH=ss(92,108,ru)*ss(48,34,fabsf(rx-8));if(!i){hz=mixf(hz,0,hiH);s.raised=hiH>.35f||hiE>.35f;}F ez=mixf(32+13*eo,0,hiE);A[i].s=W(sx,sy,i?-31*sinf(yaw):31*sinf(yaw));A[i].e=W(ex,ey,i?-30:ez);A[i].h=W(x,y,hz);}
 L B[2];for(int i=0;i<2;i++){F sx=hx+(i?9:-10),sy=hy-2,x=v[i?10:8],y=v[i?11:9]+16;F l=hypotf(x-sx,y-sy);if(l>137){x=sx+(x-sx)/l*137;y=sy+(y-sy)/l*137;}F ex,ey;joint(sx,-sy,x,-y,70,68.5,-1,ex,ey);ey=-ey;
  B[i].s=W(sx,sy,i?-11:11);B[i].e=W(ex,ey,i?-17:19);B[i].h=W(x,y,i?-17:15);}
 V up(0,0,1);
 // ---- torso
 auto trunk=[&](G&q,F o){q.f=t;q.p.push_back(el(t,V(0,55,0),V(33*big+o,34+o,(who==1?24:21)+o)));q.p.push_back(el(t,V(0,22,who==1?4:1),V((who==1?33:26)+o,31+o,(who==1?26:18)+o)));q.p.push_back(rc(t.out(V(-29*big,75,-2)),t.out(V(29*big,75,-2)),12*big+o,12*big+o));
  q.p.push_back(rc(t.out(V(-9,85,-2)),t.out(V(9,85,-2)),9+o,9+o));q.p.push_back(el(pel,V(0,0,0),V((who==1?33:29)+o*1.6f+1,22+o,(who==1?26:22)+o*1.6f+1)));};
 F hem=who==0?-19:who==1?-15:-12;
 if(who==0){G&q=s.add(SHIRT,16);trunk(q,1.5f);q.warp=[t,pel,hem](V p,F d){V l=t.in(p);F f=sinf(l.y*.16f+l.x*.09f+2*sinf(l.x*.07f+l.z*.1f))*.7f+sinf(l.y*.31f-l.x*.13f+1)*.35f*ss(40,0,l.y);
   F v=l.z>0?(fabsf(l.x-1)-max(0.f,(l.y-54)*.34f)):9;F cut=max(d+f,hem-pel.in(p).y);return v<0?max(cut,cut+ss(0,-3,v)*3.f):cut;};
  G&c=s.add(SKIN,16);trunk(c,-1.2f);c.f=t;
  G&k=s.add(CORD,2,1);k.f=t; // collar
  for(int i=-1;i<2;i+=2){Fr f=turn(t,V(i*10.5f,77,17),-.65f,i*.42f,i*-.42f);k.p.push_back(bx(f,V(0,0,0),V(5.6f,11,1.3f),1.2f));}
  G&n=s.add(METAL,.5f);n.f=t;for(int i=0;i<=16;i++){F a=(i-8)/8.f;n.p.push_back(el(t,V(a*9.5f,60+24*a*a,21.5f-6*a*a),V(.95f,.95f,.95f)));}}
 if(who==1){G&q=s.add(TEE,16);trunk(q,0);q.warp=[t,pel](V p,F d){V l=t.in(p);F f=sinf(l.y*.17f+l.x*.11f+2*sinf(l.x*.06f))*.6f+sinf(l.y*.3f-l.x*.2f)*.35f*ss(46,6,l.y);return max(d+f,-12-pel.in(p).y);};
  G&j=s.add(COAT,16);trunk(j,4.5f);j.warp=[t,pel,hem](V p,F d){V l=t.in(p);F f=sinf(l.y*.13f+l.x*.08f+1.5f*sinf(l.x*.09f+l.y*.03f))*.8f;F open=17+(72-l.y)*.05f-max(0.f,l.y-70)*.3f;F cut=l.z>0?open-fabsf(l.x):-5;return max(max(d+f,-(d+f+3.f)),max(cut,hem-pel.in(p).y));};
  G&k=s.add(COAT,3,1);k.f=t;for(int i=-1;i<2;i+=2){Fr f=turn(t,V(i*17.f,80,15),-.9f,i*.55f,i*-.25f);k.p.push_back(bx(f,V(0,0,0),V(8.f,9.5f,1.7f),1.6f));}
  G&n=s.add(METAL,.5f);n.f=t;n.p.push_back(to(turn(t,V(0,82,3),.62f,0,0),V(0,0,0),15,17,.8f));
  for(int i=0;i<4;i++)for(int a=-1;a<2;a+=2)n.p.push_back(el(t,V(a*22.5f,66-i*21,i==0?22:27),V(1.9f,1.9f,1.7f)));}
 if(who==2){F o=6+puff*17;G&c=s.add(TEE,16);trunk(c,0);c.warp=[pel](V p,F d){return max(d,-13-pel.in(p).y);};
  G&q=s.add(PUFFER,14);trunk(q,o);q.warp=[t,pel,hem,puff](V p,F d){V l=t.in(p);F ph=(l.y+1.6f*sinf(l.x*.12f+l.z*.05f))/13.5f;F r=fabsf(sinf(ph*M_PI));F f=(1-sqrtf(r))*(3.4f+puff*2)+sinf(l.x*.42f+floorf(ph)*2.1f)*.45f*r;F open=8.5f-puff*6;F cut=l.z>0?open-fabsf(l.x-1):-5;return max(max(d+f,-(d+f+5)),max(cut,hem-pel.in(p).y));};
  G&k=s.add(PUFFER,4,1);k.f=t;k.p.push_back(to(t,V(0,87,1),18.5f,17.5f,5.2f));k.p.push_back(to(t,V(0,95,1.5f),17.8f,16.8f,4.7f));k.warp=[t](V p,F d){V l=t.in(p);return max(d,l.z>0?7.5f-fabsf(l.x-1):-5.f);};}
 {G&n=s.add(SKIN,6);n.f=t;n.p.push_back(rc(t.out(V(0,80,-1)),t.out(V(0,112,4)),13.5f*big,12*big));}
 if(who==0){G&k=s.add(CLOTH,5);k.f=t;k.p.push_back(to(turn(t,V(0,90,2),.16f,0,.05f),V(0,0,0),18,17,5.4f));k.p.push_back(to(turn(t,V(0,85,4),.32f,0,-.05f),V(0,0,0),19.5f,18.5f,4.6f));
  k.warp=[t](V p,F d){V l=t.in(p);F a=atan2f(l.x,l.z);return d+sinf(l.y*1.1f+a*3)*.7f+sinf(a*11+l.y*.4f)*.35f;};
  G&w=s.add(SOLE,3);w.f=t;w.p.push_back(el(t,V(-17,86,13),V(6.5f,5.5f,5.5f)));w.p.push_back(rc(t.out(V(-19,84,15)),t.out(V(-24,68,19)),2.3f,1.2f));w.p.push_back(rc(t.out(V(-16,84,17)),t.out(V(-13,66,22)),2.2f,1.1f));}
 // ---- arms
 for(int i=0;i<2;i++){L a=A[i];int tag=i?0:2;F g=arm;V dn=norm(a.h-a.e);Fr fu=along(a.s,a.e,up),fl=along(a.e,a.h,up);
  auto wear=[&](int m,F o,F upto,bool fore,F fend){G&q=s.add(m,7,tag);q.f=fu;q.f2=fl;q.p.push_back(rc(a.s,a.s+(a.e-a.s)*.35f,13.6f*g+o,12.8f*g+o));q.p.push_back(rc(a.s,a.s+(a.e-a.s)*upto,12.4f*g+o,9.8f*g+o));if(fore)q.p.push_back(rc(a.e,a.e+(a.h-a.e)*fend,10.f*g+o,mixf(10.f*g,6.9f*g,fend)+o));return s.g.size()-1;};
  if(who==0){{G&q=s.add(SKIN,5,tag);q.f=fl;q.p.push_back(rc(a.s,a.e,11,9.2f));q.p.push_back(rc(a.e,a.e+(a.h-a.e)*.4f,9.8f,10.2f));q.p.push_back(rc(a.e,a.h,9.2f,6.4f));}
   int n=wear(SHIRT,1.6f,1.f,false,0);s.g[n].warp=[fu](V p,F d){V l=fu.in(p);return max(d+sinf(l.y*.28f+l.x*.2f+2*sinf(l.z*.15f))*.7f,l.y-50.f);};
   G&c=s.add(SHIRT,2,tag);c.f=fu;c.p.push_back(cyl(fu,V(0,47,0),12.9f,5,2.2f));
   G&b=s.add(LEATHER,.5f,tag);b.f=fl;b.p.push_back(to(fl,V(0,32,0),8.7f,8.7f,1.3f));b.p.push_back(to(fl,V(0,35.5f,0),8.4f,8.4f,1.2f));
   if(!i){G&r=s.add(BAND,1,tag);r.f=fl;r.p.push_back(cyl(fl,V(0,42,0),8.3f,2.7f,.8f));r.p.push_back(rc(a.e+dn*42+V(0,-7,3),a.e+dn*42+V(-2,-20,5),1.9f,1.7f));}}
  if(who==1){int n=wear(SLEEVE,2.3f,1,true,.9f);s.g[n].warp=[fu,fl](V p,F d){V l=fu.in(p),m=fl.in(p);F f=sinf(l.y*.3f+l.x*.2f+2*sinf(l.z*.12f+1))*.75f*ss(60,44,l.y)+sinf(m.y*.42f+m.x*.16f+1.5f*sinf(m.z*.2f))*.9f*ss(-4,8,m.y);return d+f;};
   G&c=s.add(SLEEVE,2,tag);c.f=fl;c.p.push_back(cyl(fl,V(0,43,0),11,4,2));
   if(!i){G&r=s.add(BAND,1,tag);r.f=fl;r.p.push_back(cyl(fl,V(0,50,0),9.2f,2.4f,.8f));}else{G&r=s.add(METAL,1,tag);r.f=fl;r.p.push_back(cyl(fl,V(0,50,0),9.3f,2.6f,1));r.p.push_back(cyl(turn(fl,V(0,50,9),M_PI/2,0,0),V(0,0,0),5.6f,1.8f,.8f));}}
  if(who==2){int n=wear(SLEEVE,.3f,1,true,.98f);s.g[n].warp=[fl](V p,F d){V m=fl.in(p);return d+sinf(m.y*.4f+m.x*.25f+1.5f*sinf(m.z*.2f))*.6f;};
   int k=wear(PUFFER,4.6f+puff*13,1,false,0);s.g[k].k=8;s.g[k].warp=[fu,puff](V p,F d){V l=fu.in(p);F ph=(l.y+3)/12.5f;F r=fabsf(sinf(ph*M_PI));return max(d+(1-sqrtf(r))*(3+puff*2)+sinf(atan2f(l.x,l.z)*7+floorf(ph)*2)*.45f*r,l.y-55);};
   if(!i){G&b=s.add(PATCH,1,tag);b.f=turn(fu,V(0,20,16.5f+puff*13),0,0,0);b.p.push_back(bx(b.f,V(0,0,0),V(6,7.5f,1.6f),1.4f));}}
  // hand
  Fr h;h.o=a.h;h.y=dn;V ref=fabsf(dn.z)>.9f?V(1,0,0):V(0,0,1);h.x=norm(cross(dn,ref));h.z=cross(h.x,dn);if(h.x.y<0&&fabsf(dn.x)>.35f){h.x=h.x*-1;} // x: back of the hand
  if(fabsf(dn.x)<=.35f)h.x=(h.x.x>0?h.x:h.x*-1);
  G&q=s.add(SKIN,3.2f,tag|4);q.f=h;F z=who==1?1.14f:1.04f;auto H=[&](F x,F y,F w){return h.out(V(x*z,y*z,w*z));};
  q.p.push_back(rc(a.h-dn*5,H(0,3,0),6.4f*g,6.6f*z));P pal=bx(h,V(1.f*z,8*z,0),V(6.4f*z,8.2f*z,8.6f*z),4.6f*z);q.p.push_back(pal);
  G&fi=s.add(SKIN,1.1f,tag|4);fi.f=h;for(int n=0;n<4;n++){F w=-6.6f+n*4.4f,r=2.65f-(n==3?.25f:0);V k0=H(5.0f,13.5f,w),k1=H(1.f,18.6f-(n==0||n==3?.9f:0),w),k2=H(-6.6f,15.5f,w),k3=H(-6.2f,8.5f,w);fi.p.push_back(rc(k0,k1,r*z,r*z));fi.p.push_back(rc(k1,k2,r*z,r*.95f*z));fi.p.push_back(rc(k2,k3,r*.95f*z,r*.85f*z));}
  F side=i?-1:1;fi.p.push_back(rc(H(-1,3,side*8.5f),H(-6,10,side*9.6f),3.2f*z,2.9f*z));fi.p.push_back(rc(H(-6,10,side*9.6f),H(-9.4f,14,side*3.6f),2.9f*z,2.5f*z));
  if(who==0){G&r=s.add(LEATHER,.3f,tag|4);r.f=h;Fr rf=along(H(4,14.5f,-2.2f),H(1,18,-2.2f),up);r.p.push_back(to(rf,V(0,2,0),3.f,3.f,.8f));}
 }
 // ---- legs
 {F o=who==1?3.6f:who==0?1.6f:1.9f,tk=who==1?1.13f:who==0?1:.97f;G&q=s.add(PANTS,9);q.f=pel;q.p.push_back(el(pel,V(0,-3,-1),V(25*big,18,17.5f*big)));Fr fr[4];
  for(int i=0;i<2;i++){L b=B[i];V c=b.e+(b.h-b.e)*.32f;V bk=norm(cross(b.h-b.e,V(0,0,1)));if(bk.x>0&&b.h.y<b.e.y)bk=bk*-1;q.p.push_back(rc(b.s,b.e,17.5f*tk+o,11.8f*tk+o));q.p.push_back(rc(b.e,c+bk*2.2f,11.2f*tk+o,11.6f*tk+o));q.p.push_back(rc(c,b.h+(b.e-b.h)*(who==1?.02f:.04f),10.6f*tk+o,(who==1?8.6f:7.4f)*tk+o));fr[i*2]=along(b.s,b.e,up);fr[i*2+1]=along(b.e,b.h,up);}
  Fr a0=fr[0],a1=fr[1],b0=fr[2],b1=fr[3];F am=who==1?1.15f:who==0?.7f:.85f;q.warp=[=](V p,F d){auto w=[&](const Fr&u,const Fr&l){V m=u.in(p),n=l.in(p);F k=ss(-9,9,n.y)*ss(34,22,len(V(n.x,0,n.z)));return k*(sinf(n.y*.38f+n.x*.18f+1.6f*sinf(n.z*.16f+n.y*.05f))*(.35f+.9f*ss(26,64,n.y)+.7f*ss(16,0,n.y)))*am+(1-k)*(sinf(m.y*.25f+m.x*.2f+1.8f*sinf(m.z*.12f))*(.4f+.7f*ss(52,70,m.y)+.7f*ss(18,0,m.y)))*am;};
    auto sg=[](const Fr&f,V p){V l=f.in(p);l.y-=cl(l.y,0,69);return dot(l,l);};F na=sqrtf(min(sg(a0,p),sg(a1,p))),nb=sqrtf(min(sg(b0,p),sg(b1,p)));F k=ss(-3,3,nb-na);return d+(k>0?k*w(a0,a1):0)+(k<1?(1-k)*w(b0,b1):0);};
  if(who==1)for(int i=0;i<1;i++){G&k=s.add(PANTS,2);k.f=fr[i*2];F z=18.8f;k.p.push_back(bx(k.f,V(0,47,z),V(10,13,3.4f),2.4f));k.p.push_back(bx(k.f,V(0,36.5f,z*1.07f),V(10.8f,4,3.2f),1.4f));}
  for(int i=0;i<2;i++){L b=B[i];F ti=-v[i?13:12]*M_PI/180-sp;Fr f;f.o=W(v[i?10:8],v[i?11:9],b.h.z);{V an=b.h;V sole=D(V(0,-16,0));f.o=an+sole;}f.x=V(cosf(ti),sinf(ti),0);f.y=V(-sinf(ti),cosf(ti),0);f.z=V(0,0,1);Fr g=turn(f,V(0,0,0),0,i?-.05f:-.3f,0);
   G&q=s.add(SHOE,5);q.f=g;q.p.push_back(rc(g.out(V(-2,20,0)),g.out(V(-4,9,0)),8.4f,8.6f));q.p.push_back(el(g,V(12,6.5f,0),V(19,7.5f,8.6f)));q.p.push_back(rc(g.out(V(0,15,0)),g.out(V(17,8,0)),7.2f,6.4f));q.p.push_back(el(g,V(-6,7,0),V(9.5f,9,8.2f)));q.warp=[g](V p,F d){return max(d,2.f-g.in(p).y);};
   G&o2=s.add(SOLE,4);o2.f=g;o2.p.push_back(bx(g,V(-1,2.3f,0),V(15,2.7f,8.8f),2));o2.p.push_back(bx(g,V(16,2.5f,0),V(15.5f,2.6f,8.8f),2.4f));
   G&la=s.add(SOLE,.4f);la.f=g;for(int n=0;n<4;n++){F u=n/3.f;la.p.push_back(rc(g.out(V(5+u*12,17.6f-u*5.2f,-4)),g.out(V(6+u*12,17.f-u*5.2f,4.4f)),.85f,.85f));}}}
 // The head is a photograph laid on later; here it only throws shade.
 Fr hf=t;F nod=(-(v[3]*.8f-v[2]*.55f))*M_PI/180;hf.o=t.out(V(0,0,0));V hip=W(hx,hy,0);V lu=D(V(sinf(th),cosf(th),0)),lr=D(V(cosf(th),-sinf(th),0));V pv=hip+lr*6+lu*102;V hu=lu*cosf(nod)-lr*sinf(nod);V hr=lr*cosf(nod)+lu*sinf(nod);s.headF.o=pv+hu*36+hr*3;s.headF.x=hr;s.headF.y=hu;s.headF.z=V(0,0,1);s.headR=1;
}

static void sha(const Scene&s,const G&q,V p,V n,V&col,F&rough,F&spec,F&bump,F&sheen,F&sss,F&metal,V&bn){
 rough=.8f;spec=.04f;sheen=0;sss=0;metal=0;bn=n;const Dress&d=s.d;V l=q.f.in(p);
 function<F(V)> h;
 auto weave=[](V l,F f){return sinf(l.x*f)*sinf(l.y*f)*.5f+sinf(l.z*f)*.2f;};
 switch(q.m){
 case SKIN:{F m=fbm(l*.12f),f=fbm(l*.9f);col=d.skin*(.86f+.28f*m)*(.93f+.14f*f);col=mixv(col,col*V(1.05f,.88f,.84f),.5f*noise(l*.09f+V(4,4,4)));rough=.48f;spec=.045f;sss=1;h=[](V l){return fbm(l*1.4f,3)*.5f;};bump=.35f;
   if(q.tag==0&&s.who==0&&q.k>10){F c=fbm(V(l.x*1.2f,l.y*.35f,l.z)*1.f,3);col=col*mixf(1,.62f,ss(.5f,.66f,c)*ss(26,8,fabsf(l.x))*ss(40,62,l.y));}break;}
 case SHIRT:{col=d.top*(.9f+.2f*fbm(l*.05f));rough=.66f;spec=.04f;sheen=.3f;h=[](V l){F r=fbm(V(l.x*.035f+l.y*.03f,l.y*.065f-l.x*.02f,l.z*.035f),3);return (1-fabsf(2*r-1))*7.f;};bump=1;
   if(q.k>10&&l.z>0){F a=fabsf(l.x-4.6f),b=fabsf(l.x+4.6f);F line=l.y<56?min(a,b):min(fabsf(l.x-1-(l.y-54)*.34f-3.4f),fabsf(l.x-1+(l.y-54)*.34f+3.4f));if(line<1.15f){col=d.trim*.92f;rough=.6f;sheen=0;}else if(fabsf(l.x)<.35f&&l.y<56)col=col*.4f;else if(fabsf(l.x-1.6f)<1.3f&&l.y<54&&fabsf(fmodf(l.y+200,17)-8)<1.3f){col=V(.05f,.05f,.06f);rough=.2f;spec=.12f;}}break;}
 case CORD:{col=d.under;rough=.5f;sheen=.35f;if(fabsf(l.x)>50)col=col;h=[](V l){return fbm(l*.12f)*3;};bump=.6f;break;}
 case TEE:{col=d.under;rough=.9f;sheen=.12f;h=[](V l){F r=fbm(V(l.x*.04f+l.y*.022f,l.y*.045f-l.x*.02f,l.z*.03f)+V(9,2,1),3);return (1-fabsf(2*r-1))*7.f;};bump=1;break;}
 case COAT:{bool navy=q.tag!=1&&((fabsf(l.x)>30&&l.y<74)||fabsf(l.x)>32);col=navy?d.trim:d.top;if(q.tag!=1&&fabsf(fabsf(l.x)-30)<.5f&&l.y<74)col=col*.45f;if(q.tag!=1&&l.z>0&&fabsf(fabsf(l.x)-(22.5f))>3.8f&&fabsf(fabsf(l.x)-22.5f)<4.4f)col=col*.72f;rough=.62f;spec=.045f;sheen=.2f;h=[](V l){F r=fbm(V(l.x*.03f+l.y*.028f,l.y*.05f,l.z*.03f)+V(3,7,1),3);return (1-fabsf(2*r-1))*7.f;};bump=1;break;}
 case PUFFER:{col=d.top*(.92f+.16f*fbm(l*.1f));rough=.34f;spec=.06f;sheen=.25f;h=[](V l){F r=fbm(V(l.x*.13f,l.y*.09f,l.z*.13f)+V(1,5,2),3);return (1-fabsf(2*r-1))*2.6f;};bump=1;
   if(q.tag!=1&&q.tag!=2&&q.k>10&&l.z>0&&fabsf(l.x-1)<11.5f-s.puff*6){col=V(.02f,.02f,.025f);if(fmodf(l.y+100,1.7f)<.8f)col=V(.3f,.3f,.33f);rough=.35f;spec=.2f;bump=0;}break;}
 case SLEEVE:{col=d.trim;rough=s.who==1?.6f:.88f;sheen=.3f;h=[](V l){F r=fbm(V(l.x*.05f+l.y*.035f,l.y*.08f,l.z*.05f)+V(3,1,8),3);return (1-fabsf(2*r-1))*5.f;};bump=1;break;}
 case PANTS:{F tw=0;V m=l;col=d.legs;rough=.88f;sheen=.16f;if(s.who){F w=fbm(l*.07f),g=fbm(l*.5f);F fade=s.who==2?ss(.34f,.7f,w)*.6f+ss(.5f,.75f,g)*.16f:ss(.45f,.72f,w)*.3f+.12f*g;col=mixv(col,s.who==2?hex(0x8492A6):hex(0x4F6F92),cl(fade,0,.6f));tw=sinf((p.x+p.y)*4.4f)*.035f;col=col*(1+tw);}
   h=[](V l){F r=fbm(V(l.x*.05f+l.y*.03f,l.y*.05f,l.z*.045f)+V(5,2,9),3);return (1-fabsf(2*r-1))*6.f+sinf((l.x+l.y)*4.6f)*.018f;};bump=1;break;}
 case SHOE:{col=d.shoe;rough=.45f;spec=.05f;h=[](V l){return fbm(l*.35f)*1.2f;};bump=.6f;if(fabsf(l.x-9-l.y*.3f)<.45f||fabsf(l.x+3+l.y*.2f)<.45f)col=col*.55f;break;}
 case SOLE:col=(q.k>3.5f?d.sole:V(.8f,.79f,.76f))*.95f;rough=.7f;if(q.k==3){col=V(.82f,.82f,.8f);h=[](V l){return fbm(l*.3f)*5;};bump=1;}break;
 case BAND:{col=hex(0xC81E28);F w=sinf(l.y*2)*sinf(atan2f(l.x,l.z)*6);if(w>.93f)col=V(.6f,.55f,.5f);rough=.6f;break;}
 case METAL:col=V(.75f,.74f,.72f);rough=.22f;spec=.75f;metal=1;break;
 case LEATHER:col=V(.025f,.024f,.026f);rough=.35f;spec=.07f;break;
 case CLOTH:{static V c[4]={hex(0xEFAE17),hex(0x0F6B3A),hex(0xF0EEE8),hex(0x16307C)};F a=atan2f(l.x,l.z);F u=(98-l.y)/4.6f+.4f*sinf(a*2);int k=((int)floorf(u)%4+4)%4;col=c[k]*.92f;rough=.5f;sheen=.3f;h=[](V l){return fbm(l*.25f)*3;};bump=1;break;}
 case PATCH:{col=V(.02f,.02f,.025f);F r=max(fabsf(l.x)/5,fabsf(l.y)/6.4f);if((r>.8f&&r<.95f)||(fabsf(l.x*.8f+l.y)<1.1f&&r<.6f)||(fabsf(l.x*.8f-l.y)<1.1f&&r<.6f))col=V(.75f,.74f,.7f);rough=.6f;break;}
 case PLASTIC:col=d.prop;rough=.28f;spec=.05f;h=[](V l){return fbm(l*.05f)*1.f;};bump=.5f;sss=.3f;break;
 case WATER:col=V(.16f,.42f,.58f);rough=.05f;spec=.08f;break;
 case HAIR:{col=d.hair;rough=.42f;spec=.06f;h=[](V l){return fbm(V(l.x*.35f,l.y*.9f,l.z*.35f)*1.f)*2.6f;};bump=1;break;}
 case LENS:col=V(.006f,.006f,.008f);rough=.05f;spec=.1f;break;
 case BLACK:col=V(.022f,.023f,.028f);rough=.55f;h=[](V l){return hsh((int)(l.x*2),(int)(l.y*2),(int)(l.z*2))*.3f;};bump=.6f;break;
 case CONE:{F r=sqrtf(l.x*l.x+l.z*l.z);col=V(.05f,.052f,.06f);if(r>q.l0*.86f)col=V(.03f,.03f,.035f);h=[](V l){return sinf(sqrtf(l.x*l.x+l.z*l.z)*1.4f)*.4f;};bump=1;rough=.5f;spec=.05f;break;}
 }
 if(q.m==SLEEVE||(q.m==SKIN&&0)){}
 if(h&&bump>0){const F e=.35f;F c=h(l);V g((h(l+V(e,0,0))-c)/e,(h(l+V(0,e,0))-c)/e,(h(l+V(0,0,e))-c)/e);V w=q.f.x*g.x+q.f.y*g.y+q.f.z*g.z;w=w-n*dot(w,n);bn=norm(n-w*bump*.55f);}
}

static V env(V r){ // A dim hall with a bright bank of lights behind and a softbox in front.
 V c=mixv(V(.04f,.045f,.06f),V(.2f,.23f,.3f),ss(-.3f,.9f,r.y));F b=ss(.55f,.98f,dot(r,norm(V(-.55f,.5f,.75f))));c=c+V(1.5f,1.42f,1.3f)*b;F k=ss(.1f,.8f,-r.z)*ss(-.1f,.5f,r.y)*(.6f+.4f*sinf(r.x*14));return c+V(.9f,1.1f,1.5f)*max(0.f,k);}

struct Img{int w,h;vector<F> c;};
static bool isHeadBefore(const Scene&s,V p){if(!s.headR)return false;V l=s.headF.in(V(p.x,p.y,0));return fabsf(l.x)<34&&l.y>-46&&l.y<44&&p.z>12;}
// One picture for each set of clothes in ds: the shape, and so nearly all of the work, is the same.
static void render(Scene&s,F x0,F y0,F x1,F y1,F scale,const vector<Dress>&ds,Img*out,Img*front){
 s.done();Img&im=out[0];const int nd=ds.size();for(int d=0;d<nd;d++)for(Img*o:{out+d,front?front+d:nullptr})if(o){o->w=ceilf((x1-x0)*scale);o->h=ceilf((y1-y0)*scale);o->c.assign(o->w*o->h*4,0);}
 vector<int> all;for(size_t i=0;i<s.g.size();i++)all.push_back(i);
 V K=norm(V(-.42f,.66f,.78f)),R1=norm(V(-.85f,.5f,-.62f)),R2=norm(V(.8f,.45f,-.6f)),Fl=norm(V(.7f,.1f,.7f));const int A=2;
 for(int j=0;j<im.h;j++){F wy=y1-(j+.5f)/scale;vector<int> row;for(int i:all)if(fabsf(wy-s.g[i].c.y)<s.g[i].br+1)row.push_back(i);if(row.empty())continue;
 for(int i=0;i<im.w;i++){F ac[2][4]={},fc[2][4]={};
  for(int sub=0;sub<A*A;sub++){F px=x0+(i+(sub%A+.5f)/A)/scale,py=y1-(j+(sub/A+.5f)/A)/scale;vector<int> set;set.reserve(16);F zt=-1e9;for(int q:row){const G&g=s.g[q];F a=px-g.c.x,b=py-g.c.y,r2=g.br*g.br-a*a-b*b;if(r2>0){set.push_back(q);zt=max(zt,g.c.z+sqrtf(r2));}}
   if(set.empty())continue;V p(px,py,zt+1);int id=-1;bool hit=false;for(int k=0;k<110&&p.z>-120;k++){F d=s.map(p,set,&id);if(d<.06f){hit=true;break;}p.z-=max(.05f,d*.72f);}
   if(!hit)continue;s.map(p,set,&id);if(id<0)continue;const F e=.22f;auto N=[&](V a){return s.map(a,set);};V n=norm(V(N(p+V(e,0,0))-N(p-V(e,0,0)),N(p+V(0,e,0))-N(p-V(0,e,0)),N(p+V(0,0,e))-N(p-V(0,0,e))));
   F ao=0,wt=1;for(int k=1;k<=5;k++){F d=k*k*.9f+.8f;ao+=wt*max(0.f,d-s.map(p+n*d,all))/d;wt*=.72f;}ao=cl(1-ao*.42f);ao=ao*(.55f+.45f*cl(.5f+.5f*n.y+.35f));
   auto shadow=[&](V L,F mx){F r=1,t=2.2f;V o=p+n*.6f;for(int k=0;k<34&&t<mx;k++){V q=o+L*t;F d=s.map(q,all);if(s.headR){V l=s.headF.in(q);V u(l.x/25,l.y/34,(l.z-2)/27);F hd=(len(u)-1)*25;d=min(d,hd);}r=min(r,7*d/t);if(r<.01f)return 0.f;t+=cl(d,1.2f,14);}return cl(r);};
   F shk=shadow(K,150);V v(0,0,1);for(int dd=0;dd<nd;dd++){s.d=ds[dd];V col,bn;F ro,sp,bu=0,sh,ss_,me;sha(s,s.g[id],p,n,col,ro,sp,bu,sh,ss_,me,bn);
   auto lit=[&](V L,V c,F vis,F wrap){F nl=dot(bn,L);F df=cl((nl+wrap)/(1+wrap))*vis;V hv=norm(L+v);F nh=max(0.f,dot(bn,hv)),a=max(.03f,ro*ro),a2=a*a,dn=nh*nh*(a2-1)+1;F D=a2/(M_PI*dn*dn);F fr=sp+(1-sp)*powf(1-max(0.f,dot(v,hv)),5);F g=1/(4*mixf(max(.08f,cl(nl))*1.f,1,.35f));F S=D*fr*g*cl(nl*4)*vis;V o=col*c*(df*(1-me))+(me>0?col:V(1,1,1))*c*min(S,6.f)*.8f;return o;};
   V o=lit(K,V(2.35f,2.2f,2.02f),shk,.12f+.25f*ss_);if(ss_>.5f)o=o+col*V(.15f,.05f,.03f)*cl(dot(bn,K)+.5f)*(1-cl(dot(bn,K)))*mixf(.5f,1,shk);
   o=o+lit(Fl,V(.34f,.4f,.55f),ao,.4f);o=o+lit(R1,V(2.2f,2.7f,3.6f),ao,0)+lit(R2,V(2.4f,2.3f,2.6f),ao,0);
   F fz=powf(1-cl(dot(bn,v)),3);o=o+(V(.6f,.72f,1.f)*(fz*.42f*ao*cl(.6f+n.y*.5f)));o=o+mixv(col,V(1,1,1),.35f)*sh*powf(1-cl(dot(bn,v)),2)*.28f*ao;
   o=o+col*(V(.30f,.33f,.42f)*(.5f+.5f*bn.y)+V(.13f,.1f,.1f)*(.5f-.5f*bn.y))*ao*(1-me);V rf=bn*(2*bn.z)-v;F fr=sp+(1-sp)*powf(1-cl(bn.z),5);o=o+env(rf)*(me>0?col:V(1,1,1))*fr*(1-ro)*(1-ro)*(me>0?1.2f:.9f)*ao;
   auto tone=[](F x){x*=.60f;return powf(cl(x*(2.51f*x+.03f)/(x*(2.43f*x+.59f)+.14f)),1/2.2f);};F c3[3]={tone(o.x),tone(o.y),tone(o.z)};F al=s.g[id].m==WATER?cl(.34f+fr*3+.45f*(1-bn.z)+.3f*cl(o.x-.6f)):1;
   for(int k=0;k<3;k++)ac[dd][k]+=c3[k]*al;ac[dd][3]+=al;const G&g=s.g[id];bool f=(g.tag&2)&&!s.raised&&(isHeadBefore(s,p)||(s.who==2&&(g.tag&4)));if(f){for(int k=0;k<3;k++)fc[dd][k]+=c3[k];fc[dd][3]+=1;}}}
  for(int d=0;d<nd;d++){F*q=&out[d].c[(j*im.w+i)*4];for(int k=0;k<4;k++)q[k]=ac[d][k]/(A*A);if(front){q=&front[d].c[(j*im.w+i)*4];for(int k=0;k<4;k++)q[k]=fc[d][k]/(A*A);}}}}
}
static void save(const string&n,const Img&im){FILE*f=fopen(n.c_str(),"wb");fwrite(&im.w,4,1,f);fwrite(&im.h,4,1,f);vector<unsigned char> b(im.w*im.h*4);for(int i=0;i<im.w*im.h;i++){F a=im.c[i*4+3];for(int k=0;k<3;k++)b[i*4+k]=a>0?cl(im.c[i*4+k]/a)*255+.5f:0;b[i*4+3]=cl(a)*255+.5f;}fwrite(b.data(),1,b.size(),f);fclose(f);}

static void prop(Scene&s,int k,F&x0,F&y0,F&x1,F&y1){
 Fr f;f.o=V(0,0,0);f.x=V(1,0,0);F t=.34f;f.y=V(0,cosf(t),sinf(t));f.z=V(0,-sinf(t),cosf(t));
 if(k==0){ // The pail, hanging from 0,0.
  G&q=s.add(PLASTIC,1);q.f=f;P p;p.t=PAIL;p.f=f;p.f.o=V(0,-66,0);p.h=V(0,40,0);p.r0=22;p.r1=16;q.p.push_back(p);q.p.push_back(to(p.f,V(0,40,0),22.5f,22.5f,1.7f));q.p.push_back(to(p.f,V(0,33,0),21.6f,21.6f,1.1f));
  G&w=s.add(WATER,1);w.f=p.f;w.p.push_back(cyl(p.f,V(0,33,0),19.2f,1,.5f));G&h=s.add(SOLE,1);h.f=f;V l=p.f.out(V(-22,40,0)),r=p.f.out(V(22,40,0));V pr=l;for(int i=1;i<=14;i++){F a=i/14.f*M_PI;V c=mixv(l,r,.5f-.5f*cosf(a))+V(0,sinf(a)*(-p.f.out(V(0,40,0)).y),0);h.p.push_back(rc(pr,c,1.3f,1.3f));pr=c;}x0=-30;x1=30;y0=-76;y1=6;}
 if(k==1){ // A speaker cabinet.
  Fr b;b.o=V(0,0,0);F y=.5f;b.x=V(cosf(y),0,-sinf(y));b.y=V(0,1,0);b.z=V(sinf(y),0,cosf(y));G&q=s.add(BLACK,1);q.f=b;q.p.push_back(bx(b,V(0,0,0),V(48,46,34),3));q.warp=[b](V p,F d){V l=b.in(p);F r=sqrtf(l.x*l.x+l.y*l.y);return max(d,-(sqrtf(max(0.f,r-36)*max(0.f,r-36)*0+max(r-36,(34-l.z)-10)*max(r-36,(34-l.z)-10))*(max(r-36,(24-l.z))>0?1:-1)));};
  Fr c=b;c.o=b.out(V(0,0,25));c.y=b.z;c.z=b.y*-1;G&n=s.add(CONE,1);n.f=c;n.l0=36;n.p.push_back(to(c,V(0,6,0),33,33,3.4f));P e=el(c,V(0,-8,0),V(31,9,31));n.p.push_back(e);n.warp=[c](V p,F d){V l=c.in(p);F r=sqrtf(l.x*l.x+l.z*l.z);return r<30?max(d,l.y-(-9+r*.42f)):d;};
  G&m=s.add(METAL,1);m.f=c;m.p.push_back(el(c,V(0,-6,0),V(10,7,10)));for(int i=0;i<8;i++){F a=i*M_PI/4+.4f;m.p.push_back(el(c,V(cosf(a)*39.5f,9.6f,sinf(a)*39.5f),V(1.6f,1.2f,1.6f)));}x0=-66;x1=66;y0=-50;y1=50;}
 if(k==2){ // A thrown slug of water, heading right.
  G&w=s.add(WATER,12);w.f=f;w.f.y=V(0,1,0);w.f.z=V(0,0,1);w.p.push_back(el(w.f,V(16,0,0),V(27,21,20)));w.p.push_back(rc(V(5,3,0),V(-55,14,0),15,3));w.p.push_back(rc(V(0,-6,3),V(-44,-10,0),11,2));w.p.push_back(rc(V(20,10,0),V(46,20,2),7,2.5f));w.p.push_back(rc(V(20,-8,0),V(50,-9,2),6,2));w.warp=[](V p,F d){return d+sinf(p.x*.19f+p.y*.1f)*1.9f+sinf(p.y*.33f-p.x*.11f+p.z*.2f)*1.5f;};
  G&w2=s.add(WATER,1);w2.f=w.f;V q[9]={V(-66,22,0),V(-58,-4,3),V(-75,8,0),V(56,26,0),V(60,-14,2),V(-30,30,2),V(-20,-26,4),V(30,30,0),V(-84,16,0)};F r[9]={3.4f,2.7f,2.2f,2.6f,3,2.6f,3.2f,2.4f,1.8f};for(int i=0;i<9;i++)w2.p.push_back(rc(q[i],q[i]+V(3,0,0),r[i],r[i]*.7f));x0=-92;x1=70;y0=-42;y1=46;}
}
// Stand-in heads for when there is no photograph: plain, faceless behind dark glasses.
static void head(Scene&s,int who){F y=who==2?.42f:.3f;Fr f;f.o=V(0,0,0);f.y=V(0,1,0);f.x=V(cosf(y),0,-sinf(y));f.z=V(sinf(y),0,cosf(y));s.who=who;
 G&q=s.add(SKIN,9);q.f=f;q.p.push_back(el(f,V(0,9,-3),V(21.5f,25,26)));q.p.push_back(el(f,V(0,-9,4),V(17,22,18)));q.p.push_back(el(f,V(0,-24,11),V(10,8,9)));q.p.push_back(rc(f.out(V(-8,3,20)),f.out(V(8,3,20)),4,4));G&n=s.add(SKIN,3);n.f=f;n.p.push_back(rc(f.out(V(0,2,22)),f.out(V(0,-8,26.5f)),2.6f,4));for(int i=-1;i<2;i+=2){n.p.push_back(el(f,V(i*3.6f,-9,24),V(3,2.4f,3)));n.p.push_back(el(turn(f,V(i*21,-2,-2),0,i*.4f,0),V(0,0,0),V(2.6f,8,5)));}
 G&li=s.add(LEATHER,1);li.f=f;li.m=SKIN;li.p.push_back(rc(f.out(V(-6,-17,21.5f)),f.out(V(6,-17,21.5f)),1.7f,1.7f));li.p.push_back(rc(f.out(V(-5,-20,21)),f.out(V(5,-20,21)),2,2));
 G&h=s.add(HAIR,7);h.f=f;if(who==0){h.p.push_back(el(f,V(0,24,-3),V(20,15,24)));h.p.push_back(el(f,V(2,33,8),V(17,10,14)));}else if(who==1)h.p.push_back(el(f,V(0,17,-5),V(23,20,26)));else{h.p.push_back(el(f,V(0,20,-4),V(23,19,27)));h.p.push_back(el(turn(f,V(-6,31,14),0,0,.3f),V(0,0,0),V(17,8,13)));}
 h.warp=[f](V p,F d){V l=f.in(p);F k=sinf(l.x*.9f+l.y*.3f+3*sinf(l.z*.2f))*.8f+sinf(l.x*.35f-l.z*.4f)*.8f;return max(d+k,l.z>6?17-l.y+fabsf(l.x)*-.1f:-2-l.y);};
 if(who!=2){G&b=s.add(HAIR,6);b.f=f;F o=who==1?3.4f:.5f;b.p.push_back(el(f,V(0,-13,4),V(17.4f+o,18+o,18+o)));b.p.push_back(el(f,V(0,-24,11),V(10+o,8+o*1.6f,9+o)));b.warp=[f](V p,F d){V l=f.in(p);F m=sqrtf(l.x*l.x*.7f+(l.y+18.5f)*(l.y+18.5f)*2);F top=-7-fabsf(l.x)*-.35f;return max(max(d,l.y-top),max(6.2f-m,-6-l.z));};}
 Fr g=turn(f,V(0,who==2?-4:3,25.5f),0,0,0);for(int i=-1;i<2;i+=2){Fr e=turn(g,V(i*10.2f,0,-1),0,i*.22f,0);G&l=s.add(LENS,1);l.f=e;l.p.push_back(bx(e,V(0,0,0),V(8.4f,6.6f,1.5f),1.4f));G&r=s.add(LEATHER,1);r.f=e;r.p.push_back(bx(e,V(0,5.8f,.2f),V(9.2f,1.7f,1.9f),1));r.p.push_back(rc(e.out(V(i*8.5f,4.5f,0)),f.out(V(i*22.5f,who==2?1:4,-4)),1.5f,1.4f));}
 G&r=s.add(LEATHER,1);r.f=g;r.p.push_back(rc(g.out(V(-3,3,0)),g.out(V(3,3,0)),1.4f,1.4f));}

int main(int c,char**a){ifstream in(a[1]);string line;while(getline(in,line)){istringstream q(line);string out;int who,dr;F scale,puff,v[16];q>>out>>who>>dr>>scale>>puff;for(int i=0;i<16;i++)q>>v[i];Scene s;Img im[2],fr[2];
 if(who<3){vector<Dress> ds;if(dr==2)ds={dress(who,0),dress(who,1)};else ds={dress(who,dr)};s.d=ds[0];body(s,who,v,puff);render(s,v[0]-215,v[1]-175,v[0]+215,v[1]+215,scale,ds,im,fr);save(out+".f",fr[0]);if(dr==2){save(out+".b",im[1]);save(out+".b.f",fr[1]);}}
 else if(who<20){s.d=dress(2,dr);F x0,y0,x1,y1;prop(s,who-10,x0,y0,x1,y1);render(s,x0,y0,x1,y1,scale,{s.d},im,nullptr);}
 else{s.d=dress(who-20,0);head(s,who-20);render(s,-34,-46,34,50,scale,{s.d},im,nullptr);}
 save(out,im[0]);}}
