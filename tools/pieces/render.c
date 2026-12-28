// Ray-marched Staunton chess pieces, modelled here from scratch. usage: r KIND DARK W H out.raw
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
typedef struct{float x,y,z;}V;
static V v(float x,float y,float z){V a={x,y,z};return a;}
static V add(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);} static V sub(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);} static V mul(V a,float s){return v(a.x*s,a.y*s,a.z*s);}
static float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;} static float len(V a){return sqrtf(dot(a,a));} static V nrm(V a){return mul(a,1/len(a));}
static float cl(float a,float l,float h){return a<l?l:a>h?h:a;} static float mx(float a,float b){return a>b?a:b;} static float mn(float a,float b){return a<b?a:b;}
static float smin(float a,float b,float k){float h=mx(k-fabsf(a-b),0)/k;return mn(a,b)-h*h*k*.25f;} static float smax(float a,float b,float k){return -smin(-a,-b,k);}
static int N;static float P[400][2];
static void pt(float r,float y){P[N][0]=r;P[N][1]=y;N++;}
// bead: half-torus bulge of radius rr around (r,y)
static void bead(float r,float y,float rr){for(int i=0;i<=8;i++){float a=-1.5708f+i*3.14159f/8;pt(r+cosf(a)*rr,y+sinf(a)*rr);}}
static void curve(float r0,float y0,float cr,float cy,float r1,float y1){for(int i=0;i<=12;i++){float t=i/12.f,u=1-t;pt(u*u*r0+2*u*t*cr+t*t*r1,u*u*y0+2*u*t*cy+t*t*y1);}}
static float poly(float (*q)[2],int n,float x,float y){float d=1e9;int in=0;for(int i=0,j=n-1;i<n;j=i++){float ex=q[j][0]-q[i][0],ey=q[j][1]-q[i][1],wx=x-q[i][0],wy=y-q[i][1];float t=cl((wx*ex+wy*ey)/(ex*ex+ey*ey+1e-9f),0,1);float bx=wx-ex*t,by=wy-ey*t;d=mn(d,bx*bx+by*by);if((q[i][1]>y)!=(q[j][1]>y)&&x<(q[j][0]-q[i][0])*(y-q[i][1])/(q[j][1]-q[i][1])+q[i][0])in=!in;}return in?-sqrtf(d):sqrtf(d);}
static float S[200][2];static int SN;
static void sp(float (*c)[2],int n){SN=0;for(int i=0;i<n;i++){float*a=c[(i+n-1)%n],*b=c[i],*d=c[(i+1)%n],*e=c[(i+2)%n];for(int k=0;k<5;k++){float t=k/5.f,t2=t*t,t3=t2*t;for(int m=0;m<2;m++)S[SN][m]=.5f*(2*b[m]+(d[m]-a[m])*t+(2*a[m]-5*b[m]+4*d[m]-e[m])*t2+(3*b[m]-a[m]-3*d[m]+e[m])*t3);SN++;}}}
static float *G2;static int GN=600; // knight silhouette distance grid
static float *GL;
static char K;static float H;
static void base(float s){pt(0,0);pt(.37f*s,0);bead(.365f*s,.045f,.045f);curve(.355f*s,.095f,.335f*s,.13f,.31f*s,.135f);bead(.295f*s,.16f,.024f);}
static void model(){N=0;
 if(K=='P'){H=.98f;base(.86f);curve(.24f,.20f,.125f,.28f,.115f,.50f);bead(.165f,.525f,.024f);curve(.12f,.56f,.11f,.565f,.10f,.58f);for(int i=0;i<=20;i++){float a=-1.0f+i*(1.5708f+1.0f)/20;pt(cosf(a)*.208f,.745f+sinf(a)*.185f);}pt(0,.93f);}
 if(K=='R'){H=1.06f;base(.95f);curve(.29f,.20f,.20f,.30f,.195f,.62f);bead(.225f,.655f,.024f);curve(.20f,.70f,.235f,.74f,.29f,.755f);pt(.295f,.77f);pt(.305f,.98f);pt(.21f,.98f);pt(.21f,.85f);pt(0,.86f);}
 if(K=='B'){H=1.27f;base(.93f);curve(.25f,.20f,.12f,.32f,.105f,.68f);bead(.175f,.70f,.022f);bead(.15f,.745f,.018f);curve(.11f,.775f,.10f,.785f,.11f,.80f);curve(.11f,.80f,.315f,.89f,.185f,1.03f);curve(.185f,1.03f,.11f,1.12f,.045f,1.155f);for(int i=0;i<=8;i++){float a=-.9f+i*2.47f/8;pt(cosf(a)*.05f,1.195f+sinf(a)*.05f);}pt(0,1.245f);}
 if(K=='Q'){H=1.44f;base(1.02f);curve(.28f,.20f,.13f,.36f,.11f,.82f);bead(.195f,.84f,.024f);bead(.165f,.89f,.020f);curve(.12f,.92f,.13f,1.03f,.285f,1.23f);pt(.26f,1.245f);curve(.24f,1.23f,.15f,1.30f,.06f,1.315f);for(int i=0;i<=8;i++){float a=-.9f+i*2.47f/8;pt(cosf(a)*.052f,1.355f+sinf(a)*.052f);}pt(0,1.407f);}
 if(K=='K'){H=1.60f;base(1.05f);curve(.29f,.20f,.14f,.38f,.12f,.88f);bead(.205f,.90f,.025f);bead(.17f,.95f,.021f);curve(.125f,.985f,.14f,1.07f,.255f,1.235f);bead(.24f,1.25f,.018f);curve(.225f,1.27f,.14f,1.33f,.05f,1.35f);pt(.04f,1.37f);pt(0,1.37f);}
 if(K=='N'){H=1.22f;base(.95f);curve(.28f,.19f,.26f,.225f,.25f,.23f);pt(0,.25f);
  static float c[][2]={{.235f,.20f},{.27f,.38f},{.275f,.58f},{.225f,.80f},{.13f,.97f},{.045f,1.06f},{.015f,1.17f},{-.045f,1.08f},{-.115f,1.02f},{-.195f,.90f},{-.275f,.79f},{-.335f,.69f},{-.335f,.62f},{-.285f,.575f},{-.225f,.60f},{-.155f,.645f},{-.085f,.655f},{-.075f,.60f},{-.135f,.49f},{-.205f,.36f},{-.225f,.20f}};
  sp(c,sizeof(c)/8);G2=malloc(GN*GN*4);for(int j=0;j<GN;j++)for(int i=0;i<GN;i++)G2[j*GN+i]=poly(S,SN,-.6f+1.2f*i/(GN-1),.05f+1.2f*j/(GN-1));}
 pt(0,0);
 GL=malloc(GN*GN*4);for(int j=0;j<GN;j++)for(int i=0;i<GN;i++)GL[j*GN+i]=poly(P,N,.6f*i/(GN-1),-.1f+1.8f*j/(GN-1));
}
static float bil(float*g,float u,float w){float x=cl(u,0,1)*(GN-1.001f),y=cl(w,0,1)*(GN-1.001f);int i=x,j=y;x-=i;y-=j;float*a=g+j*GN+i;return (a[0]*(1-x)+a[1]*x)*(1-y)+(a[GN]*(1-x)+a[GN+1]*x)*y;}
static float cap(V p,V a,V b,float r){V pa=sub(p,a),ba=sub(b,a);float h=cl(dot(pa,ba)/dot(ba,ba),0,1);return len(sub(pa,mul(ba,h)))-r;}
static float box(V p,V c,float a,float b,float d,float r){float x=fabsf(p.x-c.x)-a+r,y=fabsf(p.y-c.y)-b+r,z=fabsf(p.z-c.z)-d+r;V q=v(mx(x,0),mx(y,0),mx(z,0));return len(q)+mn(mx(x,mx(y,z)),0)-r;}
static float SQ=1;static float map0(V p);
static float map(V p){if(SQ==1)return map0(p);if(p.y>.135f)p.y=.135f+(p.y-.135f)/SQ;return map0(p)*mn(SQ,1);}
static float map0(V p){if(K=='N')p.x=-p.x*.88f;float r=sqrtf(p.x*p.x+p.z*p.z);float out=mx(0,mx(r-.6f,mx(-.1f-p.y,p.y-1.7f)));float d=bil(GL,r/.6f,(p.y+.1f)/1.8f)-.006f+out;
 if(K=='R'){float a=atan2f(p.z,p.x)+.26f;float s=3.14159f/3;a=a-s*roundf(a/s);V q=v(r*cosf(a),p.y,r*sinf(a));d=smax(d,-box(q,v(.26f,.985f,0),.15f,.095f,.050f,.006f),.015f);}
 if(K=='B'){V q=sub(p,v(.135f,1.02f,.10f));float c=cosf(.75f),s=sinf(.75f);V o=v(q.x*c+q.y*s,-q.x*s+q.y*c,q.z);d=smax(d,-box(o,v(.05f,0,0),.13f,.014f,.30f,.004f),.012f);}
 if(K=='Q'){float a=atan2f(p.z,p.x);float s=2*3.14159f/9;a=a-s*roundf(a/s);V q=v(r*cosf(a),p.y,r*sinf(a));d=smax(d,-(len(sub(q,v(.285f,1.272f,0)))-.058f),.012f);}
 if(K=='K'){float e=box(p,v(0,1.475f,0),.040f,.120f,.032f,.012f),f=box(p,v(0,1.487f,0),.115f,.036f,.032f,.012f);d=smin(d,smin(e,f,.02f),.02f);}
 if(K=='N'){float s=bil(G2,(p.x+.6f)/1.2f,(p.y-.05f)/1.2f);float o2=mx(0,mx(fabsf(p.x)-.6f,mx(.05f-p.y,p.y-1.25f)));
  float T=.085f+.085f*cl((.85f-p.y)/.6f,0,1)+.02f*cl((-.05f-p.x)/.1f,0,1)*cl((p.y-.7f)*8,0,1);float R=.13f;
  float h=sqrtf(mx(s+R,0)*mx(s+R,0)+(p.z*R/T)*(p.z*R/T))-R;h*=.62f;h+=o2;
  float z=fabsf(p.z);V q=v(p.x,p.y,z);
  // mane: carved locks along the crest
  {float bx=.245f-.21f*powf(cl((p.y-.55f)/.55f,0,1),1.6f);float m=p.x-(bx-.115f);float lock=sinf((p.y*1.0f+m*1.1f)*58);float w=cl(m*22,0,1)*cl((p.y-.30f)*9,0,1)*cl((1.07f-p.y)*14,0,1);h-=w*(.011f+.008f*lock);h+=.014f*expf(-m*m*5200)*cl((p.y-.32f)*9,0,1)*cl((1.03f-p.y)*12,0,1);}
  h=smin(h,cap(q,v(-.02f,1.04f,.05f),v(.012f,1.165f,.052f),.020f),.03f);           // ears
  h=smax(h,-cap(q,v(-.02f,1.055f,.078f),v(.004f,1.13f,.080f),.010f),.012f);
  h=smin(h,len(sub(q,v(-.075f,.765f,.052f)))-.082f,.05f);                             // cheek
  h=smin(h,cap(q,v(-.165f,.925f,.070f),v(-.085f,.965f,.082f),.017f),.02f);            // brow
  h=smax(h,-(len(sub(q,v(-.122f,.905f,.118f)))-.033f),.015f);h=mn(h,len(sub(q,v(-.122f,.905f,.090f)))-.026f); // eye
  h=smax(h,-(len(sub(q,v(-.305f,.695f,.088f)))-.020f),.014f);                          // nostril
  h=smax(h,-cap(q,v(-.36f,.632f,.10f),v(-.225f,.668f,.105f),.011f),.012f);             // mouth
  h=smax(h,-cap(q,v(-.185f,.50f,.16f),v(-.05f,.60f,.13f),.012f),.03f);
  d=smin(d,h,.03f);}
 return d;}
static V normal(V p){float e=.0045f;return nrm(v(map(v(p.x+e,p.y,p.z))-map(v(p.x-e,p.y,p.z)),map(v(p.x,p.y+e,p.z))-map(v(p.x,p.y-e,p.z)),map(v(p.x,p.y,p.z+e))-map(v(p.x,p.y,p.z-e))));}
static float shadow(V p,V l){float r=1,t=.02f;for(int i=0;i<40&&t<2;i++){float h=map(add(p,mul(l,t)));if(h<.0005f)return 0;r=mn(r,9*h/t);t+=cl(h,.012f,.12f);}return r;}
static float env(V d){float s=0;s+=1.9f*powf(mx(0,dot(d,nrm(v(-.55f,.62f,.56f)))),46);s+=.55f*powf(mx(0,dot(d,nrm(v(.85f,.30f,.30f)))),14);s+=.16f*cl(d.y*.6f+.4f,0,1);s+=.35f*powf(mx(0,dot(d,nrm(v(.2f,.9f,-.3f)))),10);return s;}
int main(int c,char**a){K=a[1][0];int dark=atoi(a[2]),W=atoi(a[3]),Hh=atoi(a[4]);model();SQ=K=='K'?.825f:K=='Q'?.89f:K=='B'?.99f:K=='N'?1.07f:K=='R'?1.20f:1.12f;unsigned char*o=calloc(W*Hh,4);
 float pitch=.17f,yaw=K=='N'?.30f:(K=='B'?.0f:.12f);float cp=cosf(pitch),sp_=sinf(pitch),cy=cosf(yaw),sy=sinf(yaw);
 float scale=1.46f/Hh; V L=nrm(v(-.55f,.75f,.62f)),F=nrm(v(.7f,.25f,.55f)),B=nrm(v(.35f,.55f,-.75f));
 #pragma omp parallel for schedule(dynamic,4)
 for(int y=0;y<Hh;y++)for(int x=0;x<W;x++){float R=0,G=0,Bl=0,A=0;const int S1=4;for(int s=0;s<S1*S1;s++){
  float u=(x+(s%S1+.5f)/S1-W/2.f)*scale,w=((Hh-y)-(s/S1+.5f)/S1)*scale-.088f;
  V ro=v(u,w*cp+3*sp_,3*cp-w*sp_),rd=v(0,-sp_,-cp);
  // rotate the scene, not the light
  #define ROT(q) v(q.x*cy-q.z*sy,q.y,q.x*sy+q.z*cy)
  V o3=ROT(ro),d3=ROT(rd);float t=1.6f;int hit=0;for(int i=0;i<150&&t<4.6f;i++){float h=map(add(o3,mul(d3,t)));if(h<.0006f){hit=1;break;}t+=h*.8f;}
  if(!hit)continue;V p=add(o3,mul(d3,t)),n=normal(p);V l=ROT(L),f=ROT(F),b=ROT(B);
  float ao=1,oc=0;for(int i=1;i<=5;i++){float h=.022f*i*i*.6f;oc+=(h-map(add(p,mul(n,h))))/(1<<(i-1))*1.0f;}ao=cl(1-9.0f*oc,0,1);
  float kd=mx(0,dot(n,l))*shadow(add(p,mul(n,.004f)),l),fd=mx(0,dot(n,f)),bd=mx(0,dot(n,b)),up=.5f+.5f*n.y;
  V re=sub(d3,mul(n,2*dot(d3,n)));re=nrm(re);V rl=v(re.x*cy+re.z*sy,re.y,-re.x*sy+re.z*cy);float fr=.045f+.955f*powf(1-mx(0,-dot(d3,n)),5);
  float vein=dark?0:.008f*sinf(p.y*70+5*sinf(p.x*9+p.z*7));
  float cr,cg,cb;if(!dark){cr=.88f+vein;cg=.79f+vein;cb=.66f+vein;float wrap=mx(0,(dot(n,l)+.35f)/1.35f);kd=kd*.75f+wrap*.25f*ao;
   float r1=kd*1.10f,g1=kd*1.04f,b1=kd*.93f;r1+=ao*(.09f*up+.05f+.13f*fd+.12f*bd);g1+=ao*(.07f*up+.03f+.06f*fd+.08f*bd);b1+=ao*(.06f*up+.02f+.04f*fd+.07f*bd);
   cr*=r1;cg*=g1;cb*=b1;float e=env(rl)*(.10f+fr)*ao;cr+=e;cg+=e*.96f;cb+=e*.88f;}
  else{cr=.021f+vein;cg=.021f+vein;cb=.025f+vein;float r1=kd*1.3f,g1=r1,b1=r1;r1=kd*2.1f;g1=r1;b1=kd*2.15f;r1+=ao*(.22f*up+.10f+.55f*fd+.75f*bd);g1+=ao*(.22f*up+.10f+.36f*fd+.72f*bd);b1+=ao*(.27f*up+.12f+.36f*fd+.85f*bd);
   cr*=r1;cg*=g1;cb*=b1;float e=env(rl)*(.24f+fr*1.1f)*(.3f+.7f*ao);cr+=e;cg+=e*.95f;cb+=e*.95f;}
  R+=cr;G+=cg;Bl+=cb;A+=1;}
  if(A>0){float g=1/2.2f;unsigned char*q=o+4*(y*W+x);
   #define TM(z) (255*cl(powf(1-expf(-(z/A)*1.45f),g),0,1))
   q[0]=TM(R);q[1]=TM(G);q[2]=TM(Bl);q[3]=255*A/(S1*S1);}}
 FILE*fo=fopen(a[5],"wb");fwrite(o,4,W*Hh,fo);fclose(fo);return 0;}
