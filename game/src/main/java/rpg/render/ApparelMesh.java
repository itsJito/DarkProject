package rpg.render;

import java.util.Arrays;
import rpg.actor.Apparel;
import rpg.actor.Apparel.Cut;
import rpg.actor.Appearance;
import rpg.actor.Body;
import rpg.render.CharModel.Seg;
import static rpg.actor.Apparel.Position.*;

/** Tailoring in model pixels. Sew details into each cached segment so a sleeve stays on its
 * own arm in the mirror, on the run and in a fall. Nothing here runs per animation frame. */
final class ApparelMesh {
    private final Appearance a;
    private final Body b;
    private final Skin.Armor armor;
    private final CharModel model;
    private final CharModel.Quads q = new CharModel.Quads();
    private final Outfit.Top top;
    private final Outfit.Legs legs;
    private final Outfit.Shoes shoes;
    private final boolean bareTop, bareLegs, bareFeet, jacket, vest;
    private final float tx, tz;

    ApparelMesh(CharModel model, Skin skin) {
        this.model = model;
        a = skin.look;
        b = skin.body;
        armor = skin.cover;
        top = Outfit.top(a);
        legs = Outfit.legs(a);
        shoes = Outfit.shoes(a);
        bareTop = (a.bare & Appearance.BARE_TOP) != 0;
        bareLegs = (a.bare & Appearance.BARE_LEGS) != 0;
        bareFeet = (a.bare & Appearance.BARE_FEET) != 0;
        jacket = a.outer == Appearance.OUTER_JACKET;
        vest = a.outer == Appearance.OUTER_VEST;
        tx = b.torso[0] * b.girth / 2;
        tz = b.torso[2] * b.depth / 2;
    }

    void fit() {
        if (armor == null || armor.head() == null) head();
        if (armor == null || armor.body() == null && armor.cape() == null) {
            if (!bareTop || jacket || vest || a.neck!=0) bodice();
            if (armor == null || armor.hands() == null) {
                sleeve(1);
                sleeve(-1);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            if (armor == null || armor.legs() == null) leg(side);
            if (!bareFeet && (armor == null || armor.feet() == null)) shoe(side);
        }
    }

    private void sew(Seg seg) {
        if (q.n == 0) return;
        float[] src = model.base[seg.ordinal()], dst = Arrays.copyOf(src, src.length + q.n);
        System.arraycopy(q.v, 0, dst, src.length, q.n);
        model.base[seg.ordinal()] = dst;
        q.n = 0;
    }

    private static int shade(int color, float k) { return Skin.shade(color | 0xff000000, k); }
    private static float clamp(float x) { return Math.clamp(x, 0, 1); }

    private void block(int rgb, float x, float y, float z, float w, float h, float d) {
        // Three adjacent edges describe all six faces, including the little underside at a cuff.
        float x0=x-w/2, y0=y-h/2, z0=z-d/2, x1=x+w/2, y1=y+h/2, z1=z+d/2;
        float[] lbf={x0,y0,z0}, rbf={x1,y0,z0}, ltf={x0,y1,z0}, rtf={x1,y1,z0};
        float[] lbb={x0,y0,z1}, rbb={x1,y0,z1}, ltb={x0,y1,z1};
        q.quad(lbf,rbf,ltf,rgb,0,0,-1);
        q.quad(lbb,rbb,ltb,rgb,0,0,1);
        q.quad(lbf,ltf,lbb,rgb,-1,0,0);
        q.quad(rbf,rtf,rbb,rgb,1,0,0);
        q.quad(lbf,rbf,lbb,rgb,0,-1,0);
        q.quad(ltf,rtf,ltb,rgb,0,1,0);
    }

    /** A length of binding between two points on the chest, with the ends tucked into the cloth. */
    private void tape(int rgb, float x0, float y0, float x1, float y1, float z, float width, float depth) {
        int first = q.n;
        float dx=x1-x0, dy=y1-y0, length=(float)Math.hypot(dx,dy);
        block(rgb, 0, 0, z, length, width, depth);
        for (int i=first; i<q.n; i+=10) {
            float x=q.v[i], y=q.v[i+1], nx=q.v[i+7], ny=q.v[i+8];
            q.v[i]=(x0+x1)/2+(x*dx-y*dy)/length;
            q.v[i+1]=(y0+y1)/2+(x*dy+y*dx)/length;
            q.v[i+7]=(nx*dx-ny*dy)/length;
            q.v[i+8]=(nx*dy+ny*dx)/length;
        }
    }

    private void bodice() {
        int c = jacket || vest ? a.outerRgb() : a.topRgb();
        int light = shade(c, 1.23f), shadow = shade(c, .67f);
        boolean hood = !jacket && top.detail()==Outfit.T_HOOD, leather = top.detail()==Outfit.T_LEATHER;
        boolean shell = jacket || vest || top.loose()>0 && top.layer()!=Outfit.LAYER_UNDERSHIRT;
        boolean collar = top.neck()==Outfit.NECK_COLLAR || jacket;
        boolean cropped = a.top==29 || a.apparel.cut(BASE, Cut.CROP_TANK) || a.apparel.cut(BASE, Cut.BUSTIER);
        boolean waistcoat = top.layer()==Outfit.LAYER_UNDERSHIRT && top.detail()==Outfit.T_BUTTONS;
        boolean coat = top.layer()==Outfit.LAYER_OPEN_FRONT;
        float puff = shell ? .25f : 0, z = -tz-puff;
        if (vest && a.outerColor==12) {
            for (int s=-1; s<=1; s+=2) block(0xeee9c3,s*tx*.58f,3.1f,z-.13f,tx*.62f,.72f,.44f);
        } else if (vest) {
            // Leave the unit lettering above the ammunition pouches.
            int webbing = a.outerColor==23 ? 0x28323f : shade(c,.76f);
            for (int i=-1; i<=1; i++) {
                block(webbing, i*1.62f, 3.25f, z-.21f, 1.44f, 2.2f, .78f);
                block(shade(webbing,1.25f), i*1.62f, 4.15f, z-.49f, 1.47f, .56f, .38f);
            }
            for (int s=-1; s<=1; s+=2)
                block(webbing, s*tx*.65f, 9.4f, tz+.26f, .76f, 5.2f, .4f);
        } else if (!bareTop || jacket) {
            // Keep the drawing in the atlas. Ease out just the side seams at the hem.
            if (shell) {
                float ease = jacket ? .12f : top.loose();
                float[] v=model.outer[Seg.TORSO.ordinal()];
                for (int i=0; i<v.length; i+=10) {
                    float t=clamp((7-v[i+1])/6);
                    v[i]*=1+t*ease*.43f;
                    if (v[i+2]>0) v[i+2]*=1+t*ease*.5f;
                }
            }
            var style=a.apparel.at(BASE);
            if (!jacket && top.neck()==Outfit.NECK_CREW && !hood) {
                int binding = a.top==24 ? 0x222332 : shade(c,.74f);
                for(int side=-1; side<=1; side+=2)
                    tape(binding,side*1.65f,11.94f,side*.78f,11.37f,z-.07f,.25f,.22f);
                block(binding,0,11.38f,z-.08f,1.63f,.26f,.24f);
            }
            if (style!=null && !jacket) {
                switch(style.cut()) {
                    case CRYSTAL_DRESS, SLIP -> {
                        for(int side=-1; side<=1; side+=2) {
                            tape(style.accent(),side*tx*.7f,11.86f,side*tx*.55f,10.05f,z-b.bust*.32f,.23f,b.bust*.65f+.2f);
                            tape(style.trim(),side*tx*.7f,11.86f,side*tx*.55f,9.13f,-z,.38f,.24f);
                        }
                    }
                    case APRON -> {
                        block(style.trim(),0,3.2f,z-b.hips*.31f,tx*1.67f,6.37f,.27f);
                        block(shade(style.trim(),.7f),0,3.14f,z-b.hips*.31f-.18f,tx*.88f,1.83f,.29f);
                    }
                    case DEALER -> {
                        for(int side=-1; side<=1; side+=2)
                            tape(style.accent(),0,10.12f,side*.79f,10.24f,z-b.bust*.71f,.7f,.44f);
                    }
                    default -> { }
                }
            }
            if (collar || coat || waistcoat) {
                boolean lapel = jacket || coat || leather;
                for (int s=-1; s<=1; s+=2) {
                    float chest=z-b.bust;
                    tape(light,s*1.15f,11.9f,s*2.08f,10.2f,z-b.bust*.52f,.78f,.48f+b.bust);
                    if (lapel) {
                        tape(shadow,s*2.06f,10.4f,s*.72f,7.85f,chest-.1f,.9f,.36f);
                        tape(light,s*1.78f,10.23f,s*.46f,7.92f,chest-.3f,.2f,.1f);
                        tape(shadow,s*.72f,7.9f,s*.21f,6.05f,z,.55f,.35f);
                        block(shadow,s*tx*.58f,3.17f,z,.45f*tx,.35f,.53f);
                    }
                }
                if (jacket)
                    for (int i=0; i<2; i++) block(shadow,0,5.22f-i*1.4f,z,.31f,.31f,.43f);
            }
            if (hood) {
                for (int s=-1; s<=1; s+=2) {
                    // Miami hoodies spend most of their lives in the A/C. Give the pocket a real opening.
                    tape(shadow,s*1.53f,4.25f,s*2.7f,2.45f,z-.12f,.32f,.28f);
                    tape(light,s*1.61f,4.35f,s*2.78f,2.55f,z-.22f,.15f,.18f);
                    tape(shadow,s*1.31f,11.5f,s*1.09f,7.92f,z-b.bust*.5f,.27f,.26f+b.bust);
                    tape(0xeee7d8,s*1.31f,11.5f,s*1.09f,7.92f,z-b.bust-.15f,.14f,.15f);
                    block(0xba9860,s*1.09f,7.8f,z-b.bust-.16f,.2f,.43f,.21f);
                }
            }
            if (top.detail()==Outfit.T_POLICE || top.detail()==Outfit.T_TACTICAL) {
                for(int s=-1; s<=1; s+=2)
                    block(shadow,s*tx*.59f,7.99f,z-b.bust,tx*.56f,.43f,.45f);
                block(0x29292d,0,.73f,0,2*(tx+b.hips*.45f+.14f),.94f,2*(tz+b.hips*.3f+.14f));
                block(0xaa9b77,0,.73f,-tz-b.hips*.3f-.17f,1.25f,.62f,.22f);
            } else if (!jacket && (cropped || top.detail()==Outfit.T_TEE || top.detail()==Outfit.T_POLO || hood || leather)) {
                float y=cropped ? (a.top==29 ? 2.8f : 3.8f) : .44f;
                float width=(tx+b.hips*.45f+puff)*(1+(shell ? top.loose()*.43f : 0));
                block(shade(c,.89f),0,y,0,2*width+.16f,hood ? 1.26f : .39f,2*(tz+b.hips*.3f+puff)+.28f);
            }
        }
        if (a.neck>0 && !vest) {
            var chain=a.apparel.at(NECK);
            int gold=chain==null ? 0xe5b742 : chain.rgb();
            float depth=z-b.bust-.32f;
            for(int s=-1; s<=1; s+=2) {
                tape(shade(gold,.73f),s*2.25f,11.96f,0,8.8f,depth,.28f,.18f);
                tape(gold,s*2.25f,12,0,8.84f,depth-.11f,.18f,.12f);
            }
            if(a.apparel.cut(NECK,Cut.DIAMOND_CHAIN))
                block(gold,0,8.52f,depth,.56f,.75f,.32f);
        }
        sew(Seg.TORSO);
    }

    private void sleeve(int side) {
        int length = jacket ? 19 : bareTop ? 0 : switch (top.sleeve()) {
            case Outfit.SLEEVE_SHORT -> 8;
            case Outfit.SLEEVE_ELBOW -> 13;
            case Outfit.SLEEVE_LONG -> 20;
            default -> 0;
        };
        float x=b.arm[0]*b.limb/2, z=b.arm[2]*b.limb/2;
        Seg upper=side>0 ? Seg.R_ARM_UP : Seg.L_ARM_UP, lower=side>0 ? Seg.R_ARM_LO : Seg.L_ARM_LO;
        int c=jacket ? a.outerRgb() : a.topRgb();
        if (length>0) {
            float extra=length==13 ? -.06f : jacket || top.loose()>0 ? .32f : .08f;
            float h=length>14 ? .63f : .31f;
            int cuff = jacket ? shade(c,.9f) : switch (a.top) {
                case 24 -> 0x242439;
                case 25, 28 -> 0xf7f1e1;
                default -> shade(c,.81f);
            };
            float y=Body.ARM_TOP-length*.5f+h*.5f;
            block(cuff,0,length>12 ? y-Body.ARM_CUT : y,0,2*(x+extra),h,2*(z+extra));
            sew(length>12 ? lower : upper);
            if (top.detail()==Outfit.T_POLICE || top.detail()==Outfit.T_TACTICAL || jacket) {
                block(shade(c,.71f),0,2.19f,0,1.76f*x,.24f,.76f);
                block(jacket ? shade(c,1.25f) : 0xc6aa68,side*.54f*x,2.34f,0,.31f,.15f,.31f);
                sew(upper);
            }
        }
        var band=a.apparel.at(side>0 ? WRIST : WATCH);
        if (band!=null && length<18) {
            block(band.rgb(),0,-3.18f,0,2*x+.25f,.46f,2*z+.25f);
            if (side<0) {
                block(band.trim(),-x-.15f,-3.18f,0,.38f,1.19f,1.24f);
                block(band.cut()==Cut.DIGITAL ? 0x9fb992 : 0xeee8cc,-x-.38f,-3.18f,0,.13f,.88f,.93f);
            }
            sew(lower);
        }
    }

    private void leg(int side) {
        Seg thigh=side>0 ? Seg.R_LEG_UP : Seg.L_LEG_UP, shin=side>0 ? Seg.R_LEG_LO : Seg.L_LEG_LO;
        float x=2*b.limb-.13f, z=2*b.limb;
        var socks=a.apparel.at(SOCKS);
        if (socks!=null && (bareLegs || legs.kind()==Outfit.L_SHORTS || legs.kind()==Outfit.L_MINI)
                && (bareFeet || shoes.rows()<7)) {
            block(socks.rgb(),0,-2.71f,0,x*2,.38f,z*2);
            sew(shin);
        }
        if (bareLegs || Outfit.skirtLength(a)>0) return;
        boolean cargo=legs.detail()==Outfit.D_CARGO || a.apparel.cut(LEGS,Cut.CARGOS)
                || a.apparel.cut(LEGS,Cut.CARGO_SHORTS) || a.apparel.cut(LEGS,Cut.HIGH_CARGOS);
        boolean flare=a.bottom==23 || a.apparel.cut(LEGS,Cut.FLARES);
        boolean baggy=legs.loose()>.22f;
        boolean elastic=legs.detail()==Outfit.D_DRAWSTRING;
        int c=a.bottomRgb();
        float puff=legs.loose()>0 ? .25f : 0;
        // All the extra width belongs on the outside. Moving the inseams would join both legs.
        for (Seg seg : new Seg[]{thigh, shin}) {
            float[] v=model.outer[seg.ordinal()];
            for (int i=0; i<v.length; i+=10) {
                float low=seg==shin ? clamp(-v[i+1]/4) : 0;
                float ease=(baggy ? .19f : 0)+(flare ? .38f : elastic ? -.105f : .04f)*low;
                if (side*v[i]>0) v[i]*=1+ease;
                else v[i]*=.93f;
                v[i+2]*=1+ease*.6f;
            }
        }
        if (cargo) {
            float outside=side*(x+puff+(baggy ? .38f : 0));
            block(shade(c,.8f),outside,-3.94f,0,.83f,2.57f,2.83f);
            block(shade(c,1.16f),outside+side*.21f,-3.04f,0,.74f,.76f,3);
            block(shade(c,.5f),outside+side*.59f,-3.12f,0,.18f,.26f,.36f);
        } else if (legs.kind()==Outfit.L_TROUSERS && !elastic) {
            block(shade(c,.78f),side*.23f,-1.54f,z+puff,1.35f*x,1.56f,.29f);
            block(shade(c,1.14f),side*.23f,-.92f,z+puff+.13f,1.39f*x,.22f,.18f);
        }
        sew(thigh);
        if (legs.kind()==Outfit.L_CROPPED || legs.kind()==Outfit.L_SHORTS || elastic) {
            float bottom=legs.kind()==Outfit.L_CROPPED ? -3.5f : legs.kind()==Outfit.L_SHORTS ? -.5f
                    : -6+(bareFeet ? 0 : shoes.rows()/2f);
            float height=legs.kind()==Outfit.L_SHORTS ? .41f : .79f;
            if(bottom<0) {
                float width=x+puff+(elastic ? -.12f : .08f);
                if (legs.kind()==Outfit.L_SHORTS) width=x-.13f;
                float depth=legs.kind()==Outfit.L_SHORTS ? z-.25f : z+puff;
                block(shade(c,legs.kind()==Outfit.L_CROPPED ? 1.22f : .8f),side*.13f,bottom+height/2,0,width*2,height,depth*2);
            }
        }
        sew(shin);
    }

    private void shoe(int side) {
        var style=a.apparel.at(SHOES);
        int c=a.shoesRgb();
        boolean heel=a.apparel.cut(SHOES,Cut.STILETTO) || a.apparel.cut(SHOES,Cut.PUMP);
        boolean dress=shoes.style()==Outfit.S_POINTED || shoes.style()==Outfit.S_BUCKLE;
        boolean sandal=shoes.sandal(), boot=shoes.rows()>=7, platform=a.apparel.cut(SHOES,Cut.PLATFORM);
        boolean lace=shoes.style()==Outfit.S_LACES;
        int sole=switch (a.shoes) {
            case 23 -> 0xdbb681;
            case 8,21,22,24 -> 0xe4e0d8;
            case 25 -> 0xb9b09c;
            default -> shade(c,.46f);
        };
        float x=(2*b.limb-.13f)*.91f, z=2*b.limb*.93f;
        float soleH=platform ? .79f : dress || sandal ? .24f : boot ? .48f : .37f;
        float base=-Body.SHIN, toe=-z-(dress ? 1.56f : 1.33f);
        // A separate welt keeps the sole continuous around the heel. Its bottom is exactly on the rig floor.
        if (heel) {
            // Lift the back of the foot, keeping the ball on the pavement. A heel drawn over
            // a flat shoe disappears into the leg as soon as you turn the model sideways.
            float[] foot=model.base[(side>0 ? Seg.R_LEG_LO : Seg.L_LEG_LO).ordinal()];
            for(int i=0; i<foot.length; i+=10) {
                float rise=clamp((foot[i+2]+z)/(2*z))*clamp((base+2-foot[i+1])/2);
                foot[i+1]+=rise*1.4f;
            }
            block(c,0,base+.78f,z-.28f,a.apparel.cut(SHOES,Cut.PUMP) ? .87f : .33f,1.56f,.42f);
            block(sole,0,base+.11f,z-.28f,.49f,.22f,.53f);
            block(c,0,base+1.59f,z-.27f,x*1.83f,.31f,.84f);
            block(c,0,base+2.1f,0,x*2+.19f,.22f,z*2+.24f);
        } else block(sole,0,base+soleH/2,.08f,2*x+.22f,soleH,2*z+.08f);
        block(sole,0,base+soleH/2,-z-.36f,x*(dress ? 1.56f : 1.92f),soleH,1.42f);
        block(sole,0,base+soleH/2,toe+.19f,x*(dress ? .96f : 1.55f),soleH,.53f);
        float y=base+soleH;
        if (sandal) {
            block(a.skinRgb(),0,y+.23f,-z-.57f,x*1.65f,.5f,1.22f);
            block(c,0,y+.51f,-z-.41f,x*1.83f,.31f,.48f);
            if (shoes.style()==Outfit.S_SANDAL_CROSS) block(c,0,y+.51f,-z-.97f,x*1.68f,.25f,.23f);
        } else {
            int cap=a.shoes==24 ? 0xf4ebdd : shade(c,1.09f);
            block(c,0,y+.31f,-z-.41f,x*(dress ? 1.42f : 1.79f),.72f,1.23f);
            block(cap,0,y+.22f,toe+.22f,x*(dress ? .88f : 1.43f),.5f,.52f);
            if(lace) {
                block(shade(c,.74f),0,y+.84f,-z-.09f,x,.68f,.74f);
                for(int i=0;i<3;i++)
                    block(style!=null ? style.trim() : boot ? shade(c,1.85f) : 0xe2dfd4,0,y+.72f+i*.23f,-z-.54f+i*.14f,x*1.13f,.12f,.23f);
            }
            if (a.shoes==22) {
                for(int row=0;row<2;row++) for(int col=0;col<5;col++)
                    if((row+col)%2==0) block(0xfff5d9,(col-2)*x*.28f,y+.12f+row*.24f,toe-.07f,x*.28f,.24f,.12f);
            }
            if (boot) {
                float cuff=base+Math.min(5.6f,shoes.rows()*.5f);
                int rim=style!=null ? style.trim() : a.shoes==20 ? 0xefdabb : a.shoes==21 ? 0xb62e36 : shade(c,.77f);
                block(rim,side*.07f,cuff-.23f,0,x*2+.27f,.54f,z*2+.28f);
            }

            if (shoes.style()==Outfit.S_BUCKLE || a.shoes==9 && style==null)
                block(shoes.style()==Outfit.S_BUCKLE ? 0xd1ad61 : shade(c,1.5f),0,y+.78f,-z-.38f,x*1.23f,.22f,.3f);
        }
        sew(side>0 ? Seg.R_LEG_LO : Seg.L_LEG_LO);
    }

    /** One unit panel for Gfx's swinging skirt. All the stitching moves with the same panel
     * as the cloth. Separate rigid trim used to look like a hoop when someone took a step. */
    static Meshes.Boxes panel(Apparel.Style style) {
        int cloth=style.rgb(), trim=shade(cloth,.7f);
        Meshes.Boxes boxes=new Meshes.Boxes();
        boxes.rgb(0,.02f,0,1,.96f,1,cloth);
        boxes.rgb(0,-.471f,0,1,.057f,1.08f,trim);
        boxes.rgb(0,-.43f,.51f,1,.025f,.06f,shade(cloth,1.21f));
        if (style.cut()==Cut.CRYSTAL_DRESS || style.graphic()==Apparel.Graphic.GLITTER) {
            for(int i=0; i<3; i++) boxes.rgb(-.25f+i*.25f,-.28f+(i%2)*.13f,.54f,.08f,.042f,.12f,style.accent());
        } else if (style.cut()==Cut.UTILITY_SKIRT) {
            boxes.rgb(0,.39f,.51f,1,.1f,.12f,style.trim());
            boxes.rgb(0,.39f,.6f,.13f,.2f,.13f,cloth);
        } else if (style.cut()==Cut.KNIT_DRESS || style.cut()==Cut.MAXI_SKIRT) {
            boxes.rgb(0,.01f,.51f,.06f,.9f,.07f,shade(cloth,.91f));
        }
        return boxes;
    }

    private void head() {
        var hat=a.apparel.at(HAT);
        if (a.hat!=0) {
            int c=hat==null ? 0x22232c : hat.rgb(), rim=hat==null ? 0x11131b : hat.trim();
            boolean sun=a.apparel.cut(HAT,Cut.SUN_HAT), bucket=a.apparel.cut(HAT,Cut.BUCKET);
            if (bucket || sun) {
                // A little shade for the ears, too. A Miami sun hat has to earn its keep.
                float width=sun ? 7.28f : 5.75f;
                for (int i=-3; i<=3; i++) {
                    float depth=width/3.5f;
                    float span=2*width*(float)Math.sqrt(1-i*i/13f);
                    block(c,0,6.99f,i*depth,span,.34f,depth);
                    block(shade(c,.74f),0,6.77f,i*depth,span+.08f,.13f,depth);
                }
                block(rim,0,7.46f,0,9.15f,.56f,9.15f);
            } else if (a.apparel.cut(HAT,Cut.SCARF)) {
                for (int s=-1; s<=1; s+=2) tape(c,0,6.22f,s*1.68f,4.68f,4.66f,1.06f,.64f);
            } else if (a.hat==Appearance.HAT_HELMET || a.hat==Appearance.HAT_HARD) {
                int band=a.hat==Appearance.HAT_HARD ? 0xf4be27 : 0x393b37;
                for(int s=-1; s<=1; s+=2) block(band,s*4.59f,6.66f,0,.42f,.52f,5.19f);
            } else {
                boolean service=a.hat==Appearance.HAT_POLICE || a.hat==Appearance.HAT_TOWN;
                block(rim,0,6.84f,-5.02f,6.58f,.36f,1.62f);
                block(shade(rim,.86f),0,6.75f,-6.06f,5.36f,.33f,.68f);
                if (service) {
                    block(0xc4ae72,0,7.71f,-4.58f,.97f,1.02f,.27f);
                    block(0x43424a,0,7.77f,-4.78f,.51f,.48f,.18f);
                } else if (!a.apparel.cut(HAT,Cut.VISOR)) block(c,0,8.58f,0,.74f,.27f,.74f);
            }
        }
        if(a.glasses>0) {
            var pair=a.apparel.at(EYES);
            int c=pair==null ? 0x20222c : pair.rgb();
            boolean narrow=a.apparel.cut(EYES,Cut.RECTANGLE), cat=a.apparel.cut(EYES,Cut.CAT_EYE);
            boolean round=a.apparel.cut(EYES,Cut.ROUND) || a.apparel.cut(EYES,Cut.NAVIGATOR);
            float w=round ? 2.16f : 2.78f, h=narrow ? 1.21f : 1.83f;
            for(int s=-1; s<=1; s+=2) {
                float x=s*1.79f;
                block(c,x,4.95f,-4.23f,w,.26f,.53f);
                block(c,x,4.95f-h,-4.23f,w,.22f,.5f);
                block(c,x+s*w/2,4.95f-h/2,-4.23f,.24f,h,.54f);
                if (cat) tape(c,x,4.95f,x+s*1.87f,5.37f,-4.21f,.31f,.47f);
                block(c,s*4.07f,4.37f,-1.88f,.26f,.26f,4.32f);
            }
            block(c,0,4.27f,-4.31f,1.19f,.23f,.46f);
        }
        var earrings=a.apparel.at(EARS);
        if (earrings!=null && a.mask!=Appearance.MASK_BALACLAVA)
            for (int s=-1; s<=1; s+=2) {
                block(earrings.rgb(),s*4.08f,2.14f,0,.4f,1.14f,.35f);
                block(0xfff4da,s*4.19f,1.57f,0,.65f,.54f,.53f);
            }
        if (a.mask==Appearance.MASK_BALACLAVA) {
            for (int i=0; i<2; i++) block(shade(a.maskRgb(),.78f),0,3+i*1.55f,-4.04f,6.35f,.25f,.3f);
        } else if (a.apparel.cut(MASK,Cut.GOALIE)) {
            block(0xd3cab2,0,3.2f,-4.28f,1.34f,2.34f,.78f);
            block(0xa9a499,0,.51f,-4.24f,4.24f,.66f,.62f);
        } else if (a.mask!=0) {
            for(int s=-1; s<=1; s+=2) {
                tape(shade(a.maskRgb(),.76f),0,2.93f,s*3.95f,2.38f,-4.08f,.39f,.36f);
                tape(a.maskRgb(),0,2.21f,s*3.58f,1.52f,-4.13f,.43f,.31f);
            }
            block(a.maskRgb(),0,1.94f,4.17f,.96f,.86f,.66f);
        }
        sew(Seg.HEAD);
    }
}
