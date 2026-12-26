package dark.paradiso;

import java.util.Arrays;
import static dark.paradiso.IslandFlora.Kind;

/** Low-poly island nursery. Distances and sway are in metres before instance scaling. */
final class IslandPlants {
    private static final float GOLDEN=2.399963f, TAU=6.283185f;
    private static final P ROOT=new P(0,0,0,0);
    private final int level;
    private float[] vertices=new float[4096];
    private int used;

    private record P(float x,float y,float z,float sway) {
        P offset(float angle,float out,float across,float up,float flex) {
            float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
            return new P(x+c*out-s*across,y+up,z+s*out+c*across,sway+flex);
        }
    }

    private IslandPlants(int level) { this.level=level; }
    static float[] mesh(Kind k,int level) {
        var m=new IslandPlants(level);
        switch (k) {
            case COCONUT, SABAL, TREE_FERN -> m.palm(k);
            case CARIBBEAN_PINE, KOA, SEA_GRAPE -> m.woodland(k);
            case PALMETTO -> m.fans(ROOT,1.1f,8,false);
            case SILVER_THATCH -> m.fans(ROOT,1.62f,13,true);
            case HELICONIA -> m.heliconia();
            case BEACH_SUNFLOWER -> m.sunflowers();
            case TI -> m.ti();
            case SEA_OATS, BUNCHGRASS -> m.tuft(k==Kind.SEA_OATS);
        }
        return Arrays.copyOf(m.vertices,m.used);
    }

    private void vertex(P p,float x,float y,float z,int rgb,float tone) {
        if (used+10>vertices.length) vertices=Arrays.copyOf(vertices,vertices.length*2);
        vertices[used++]=p.x; vertices[used++]=p.y; vertices[used++]=p.z;
        vertices[used++]=x; vertices[used++]=y; vertices[used++]=z;
        tone*=Math.clamp(.68f+p.y*.24f,.6f,1f)/255;
        vertices[used++]=(rgb>>16)*tone;
        vertices[used++]=(rgb>>8&255)*tone;
        vertices[used++]=(rgb&255)*tone;
        vertices[used++]=p.y<=0 ? 0 : p.sway;
    }

    private void face(P a,P b,P c,int rgb,float tone,boolean leaf) {
        float ax=b.x-a.x,ay=b.y-a.y,az=b.z-a.z,bx=c.x-a.x,by=c.y-a.y,bz=c.z-a.z;
        float x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx;
        float len=(float)Math.sqrt(x*x+y*y+z*z);
        if (len<1e-7f) return;
        x/=len; y/=len; z/=len;
        // Astratto culls back faces. Give the underside a little borrowed light
        // so the whole crown doesn't go black when you stand under it.
        if (leaf && y<0) { x=-x; y=-y; z=-z; }
        vertex(a,x,y,z,rgb,tone); vertex(b,x,y,z,rgb,tone); vertex(c,x,y,z,rgb,tone);
        if (leaf) {
            vertex(a,x,y,z,rgb,tone); vertex(c,x,y,z,rgb,tone); vertex(b,x,y,z,rgb,tone);
        }
    }

    private void stem(P base,P top,float r,float tip,int sides,int bark) {
        for (int j=0;j<sides;j++) {
            float a=j*TAU/sides,b=(j+1)*TAU/sides;
            P p=base.offset(a,r,0,0,0),q=base.offset(b,r,0,0,0);
            P u=top.offset(a,tip,0,0,0),v=top.offset(b,tip,0,0,0);
            float t=.86f+(j%3)*.06f;
            face(p,u,v,bark,t,false);
            face(p,v,q,bark,t,false);
        }
    }

    private P trunk(Kind k,float lean) {
        boolean palm=k==Kind.COCONUT || k==Kind.SABAL;
        int n=level==0 ? (palm?23:7) : level==1?3:1;
        P base=new P(0,-(level==2?1.5f:.38f),0,0);
        float r=k.radius*1.35f;
        for (int j=1;j<=n;j++) {
            float t=j/(float)n;
            P top=new P(lean*t*t,k.height*t,0,t*t*(palm?1.75f:.85f));
            float next=k.radius*(1-.34f*t);
            int bark=palm ? (j%3==0 && level==0?0x80634B:0x987E61) : 0x604633;
            stem(base,top,r,next,level==0?8:level==1?5:3,bark);
            if (palm && level==0) stem(top.offset(0,0,0,-.052f,0),top,next*1.1f,next*1.05f,8,0x624934);
            r=next; base=top;
        }
        return base;
    }

    private void palm(Kind k) {
        boolean fern=k==Kind.TREE_FERN;
        P top;
        if (fern) {
            top=new P(0,1.08f,0,.36f);
            stem(new P(0,-.12f,0,0),top,.07f,.1f,4,0x634733);
        } else top=trunk(k,k==Kind.COCONUT?1.36f:.17f);
        if (k==Kind.SABAL && level<2) { fans(top,2.8f,16,false); return; }
        int count=fern ? (level==0?10:6) : level==0?17:level==1?13:8;
        for (int i=0;i<count;i++) {
            float rank=(i+.5f)/count;
            float scale=fern?1.5f:k==Kind.SABAL?2.85f:4.4f;
            float length=scale*(.42f+.62f*(float)Math.sin(rank*2.49));
            float height=scale*(.75f-1.18f*rank);
            float angle=i*GOLDEN;
            // A few fronds twist in the breeze. Keep the arch even when
            // we drop the individual leaflets on the far side of the road.
            float twist=.22f*(float)Math.cos(i*3.72);
            int rgb=fern ? (i%2==0?0x46873A:0x70A63D) :
                    rank>.9?0x86713F:rank<.24?0x84A331:i%3==0?0x396E35:0x558D30;
            if (level==2) {
                P edge=top.offset(angle,length*.53f,0,height*.55f+scale*.16f,.55f);
                P tip=top.offset(angle,length,0,height,1.3f);
                P a=edge.offset(angle,0,-scale*.19f,0,0),b=edge.offset(angle,0,scale*.19f,0,0);
                face(top,a,b,rgb,.75f,true); face(tip,a,b,rgb,1,true);
                continue;
            }
            // The fronds are folded along the rib. Split the edges into drooping
            // leaflets near the player, keeping the same arch in the middle distance.
            // From the far bank of Cascade, a single flat diamond looked
            // like a road sign. Even the last fern keeps two bends.
            int pairs=level==1?(fern?3:5):fern?10:16;
            P rib=top;
            for (int j=1;j<=pairs;j++) {
                float t=j/(float)pairs;
                float lift=height*t+scale*.9f*t*(1-t);
                P next=top.offset(angle,length*t,0,lift,scale*.49f*t);
                float width=scale*(.012f+.122f*(float)Math.sin(t*3.02));
                for (int side=-1;side<=1;side+=2) {
                    float shred=level==0 ? .91f+.17f*(float)Math.cos(j*2.8+side*i) : 1;
                    P a=rib.offset(angle,width*.93f,width*side*shred,width*(side*twist-.54f),.19f);
                    P b=next.offset(angle,width*.53f,width*side*shred*.92f,width*(side*twist-.71f),.24f);
                    float tone=(side<0?.69f:.8f)+t*.20f;
                    face(rib,next,a,rgb,tone,true);
                    face(next,b,a,rgb,tone+.07f,true);
                }
                rib=next;
            }
        }
        if (!fern && level==0) for (int i=0;i<6;i++)
            crown(top.offset(i*GOLDEN,.31f,0,-.17f,0),.16f,.21f,0xA08338,6);
    }

    private void fans(P top,float scale,int n,boolean silver) {
        if (level==1) n=n*2/3;
        for (int i=0;i<n;i++) {
            float a=i*GOLDEN,p=i/(float)n;
            float lift=1-.98f*p-(top.y>1?.34f:0);
            P hub=top.offset(a,scale*(.12f+.4f*p),0,lift*scale*.58f,.24f*scale);
            float w=.033f*scale;
            face(top,hub.offset(a,0,-w,0,0),hub.offset(a,0,w,0,0),0x647439,1,true);
            face(top,hub.offset(a,0,0,-w,0),hub.offset(a,0,0,w,0),0x647439,1,true);
            int folds=level==0?11:4;
            for (int j=0;j<folds;j++) {
                float s=2f*j/folds-1,t=s+2f/folds;
                P l=hub.offset(a,scale*(.21f-.15f*s*s),s*.39f*scale,scale*(lift*.46f-.23f*s*s),scale*.36f);
                P r=hub.offset(a,scale*(.21f-.15f*t*t),t*.39f*scale,scale*(lift*.46f-.23f*t*t),scale*.36f);
                float u=(s+t)*.5f;
                P tip=hub.offset(a,scale*(.32f-.23f*u*u),u*.5f*scale,scale*(lift*.61f-.37f*u*u),scale*.71f);
                int rgb=silver ? (i%3==0?0xAFCABD:0x659E89) : i%3==0?0x719248:0x47845C;
                face(hub,l,r,rgb,j%2==0?.72f:.94f,true);
                if (level==0) face(l,tip,r,rgb,1,true);
            }
        }
    }

    private void crown(P mid,float radius,float height,int rgb,int sides) {
        // Aaron: my first pass made the canopy look like a pile of green
        // diamonds. Give the sunlit edge a shoulder and break up the outline.
        float angle=mid.x*4+mid.y*7;
        P high=mid.offset(angle,.13f*radius,0,height,.35f*height);
        P low=mid.offset(angle,-.22f*radius,0,-height,0);
        P[] rim=new P[sides],shoulder=new P[sides];
        for (int i=0;i<sides;i++) {
            float a=TAU*i/sides+angle;
            float ragged=(float)Math.sin(i*4.8+angle);
            rim[i]=mid.offset(a,radius*(1+.17f*ragged),0,(-.23f+.15f*ragged)*height,.13f*radius);
            shoulder[i]=mid.offset(a,radius*(.79f-.15f*ragged),0,(.58f+.19f*ragged)*height,.22f*radius);
        }
        for (int i=0;i<sides;i++) {
            int j=(i+1)%sides;
            P a=rim[i],b=rim[j];
            float light=.86f+.07f*(i%3);
            if (level==2 || radius<.18f) face(high,b,a,rgb,light,false);
            else {
                P u=shoulder[i],v=shoulder[j];
                face(high,v,u,rgb,light,false);
                face(a,u,v,rgb,light*.81f,false);
                face(a,v,b,rgb,light*.88f,false);
            }
            face(low,a,b,rgb,.67f,false);
        }
    }

    private void woodland(Kind k) {
        boolean grape=k==Kind.SEA_GRAPE,pine=k==Kind.CARIBBEAN_PINE;
        P top;
        if (grape) {
            top=new P(0,.59f,0,.17f);
            stem(new P(0,-.18f,0,0),top,.11f,.085f,4,0x704332);
        } else top=trunk(k,.08f);
        int rgb=grape?0x5C813D:pine?0x436339:0x376634;
        if (level==2) { crown(top,pine?2.6f:4.7f,pine?3.1f:2.8f,rgb,5); return; }
        int n=level==0?10:grape?4:6;
        for (int i=0;i<n;i++) {
            float a=i*GOLDEN,p=i/(float)n;
            float span=grape?.95f:pine?1.85f:3.45f;
            float h=grape?.7f:pine?2.8f:1.7f;
            P limb=top.offset(a,span*(.1f+.9f*(float)Math.sqrt(p)),0,h*(1-1.52f*p),.15f);
            // Miami gets enough loose branches after a squall. Match the
            // bend of the trunk at the fork so we don't make our own.
            float y=top.y-Math.min(top.y*.88f,h*(.38f+p));
            float t=y/top.y;
            float bend=grape?t:t*t;
            P fork=new P(top.x*bend,y,0,top.sway*bend);
            float radius=grape?.054f:.17f;
            stem(fork,limb,radius,radius*.38f,level==0?5:3,0x594334);
            int color=i%3==0 ? (grape?0x84903E:pine?0x557735:0x57823D) : rgb;
            float width=span*(level==1?.77f:.62f);
            crown(limb,width,width*(pine?.82f:.63f),color,level==1?4:7);
            if (grape && level==0) {
                // Sea grape leaves are almost round. The rusty ones shouldn't
                // read as a second, autumn-coloured shrub at a distance.
                for (int j=0;j<14;j++) {
                    float angle=a+j*GOLDEN;
                    P base=limb.offset(angle,width*.7f,0,width*.19f*(j%4-1),.12f);
                    leaf(base,angle,.4f,.18f,.17f,j==2?0xA95532:j%3==0?0x52774B:0x749744);
                }
            } else if (level==0) for (int j=0;j<7;j++) {
                float angle=a+j*GOLDEN;
                P edge=limb.offset(angle,width*.69f,0,.22f*width*(j%3-1),.12f);
                crown(edge,width*.47f,width*.37f,color,5);
                for (int q=0;q<5;q++) {
                    float dir=angle+GOLDEN*q;
                    P start=edge.offset(dir,width*.28f,0,width*.17f*(q%3-1),.15f);
                    P end=start.offset(dir,width*.49f,0,-width*.26f,.46f);
                    P side=start.offset(dir,width*.27f,width*.23f,-width*.11f,.34f);
                    face(start,end,side,color,.9f,true);
                }
            }
        }
    }

    private void leaf(P base,float a,float length,float w,float rise,int rgb) {
        P tip=base.offset(a,length,0,rise,length*.6f);
        P rib=base.offset(a,length*.5f,0,rise*.65f+w*.26f,length*.3f);
        for (int side=-1;side<=1;side+=2) {
            P l=base.offset(a,length*.23f,w*.82f*side,rise*.29f,length*.14f);
            P r=base.offset(a,length*.71f,w*side,rise*.76f,length*.44f);
            float tone=side<0?.76f:.92f;
            face(base,rib,l,rgb,tone,true);
            face(l,rib,r,rgb,tone+.04f,true);
            face(r,rib,tip,rgb,tone+.08f,true);
        }
    }

    private void heliconia() {
        for (int i=0;i<(level==0?9:5);i++) {
            float a=i*GOLDEN,h=1.35f-i*.095f;
            P stem=ROOT.offset(a,.25f,0,h,.47f*h);
            face(ROOT.offset(a,0,-.04f,0,0),ROOT.offset(a,0,.04f,0,0),stem,0x68873A,1,true);
            leaf(stem,a,.62f+i*.043f,.18f,.86f-i*.16f,i%3==0?0x689E37:0x39824D);
        }
        P spike=new P(0,1.67f,0,.85f);
        stem(ROOT,spike,.031f,.018f,3,0x719239);
        for (int i=0;i<6;i++) {
            float a=i*TAU*.5f;
            P bud=spike.offset(a,0,0,-i*.087f,-i*.042f);
            face(bud,bud.offset(a,.05f,0,.12f,.04f),bud.offset(a,.18f,0,.18f,.13f),
                    i<2?0xFFAF26:0xF3441D,1,true);
        }
    }

    private void sunflowers() {
        for (int i=0;i<(level==0?17:8);i++) {
            float a=i*GOLDEN;
            P shoot=ROOT.offset(a,.09f+.028f*i,0,.22f-i*.009f,.13f);
            face(ROOT.offset(a,0,-.1f,0,0),ROOT.offset(a,0,.1f,0,0),shoot,0x56732A,1,true);
            if (level==0) leaf(shoot,a,.21f,.11f,.04f,0x67963A);
            if (i>=5) continue;
            P head=shoot.offset(a,.1f,0,.13f,.18f);
            stem(shoot,head,.011f,.009f,3,0x5C852B);
            int petals=level==0?10:5;
            for (int j=0;j<petals;j++) {
                float b=j*TAU/petals;
                face(head,head.offset(b,.092f,-.034f,.01f,.04f),head.offset(b,.092f,.034f,.03f,.04f),
                        0xFFBC17,1,true);
            }
            if (level==0) crown(head,.037f,.019f,0x693311,5);
        }
    }

    private void ti() {
        int count=level==0?16:7;
        for (int i=0;i<count;i++) {
            float a=i*GOLDEN,p=i/(float)count;
            float span=.15f+.61f*p,h=1.58f-.89f*p;
            P tip=ROOT.offset(a,span,0,h-.19f*p,.88f);
            P l=ROOT.offset(a,span*.46f,-.12f,h*.76f,.5f),r=ROOT.offset(a,span*.46f,.12f,h*.76f,.5f);
            int rgb=i<3?0xAD3941:i<6?0x822D41:0x3A7137;
            P rib=ROOT.offset(a,span*.46f,0,h*.86f,.53f);
            face(ROOT,l,rib,rgb,.69f,true); face(ROOT,r,rib,rgb,.82f,true);
            face(l,tip,rib,rgb,.81f,true); face(r,tip,rib,rgb,1,true);
        }
    }

    private void tuft(boolean oats) {
        int n=level==0?17:7;
        for (int i=0;i<n;i++) {
            float a=i*GOLDEN,p=i/(float)n;
            float h=(oats?1.23f:.73f)*(1-.77f*p);
            float span=.06f+p*.62f;
            float w=level==0?.036f:.071f;
            P root=ROOT.offset(a,span*.16f,0,-.08f,0);
            P tip=ROOT.offset(a,span,0,h,h*1.24f);
            int rgb=oats?0xB8A054:i%3==0?0xA69347:0x859449;
            face(root.offset(a,0,-w,0,0),root.offset(a,0,w,0,0),tip,rgb,1,true);
            if (oats && i<4 && level==0) {
                for (int j=0;j<5;j++) {
                    P grain=tip.offset(a,0,j%2==0?.018f:-.018f,j*.036f,.02f*j);
                    crown(grain,.025f,.065f,0xD6A961,3);
                }
            }
        }
    }
}
