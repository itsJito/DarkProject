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
            case OHIA -> m.ohia();
            case CITRUS -> m.citrus();
            case GRASS_SWARD, DRY_SWARD -> m.sward(k==Kind.DRY_SWARD);
            case SCREE, SHELL -> m.shingle(k==Kind.SHELL);
            case HIBISCUS -> m.hibiscus();
            case TARO -> m.taro();
            case PALMETTO -> m.fans(ROOT,1.1f,8,false);
            case SILVER_THATCH -> m.fans(ROOT,1.62f,13,true);
            case HELICONIA -> m.heliconia();
            case BEACH_SUNFLOWER -> m.sunflowers();
            case TI -> m.ti();
            case RAILROAD_VINE -> m.vine();
            case SEA_OATS, BUNCHGRASS -> m.tuft(k==Kind.SEA_OATS);
            default -> m.understory(k);
        }
        return Arrays.copyOf(m.vertices,m.used);
    }

    // Keep the authored DEVMAP branching, blooms and seed heads. Replace each
    // cuboid with tapered facets in the same linear vertex layout as island leaves.
    private void understory(Kind k) {
        var source=rpg.world.Foliage.Kind.valueOf(k.name());
        var parts=rpg.render.FoliageModels.model(source,0x3496a5d).list;
        boolean runner=k==Kind.IVY || k==Kind.MOSS;
        float low=Float.POSITIVE_INFINITY,high=0;
        for (float[] b:parts) {
            float y=runner ? .5f-b[2] : b[1], h=runner ? b[5] : b[4];
            low=Math.min(low,y-h*.5f);
            high=Math.max(high,y+h*.5f);
        }
        for (float[] b:parts) {
            float x=b[0],y=(runner ? .5f-b[2] : b[1])-low,z=runner ? b[1] : b[2];
            float rx=.65f*b[3],ry=.58f*(runner ? b[5] : b[4]),rz=.65f*(runner ? b[4] : b[5]);
            float flex=(runner?.23f:.85f)*y/Math.max(.01f,high-low);
            int rgb=((int)(b[6]*218)<<16)|((int)(b[7]*219)<<8)|(int)(b[8]*215+15);
            P top=new P(x,y+ry,z,flex+.18f),bottom=new P(x,y-ry,z,flex);
            P east=new P(x+rx,y,z,flex),west=new P(x-rx,y,z,flex);
            P north=new P(x,y,z-rz,flex),south=new P(x,y,z+rz,flex);
            if (level==0) {
                P[] rim={east,north,west,south};
                for (int i=0;i<4;i++) {
                    face(top,rim[i],rim[(i+1)%4],rgb,1.08f,false);
                    face(bottom,rim[(i+1)%4],rim[i],rgb,.83f,false);
                }
            } else {
                // Closed triangular bipyramid at distance.
                east=new P(x+rx,y,z+rz*.65f,flex);
                west=new P(x-rx,y,z+rz*.65f,flex);
                face(top,east,north,rgb,1,false);
                face(top,north,west,rgb,1,false);
                face(top,west,east,rgb,1,false);
                face(bottom,north,east,rgb,.86f,false);
                face(bottom,west,north,rgb,.86f,false);
                face(bottom,east,west,rgb,.86f,false);
            }
        }
        if (k==Kind.SHRUB || k==Kind.BUSH) {
            float f=k==Kind.BUSH?1.7f:1;
            crown(new P(0,.32f*f,0,.42f),.31f*f,.26f*f,0x477733,level==0?9:5);
        }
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
            int pairs=level==1?(fern?4:7):fern?15:29;
            P rib=top;
            for (int j=1;j<=pairs;j++) {
                float t=j/(float)pairs;
                float lift=height*t+scale*.9f*t*(1-t);
                P next=top.offset(angle,length*t,0,lift,scale*.49f*t);
                float width=scale*(.012f+.122f*(float)Math.sin(t*3.02));
                for (int side=-1;side<=1;side+=2) {
                    // The split starts partway out. Keep a band of green by the
                    // midrib, even on the old fronds down below the coconuts.
                    float shred=.91f+.16f*(float)Math.cos(j*2.8+side*i);
                    float hang=side*twist-.54f;
                    float tone=(side<0?.69f:.8f)+t*.20f;
                    float reach=width*(.66f+.64f*t);
                    P a=rib.offset(angle,reach*.41f,width*side*.57f,width*hang*.39f,.09f);
                    P b=next.offset(angle,reach*.38f,width*side*.57f,width*hang*.4f,.1f);
                    P tip=next.offset(angle,reach*shred,width*side*shred,width*(hang-.18f)*shred,.32f);
                    face(rib,next,a,rgb,tone,true);
                    face(next,b,a,rgb,tone+.07f,true);
                    face(a,b,tip,rgb,tone+.1f,true);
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
            int folds=level==0?15:6;
            for (int j=0;j<folds;j++) {
                float s=2f*j/folds-1,t=s+2f/folds;
                float pleat=j%2==0?.032f:-.032f;
                P l=hub.offset(a,scale*(.21f-.15f*s*s+pleat),s*.39f*scale,scale*(lift*.46f-.23f*s*s-pleat),scale*.36f);
                P r=hub.offset(a,scale*(.21f-.15f*t*t-pleat),t*.39f*scale,scale*(lift*.46f-.23f*t*t+pleat),scale*.36f);
                float u=(s+t)*.5f;
                float curl=.055f*(float)Math.sin(j*4.2+i);
                P tip=hub.offset(a,scale*(.35f-.23f*u*u+curl),u*.5f*scale,scale*(lift*.61f-.37f*u*u+curl),scale*.71f);
                int rgb=silver ? (i%3==0?0xAFCABD:0x659E89) : i%3==0?0x719248:0x47845C;
                face(hub,l,r,rgb,j%2==0?.72f:.94f,true);
                face(l,tip,r,rgb,1,true);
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
        if (level==2) {
            // Retain the tiered pine and spreading koa silhouettes on distant ridges.
            if (pine) {
                crown(top.offset(0,0,0,-.76f,0),2.52f,2.03f,rgb,5);
                crown(top.offset(0,0,0,1.36f,.16f),1.82f,2.55f,0x557735,5);
            } else {
                for (int i=0;i<3;i++) {
                    P lobe=top.offset(i*TAU/3,1.8f,0,1.25f-i*.63f,.18f);
                    crown(lobe,3.22f,1.46f,i==0?0x57823D:rgb,4);
                }
            }
            return;
        }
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
            if (grape) {
                crown(limb,width*.8f,width*.5f,color,level==1?4:6);
                int leaves=level==0?16:4;
                for (int j=0;j<leaves;j++) {
                    float angle=a+j*GOLDEN;
                    P base=limb.offset(angle,width*.54f,0,width*.17f*(j%4-1),.07f);
                    int green=j==2 && level==0?0xA95532:j%3==0?0x52774B:0x749744;
                    if (level==0) leaf(base,angle,.45f,.22f,.19f-.09f*(j%3),green);
                    else spray(base,angle,.54f,.25f,.14f,green);
                }
            } else {
                // Keep some daylight between the boughs. The old koa and pine
                // shared the same solid green lumps, right down to their edges.
                crown(limb,width*.79f,width*(pine?.57f:.35f),color,level==0?6:4);
                int clusters=level==0?8:5;
                for (int j=0;j<clusters;j++) {
                    float angle=a+j*GOLDEN;
                    float lift=width*.15f*(j%3-1);
                    // The small satellite crowns drop out across the river.
                    // Tuck their remaining leaves back into the main canopy.
                    P edge=level==0 ? limb.offset(angle,width*.67f,0,lift,.13f)
                            : limb.offset(angle,width*.35f,0,lift*.47f,.05f);
                    if (level==0) crown(edge,width*.4f,width*(pine?.35f:.22f),color,5);
                    int tips=level==0?9:2;
                    for (int q=0;q<tips;q++) {
                        float dir=angle+GOLDEN*q;
                        float rise=width*(pine?.2f+.14f*(q%3):.1f-.12f*(q%4));
                        float reach=width*(level==0?.57f:.84f);
                        float w=pine?(level==0?.095f:.24f):(level==0?.17f:.29f);
                        spray(edge,dir,reach,width*w,rise,color);
                    }
                }
            }
        }
    }

    private void spray(P base,float a,float span,float width,float rise,int rgb) {
        float flex=Math.min(.42f,span*.5f);
        P l=base.offset(a,span*.54f,-width,rise*.64f+.07f,flex*.5f);
        P r=base.offset(a,span*.6f,width,rise*.64f,flex*.55f);
        P tip=base.offset(a,span,0,rise,flex);
        face(base,l,r,rgb,.82f,true);
        face(l,r,tip,rgb,1,true);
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

    private void citrus() {
        P top=trunk(Kind.CITRUS,.12f);
        if (level==2) {
            crown(top,2.17f,1.76f,0x497832,6);
            return;
        }
        for (int i=0;i<7;i++) {
            float a=i*GOLDEN,t=.83f-i*.085f;
            P fork=new P(top.x*t*t,top.y*t,0,top.sway*t*t);
            P limb=top.offset(a,.29f+i*.20f,0,1.23f-i*.31f,.13f);
            int leaf=i<2 ? 0x6E963B : i%2==0 ? 0x477F36 : 0x346439;
            stem(fork,limb,.105f,.046f,level==0?5:3,0x67472F);
            crown(limb,level==0?.97f:1.1f,.8f,leaf,level==0?8:5);
            if (level>0) continue;
            for (int j=0;j<21;j++) {
                float b=a+j*GOLDEN;
                P outer=limb.offset(b,.72f,0,.19f*(j%5-2),.14f);
                if (j%3==0) crown(outer,.42f,.39f,leaf,5);
                P twig=outer.offset(b,.33f,0,.06f,.09f);
                spray(outer,b,.54f,.16f,.19f,leaf);
                leaf(twig,b+.66f,.32f,.094f,-.15f,0x80A241);
                leaf(twig,b-.6f,.28f,.105f,.08f,0x547D2D);
                if (j%4!=0) continue;
                P fruit=outer.offset(b,.43f,0,-.21f,.04f);
                stem(outer,fruit,.011f,.007f,3,0x736235);
                orange(fruit,(j+i)%3==0?0xFFD743:0xFF901B);
            }
        }
    }

    private void orange(P mid,int rgb) {
        P top=mid.offset(0,0,0,.092f,0),base=mid.offset(0,0,0,-.092f,0);
        for (int i=0;i<7;i++) {
            float a=i*TAU/7,b=(i+1)*TAU/7;
            P u=mid.offset(a,.081f,0,.036f,0),v=mid.offset(b,.081f,0,.036f,0);
            P l=mid.offset(a,.077f,0,-.044f,0),r=mid.offset(b,.077f,0,-.044f,0);
            face(top,v,u,rgb,1,false);
            face(l,u,v,rgb,1,false);
            face(l,v,r,rgb,.97f,false);
            face(base,l,r,rgb,.87f,false);
        }
    }

    private void sward(boolean dry) {
        int n=level==0?11:5;
        for (int i=0;i<n;i++) {
            float a=GOLDEN*i,u=i/(float)n;
            float w=level==0?.032f:.06f;
            P l=ROOT.offset(a,.08f*u,-w,-.046f,0);
            P r=ROOT.offset(a,.08f*u,w,-.046f,0);
            P tip=ROOT.offset(a,.09f+.27f*u,.032f,.29f-.18f*u,.32f-.11f*u);
            int rgb=dry?(i%3==0?0xCEA14F:0xAC873F):(i%3==0?0x89AC46:0x507933);
            face(l,r,tip,rgb,1,true);
        }
    }

    // Rigid, ground-pinned facets. A scallop fans out from a single hinge,
    // while loose volcanic chips have a broken rim and an off-centre crest.
    private void shingle(boolean shell) {
        int n=level==0?(shell?12:7):(shell?5:4);
        P tip=shell?new P(-.043f,.016f,0,0):new P(-.022f,.058f,.012f,0);
        P prev=null;
        for (int i=0;i<=n;i++) {
            float a=shell?2.08f*i/n-1.04f:TAU*i/n;
            float reach=shell?.083f:(i%n%2==0?.158f:.129f);
            float y=shell?(i%2==0?.012f:.024f):.016f+.007f*(i%n%3);
            P rim=new P((float)Math.cos(a)*reach-(shell?.043f:0),y,(float)Math.sin(a)*reach*.73f,0);
            if (prev!=null) {
                int tint=shell?(i%2==0?0xFDDEA6:0xC98B67):(i%3==0?0x786357:0x615B55);
                face(tip,rim,prev,tint,1,false);
                if (shell) {
                    P base=new P(0,-.04f,0,0);
                    face(base,prev,rim,tint,.72f,false);
                    if (i==1) face(base,tip,prev,tint,.84f,false);
                    if (i==n) face(base,rim,tip,tint,.84f,false);
                } else {
                    P l=new P(prev.x,-.105f,prev.z,0),r=new P(rim.x,-.105f,rim.z,0);
                    face(l,prev,rim,tint,.83f,false);
                    face(l,rim,r,tint,.78f,false);
                }
            }
            prev=rim;
        }
    }

    private void ohia() {
        P top=trunk(Kind.OHIA,.34f);
        if (level==2) {
            crown(top,2.63f,1.86f,0x3C6241,6);
            crown(top.offset(1,.65f,0,1.14f,.17f),1.63f,1.34f,0x537C46,4);
            return;
        }
        // Short, uneven forks with red brushes standing above the leaf pads.
        for (int i=0;i<8;i++) {
            float a=i*GOLDEN,p=i/7f,t=.79f-.43f*p;
            P fork=new P(top.x*t*t,top.y*t,0,top.sway*t*t);
            P pad=top.offset(a,.33f+1.68f*p,0,1.48f-2.24f*p,.16f);
            stem(fork,pad,.128f,.047f,level==0?5:3,0x574139);
            int green=i%3==0?0x597F43:0x396548;
            crown(pad,1.07f,.88f,green,level==0?7:4);
            for (int j=0;j<(level==0?11:5);j++) {
                float b=a+j*GOLDEN;
                P edge=pad.offset(b,.62f,0,j%2==0?.32f:-.18f,.12f);
                spray(edge,b,.74f,.29f,j%2==0?.38f:-.15f,green);
                if (level==0) {
                    leaf(edge,b+.4f,.56f,.18f,.23f,0x74A158);
                    leaf(edge,b-.5f,.54f,.21f,-.19f,green);
                }
                if (j%4!=0) continue;
                P flower=edge.offset(b,.36f,0,.21f,.12f);
                if (level==1) crown(flower,.146f,.14f,0xEE4126,4);
                else for (int q=0;q<9;q++) {
                    float f=q*GOLDEN;
                    float h=.19f-.012f*q;
                    face(flower,flower.offset(f,.12f,-.024f,h,.047f),
                            flower.offset(f,.12f,.024f,h,.047f),q%3==0?0xFF6E2A:0xE93323,1,true);
                }
            }
        }
    }

    private void hibiscus() {
        for (int i=0;i<7;i++) {
            float a=i*GOLDEN;
            P branch=ROOT.offset(a,.09f+.091f*i,0,1.49f-.128f*i,.24f);
            stem(ROOT,branch,.046f,.021f,3,0x675038);
            int green=i%2==0?0x508638:0x357647;
            crown(branch,.42f,.35f,green,level==0?6:4);
            if (level==0) for (int j=0;j<11;j++) {
                float b=a+j*GOLDEN;
                P edge=branch.offset(b,.2f,0,.13f*(j%3-1),.046f);
                leaf(edge,b,.34f,.146f,.25f-.14f*(j%4),green);
            }
            P flower=branch.offset(a,.41f,0,.18f,.10f);
            stem(branch,flower,.022f,.012f,3,green);
            // A tilted corolla with overlapping scalloped petals and a protruding style.
            for (int j=0;j<5;j++) {
                float b=j*TAU/5;
                P l=petal(flower,a,b-.72f,.143f);
                P r=petal(flower,a,b+.72f,.143f);
                face(flower,l,r,0xE84A22,1,true);
                if (level==0) face(l,r,petal(flower,a,b,.19f),0xFF9E24,1,true);
            }
            if (level==0) {
                P tip=flower.offset(a,.135f,0,.091f,.045f);
                stem(flower,tip,.013f,.009f,3,0xFFBA24);
                crown(tip,.027f,.023f,0xFFE787,5);
            }
        }
    }

    private P petal(P flower,float a,float b,float r) {
        float y=r*(float)Math.sin(b);
        return flower.offset(a,.058f-.56f*y,r*(float)Math.cos(b),.042f+.83f*y,.03f);
    }

    private void taro() {
        for (int i=0;i<8;i++) {
            float a=i*GOLDEN;
            P base=ROOT.offset(a,.09f+.066f*i,0,1.15f-.094f*i,.46f-.027f*i);
            stem(ROOT,base,.039f,.024f,level==0?5:3,0x7C8546);
            // The petiole meets the blade inside the notch between the two lobes.
            P tip=base.offset(a,.59f,0,-.15f-.036f*i,.25f);
            P rib=base.offset(a,.28f,0,.038f-.021f*i,.12f);
            for (int side=-1;side<=1;side+=2) {
                P ear=base.offset(a,-.21f,.16f*side,.134f,.07f);
                P shoulder=base.offset(a,.046f,.328f*side,.057f,.11f);
                P rim=base.offset(a,.36f,.238f*side,-.051f-.022f*i,.18f);
                int green=i%3==0?0x78A94C:0x428858;
                face(base,ear,shoulder,green,.88f,true);
                if (level==0) {
                    face(base,shoulder,rib,green,.97f,true);
                    face(rib,shoulder,rim,green,.81f,true);
                    face(rib,rim,tip,green,.88f,true);
                } else face(base,shoulder,tip,green,.93f,true);
            }
        }
    }

    private void heliconia() {
        for (int i=0;i<(level==0?9:5);i++) {
            float a=i*GOLDEN,h=1.14f-i*.074f;
            P stem=ROOT.offset(a,.25f,0,h,.47f*h);
            face(ROOT.offset(a,0,-.04f,0,0),ROOT.offset(a,0,.04f,0,0),stem,0x68873A,1,true);
            leaf(stem,a,.62f+i*.043f,.18f,.86f-i*.16f,i%3==0?0x689E37:0x39824D);
        }
        P spike=new P(0,2.01f,0,.97f);
        stem(ROOT,spike,.031f,.018f,3,0x719239);
        for (int i=0;i<6;i++) {
            float a=i*(TAU*.5f+.09f);
            P bud=spike.offset(a,0,0,-i*.087f,-i*.042f);
            float reach=.16f+.012f*i;
            P tip=bud.offset(a,reach,0,.158f,.13f);
            int color=i<2?0xEF6C1E:0xDB321A;
            for (int side=-1;side<=1;side+=2) {
                P rim=bud.offset(a,.077f,.036f*side,.071f,.06f);
                if (level!=0) { face(bud,rim,tip,color,.92f,true); continue; }
                P throat=bud.offset(a,.018f,0,.088f,.043f);
                P keel=bud.offset(a,.091f,0,.013f,.065f);
                P lip=bud.offset(a,reach*.85f,.017f*side,.092f,.104f);
                face(bud,keel,rim,color,.84f,true);
                face(bud,rim,throat,color,1,true);
                face(keel,lip,rim,color,.95f,true);
                face(keel,tip,lip,0xF5801A,.94f,true);
                face(throat,rim,lip,0xFFB321,1,true);
                face(throat,lip,tip,0xFFCF39,1,true);
            }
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
        int count=level==0?17:10;
        P top=new P(0,.66f,0,.28f);
        stem(ROOT,top,.048f,.027f,level==0?5:3,0x674332);
        for (int i=0;i<count;i++) {
            float a=i*GOLDEN,p=i/(float)count;
            float span=.22f+.68f*p,h=1.05f-1.36f*p;
            P root=top.offset(a,0,0,-.31f*p,-.13f*p);
            int rgb=p<.21f?0xBC4051:p<.45f?0x892F49:i%3==0?0x56833B:0x327449;
            int bends=level==0?5:3;
            P l=root,r=root;
            for (int j=1;j<=bends;j++) {
                float t=j/(float)bends;
                float w=j==bends?0:(level==0?.14f:.17f)*(float)Math.sin(t*Math.PI);
                float lift=h*t+(.69f+.86f*p)*t*(1-t);
                P next=root.offset(a,span*t,0,lift,.57f*t);
                P u=next.offset(a,0,-w,w*.33f,0),v=next.offset(a,0,w,-w*.25f,0);
                face(l,u,r,rgb,.8f+.2f*t,true);
                face(r,u,v,rgb,.74f+.2f*t,true);
                l=u; r=v;
            }
        }
    }

    private void vine() {
        int count=level==0?6:4;
        for (int i=0;i<count;i++) {
            float a=i*GOLDEN;
            P prev=ROOT;
            int nodes=level==0?5:3;
            for (int j=1;j<=nodes;j++) {
                float t=j/(float)nodes;
                float side=j%2==0?1:-1;
                P node=ROOT.offset(a,t*(.77f+.07f*i),.045f*side,.052f+.027f*t,.04f*t);
                face(prev,node.offset(a,0,-.019f,0,0),node.offset(a,0,.019f,0,0),0x747234,1,true);
                int rgb=j%2==0?0x488643:0x729C37;
                if (level==0) leaf(node,a+side,.24f,.108f,.04f,rgb);
                else spray(node,a+side,.34f,.14f,.07f,rgb);
                if (i%2==0 && j==nodes-1) {
                    int petals=level==0?8:5;
                    for (int k=0;k<petals;k++) {
                        float b=k*TAU/petals,c=(k+1)*TAU/petals;
                        P l=node.offset(b,.091f,0,.108f,.16f);
                        P r=node.offset(c,.091f,0,.108f,.16f);
                        face(node,l,r,0xE758B6,k%2==0?.88f:1,true);
                    }
                }
                prev=node;
            }
        }
    }

    private void tuft(boolean oats) {
        // On the dunes at Key Biscayne you can see the seed heads nodding
        // above the blades. Give the grass a low arch and let the stalks stand up.
        int n=level==0?24:8;
        for (int i=0;i<n;i++) {
            float a=i*GOLDEN,p=i/(float)n;
            float h=(oats?.89f:.69f)*(1-.85f*p);
            float span=.12f+p*.66f;
            float w=level==0?.029f:.063f;
            P root=ROOT.offset(a,span*.21f,0,-.08f,0);
            P bend=ROOT.offset(a,span*.55f,0,h*.65f+.18f*p,h*.48f);
            P tip=ROOT.offset(a,span,0,h,h*.91f+.24f*p);
            int rgb=oats?(i%3==0?0xACA34E:0x949A4F):i%3==0?0xA69347:0x859449;
            P l=bend.offset(a,0,-w,0,0),r=bend.offset(a,0,w,0,0);
            face(root,l,r,rgb,.87f,true);
            face(l,r,tip,rgb,1,true);
        }
        if (oats) for (int i=0;i<(level==0?7:3);i++) {
            float a=i*GOLDEN,h=1.34f-i*.088f;
            P tip=ROOT.offset(a,.11f+.063f*i,0,h,h*1.1f);
            float w=level==0?.013f:.027f;
            // The old single triangle disappeared edge-on at Strand, leaving
            // little tufts of grain floating above the beach.
            stem(ROOT,tip,w*1.26f,w,3,0xB8A054);
            if (level==0) for (int j=0;j<6;j++) {
                P grain=tip.offset(a,.013f*j,j%2==0?.018f:-.018f,j*.032f,.02f*j);
                crown(grain,.025f,.054f,0xD6A961,3);
            } else spray(tip,a,.11f,.052f,.19f,0xD6A961);
        }
    }
}
