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
            if (armor == null || armor.feet() == null) {
                if (bareFeet) unshod(side);
                else shoe(side);
            }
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

    // The atlas has a hard corner at the waist. Let the fabric bridge it according
    // to the cut. Leave the skin alone when a crop top ends above the waistband.
    private void drape(boolean shell, boolean cropped) {
        float ease = jacket ? .14f : top.loose();
        float bottom = cropped ? (a.top == 29 ? 2.8f : 3.8f) : 0;
        float fall = jacket ? .38f : Math.min(.65f, ease*2);
        float[] v = (shell ? model.outer : model.base)[Seg.TORSO.ordinal()];
        for (int i=0; i<v.length; i+=10) {
            float y = v[i+1];
            if (cropped && y < bottom) continue;
            float waist = clamp(1-Math.abs(y-5.5f)/1.5f);
            float hem = clamp((7-y)/6);
            float lift = waist*b.waist*(.24f+fall*.65f);
            v[i] *= 1 + lift/tx + hem*ease*.39f;
            v[i+2] *= 1 + lift*.46f/tz + hem*ease*.37f;
            // Tuck the side seams up a touch. Keep both ends of a joined
            // texel on the same curve, including the back and bottom faces.
            float edge=clamp(Math.abs(v[i])/tx);
            v[i+1] -= fall*hem*hem*(1-edge*edge*.68f);
        }
    }

    // Let the studio lights turn around the cloth. Pulling in the actual corners here
    // would leave pinholes where a long strip of colour meets two shorter ones.
    private static void turnCloth(float[] v,float x,float z,float low,float high,float strength) {
        for (int i=0; i<v.length; i+=10) {
            if (v[i+1]<low || v[i+1]>high || v[i+8]!=0) continue;
            float u=Math.clamp(v[i]/x,-1,1), w=Math.clamp(v[i+2]/z,-1,1);
            float nx=v[i+7]+strength*u*u*u*Math.abs(v[i+9]);
            float nz=v[i+9]+strength*w*w*w*Math.abs(v[i+7]);
            float k=1/(float)Math.sqrt(nx*nx+nz*nz);
            v[i+7]=nx*k;
            v[i+9]=nz*k;
        }
    }

    // The narrow torso has only twelve texels. Fit whole words to the flat chest
    // panel instead, without wrapping strokes onto the sides or across the waist.
    private static final java.util.Map<Character,int[]> TYPE = java.util.Map.ofEntries(
            java.util.Map.entry('A',new int[]{2,5,7,5,5}), java.util.Map.entry('C',new int[]{7,4,4,4,7}),
            java.util.Map.entry('D',new int[]{6,5,5,5,6}), java.util.Map.entry('F',new int[]{7,4,6,4,4}),
            java.util.Map.entry('G',new int[]{7,4,5,5,7}), java.util.Map.entry('I',new int[]{7,2,2,2,7}),
            java.util.Map.entry('L',new int[]{4,4,4,4,7}), java.util.Map.entry('P',new int[]{6,5,6,4,4}),
            java.util.Map.entry('R',new int[]{6,5,6,5,5}), java.util.Map.entry('S',new int[]{7,4,7,1,7}),
            java.util.Map.entry('T',new int[]{7,2,2,2,2}), java.util.Map.entry('V',new int[]{5,5,5,5,2}),
            java.util.Map.entry('W',new int[]{17,17,21,21,10}), java.util.Map.entry('Y',new int[]{5,5,2,2,2}));

    private void lettering(String word, float width, float y, float z, int ink, int accent) {
        int cells=word.length()*4-1+(word.contains("W") ? 2 : 0);
        float dx=Math.signum(z)*width/cells, dy=Math.min(Math.abs(dx)*1.2f, b.bust>0 && z<0 ? (accent==0 ? .29f : .24f) : .48f);
        float left=-cells*dx/2;
        for(int i=0;i<word.length();i++) {
            char ch=word.charAt(i);
            int[] rows=TYPE.get(ch);
            int n=ch=='W' ? 5 : 3;
            for(int j=0;j<5;j++) {
                for(int k=0;k<n;) {
                    if((rows[j] & (1<<(n-1-k)))==0) { k++; continue; }
                    int start=k++;
                    while(k<n && (rows[j] & (1<<(n-1-k)))!=0) k++;
                    float x=left+start*dx, top=y+(2.5f-j)*dy;
                    q.quad(new float[]{x,top,z},new float[]{left+k*dx,top,z},new float[]{x,top-dy,z},
                            ink,0,0,Math.signum(z));
                }
            }
            left+=(n+1)*dx;
        }
        if(accent!=0) {
            float edge=width*.42f, line=y-3.3f*dy;
            q.quad(new float[]{-edge,line,z},new float[]{edge,line,z},new float[]{-edge,line-dy*.68f,z},
                    accent,0,0,Math.signum(z));
        }
    }

    private void bodice() {
        int c = jacket || vest ? a.outerRgb() : a.topRgb();
        int light = shade(c, 1.23f), shadow = shade(c, .67f);
        boolean hood = !jacket && top.detail()==Outfit.T_HOOD, leather = top.detail()==Outfit.T_LEATHER;
        boolean shell = jacket || vest || top.loose()>0 && top.layer()!=Outfit.LAYER_UNDERSHIRT;
        boolean collar = top.neck()==Outfit.NECK_COLLAR || jacket;
        boolean cropped = !jacket && (a.top==29 || a.apparel.cut(BASE, Cut.CROP_TANK) || a.apparel.cut(BASE, Cut.BUSTIER));
        boolean waistcoat = top.layer()==Outfit.LAYER_UNDERSHIRT && top.detail()==Outfit.T_BUTTONS;
        boolean coat = top.layer()==Outfit.LAYER_OPEN_FRONT;
        float puff = shell ? .25f : 0, z = -tz-puff;
        if (vest && a.outerColor==12) {
            for (int s=-1; s<=1; s+=2) {
                block(0xeee9c3,s*tx*.58f,3.1f,z-.13f-b.hips*.3f,tx*.62f,.72f,.44f);
                block(0xeee9c3,s*tx*.57f,8.2f,tz+.36f,.66f,7.53f,.27f);
            }
        } else if (vest) {
            // Leave the unit lettering above the ammunition pouches.
            int webbing = a.outerColor==23 ? 0x28323f : shade(c,.76f);
            for (int i=-1; i<=1; i++) {
                block(webbing, i*1.62f, 3.25f, z-.21f, 1.44f, 2.2f, .78f);
                block(shade(webbing,1.25f), i*1.62f, 4.15f, z-.49f, 1.47f, .56f, .38f);
                block(shade(webbing,.59f), i*1.62f, 3.73f, z-.66f, .48f, .56f, .18f);
            }
            boolean swat=a.outerColor==23;
            for (int s=-1; s<=1; s+=2)
                block(webbing, s*tx*(swat ? .83f : .65f), 9.4f, tz+.26f, .76f, 5.2f, .4f);
            if(swat) {
                lettering("SWAT", (tx+puff-(b.bust>0 ? .55f : 0))*1.76f, 8.67f, z-b.bust-.035f, 0xf2f3eb, 0);
                lettering("SWAT", tx*1.31f, 8.46f, -z+.035f, 0xe6e6e0, 0);
            }
        } else if (!bareTop || jacket) {
            drape(shell,cropped);
            turnCloth((shell ? model.outer : model.base)[Seg.TORSO.ordinal()],tx+puff,tz+puff,
                    cropped ? 4 : 0,12.3f,jacket ? .38f : .62f);
            var style=a.apparel.at(BASE);
            if(!jacket && top.detail()==Outfit.T_POLICE)
                lettering(Appearance.department(a.topColor), tx*1.55f, 8.85f, -z+.035f, 0xf3f2dc, 0);
            if(!jacket && style!=null) {
                String word=switch(style.graphic()) {
                    case CITY -> "CITY";
                    case FLYY -> "FLYY";
                    case SWAGGYS -> "SWAG";
                    default -> "";
                };
                if(!word.isEmpty()) {
                    float panel=tx+puff-(b.bust>0 ? .55f : 0);
                    lettering(word,panel*1.79f,b.bust>0 ? 8.80f : 7.97f,z-b.bust-.035f,style.trim(),style.accent());
                }
            }
            if (!jacket && top.neck()==Outfit.NECK_V) {
                int binding = style==null ? shadow : style.trim();
                for (int s : new int[]{-1,1})
                    tape(binding,1.66f*s,11.92f,0,9.75f,z-.07f-b.bust*.53f,.21f,.2f+b.bust);
            }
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
            if (collar && !waistcoat && (jacket || top.detail()!=Outfit.T_POLICE)) {
                // A pressed yoke and a little give between the shoulders, like a
                // linen shirt you'd wear out to dinner on Calle Ocho.
                for (int s : new int[]{-1,1}) {
                    tape(shade(c,.74f),s*(tx-.09f),9.86f,0,9.11f,-z,.19f,.22f);
                    tape(shade(c,1.13f),s*(tx-.09f),10,0,9.25f,-z-.02f,.12f,.24f);
                }
                if (!jacket && top.detail()==Outfit.T_BUTTONS) {
                    boolean camp=a.apparel.cut(BASE,Cut.CAMP);
                    for (int s : new int[]{-1,1}) {
                        tape(shade(c,.8f),s*.31f,9.09f,s*.51f,7.31f,-z,.15f,.18f);
                        if (camp) {
                            tape(light,s*2.09f,10.19f,s*.33f,8.99f,z-.16f-b.bust,.49f,.35f);
                            tape(shadow,s*2.05f,9.92f,s*.32f,8.76f,z-.13f-b.bust,.12f,.32f);
                        }
                    }
                    if (camp) {
                        float front=z-b.hips*.30f-.12f;
                        block(shade(c,.89f),0,4.55f,front,.57f,8.48f,.28f);
                        block(light,.26f,4.55f,front-.15f,.08f,8.48f,.08f);
                        for(int j=0;j<4;j++) block(0xf8ebc2,0,1.66f+j*2.05f,front-.21f,.26f,.26f,.18f);
                    }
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
                        float pocketZ=z-b.hips*.3f-.19f;
                        tape(shadow,s*tx*.37f,3.18f,s*tx*.86f,3.48f,pocketZ,.38f,.41f);
                        tape(light,s*tx*.37f,3.28f,s*tx*.86f,3.58f,pocketZ-.21f,.1f,.09f);
                    }
                }
                if (jacket) {
                    // A shallow welt lets the folded square sit down inside the breast pocket.
                    float welt=z-b.bust-.15f;
                    tape(0xf4ead4,-tx*.82f,8.81f,-tx*.44f,8.58f,welt,.35f,.23f);
                    tape(shadow,-tx*.86f,8.41f,-tx*.39f,8.27f,welt-.12f,.35f,.25f);
                    tape(light,-tx*.86f,8.55f,-tx*.39f,8.41f,welt-.25f,.09f,.09f);
                    for (int i=0; i<2; i++) block(shadow,0,5.22f-i*1.4f,z,.31f,.31f,.43f);
                }
            }
            if (hood) {
                for (int s=-1; s<=1; s+=2) {
                    // Miami hoodies spend most of their lives in the A/C. Give the pocket a real opening.
                    float opening=z-b.hips*.3f-.17f;
                    tape(shadow,s*tx*.38f,4.25f,s*tx*.68f,2.45f,opening,.32f,.28f);
                    tape(light,s*tx*.4f,4.35f,s*tx*.7f,2.55f,opening-.1f,.15f,.18f);
                    tape(shadow,s*1.31f,11.5f,s*1.09f,7.92f,z-b.bust*.5f,.27f,.26f+b.bust);
                    tape(0xeee7d8,s*1.31f,11.5f,s*1.09f,7.92f,z-b.bust-.15f,.14f,.15f);
                    block(0xba9860,s*1.09f,7.8f,z-b.bust-.16f,.2f,.43f,.21f);
                }
            }
            if (!jacket && (top.detail()==Outfit.T_POLICE || top.detail()==Outfit.T_TACTICAL)) {
                for(int s=-1; s<=1; s+=2)
                    block(shadow,s*tx*.59f,7.99f,z-b.bust,tx*.56f,.43f,.45f);
                block(0x29292d,0,.73f,0,2*(tx+b.hips*.45f+.14f),.94f,2*(tz+b.hips*.3f+.14f));
                block(0xaa9b77,0,.73f,-tz-b.hips*.3f-.17f,1.25f,.62f,.22f);
            } else if (!jacket && (cropped || top.detail()==Outfit.T_TEE || top.detail()==Outfit.T_POLO || hood || leather)) {
                float y=cropped ? (a.top==29 ? 2.8f : 3.8f) : .44f;
                float width=(tx+b.hips*.45f+puff)*(1+(shell ? top.loose()*.43f : 0));
                float depth=tz+b.hips*.3f+puff;
                float rib=hood ? .89f : .32f;
                block(shade(c,.83f),0,y,0,2*width+.16f,rib,2*depth+.28f);
                block(shade(c,.97f),0,y+rib*.4f,0,2*width+.19f,.1f,2*depth+.31f);
            }
        }
        var bodyChain=a.apparel.at(TORSO);
        if (bodyChain!=null && !vest) {
            float front=z-b.hips*.3f-.29f;
            for(int s : new int[]{-1,1}) {
                tape(bodyChain.rgb(),s*tx,4,0,2.46f,front,.13f,.13f);
                block(bodyChain.accent(),s*tx*.49f,3.2f,front-.08f,.24f,.28f,.17f);
            }
            block(bodyChain.trim(),0,2.25f,front,.32f,.54f,.25f);
        }
        if (a.neck>0 && !vest) {
            var chain=a.apparel.at(NECK);
            int gold=chain==null ? 0xe5b742 : chain.rgb();
            float depth=z-b.bust-.32f;
            float gauge=chain!=null && chain.cut()==Cut.CUBAN ? .35f : .18f;
            for(int s=-1; s<=1; s+=2) {
                // A necklace settles into a curve. Pick up just one side of each
                // link in the light so the Cuban and the thin curb read differently.
                float prevX=0, prevY=8.84f;
                for (int i=1;i<=7;i++) {
                    float t=i/7f;
                    float x=s*2.25f*t, y=8.84f+3.16f*t*t;
                    tape(shade(gold,(i&1)==0 ? .83f : 1.08f),prevX,prevY,x,y,depth,gauge,.21f);
                    block(shade(gold,1.36f),x,y,depth-.12f,gauge*.78f,.12f,.095f);
                    prevX=x;
                    prevY=y;
                }
            }
            if(chain!=null && chain.cut()==Cut.DIAMOND_CHAIN) {
                block(gold,0,8.52f,depth-.12f,.63f,.79f,.32f);
                block(chain.accent(),0,8.52f,depth-.3f,.4f,.52f,.11f);
            }
        }
        sew(Seg.TORSO);
    }

    private void sleeve(int side) {
        boolean bareArm = bareTop || side<0 && top.neck()==Outfit.NECK_ONE_SHOULDER;
        int length = jacket ? 19 : bareArm ? 0
                : top.layer()==Outfit.LAYER_OVER_TUNIC ? 20 : switch (top.sleeve()) {
            case Outfit.SLEEVE_SHORT -> 8;
            case Outfit.SLEEVE_ELBOW -> 13;
            case Outfit.SLEEVE_LONG -> 20;
            default -> 0;
        };
        float x=b.arm[0]*b.limb/2, z=b.arm[2]*b.limb/2;
        Seg upper=side>0 ? Seg.R_ARM_UP : Seg.L_ARM_UP, lower=side>0 ? Seg.R_ARM_LO : Seg.L_ARM_LO;
        int c=jacket ? a.outerRgb() : a.topRgb();
        if (length>0) {
            float extra=jacket || top.loose()>0 ? .32f : .08f;
            if(length>13) {
                // Cloth bridges the elbow. The metal joint underneath has a deep
                // recess for its plates, which made a bare black stripe on velour.
                boolean loose=jacket || top.loose()>0;
                for (Seg seg : new Seg[]{upper, lower}) {
                    float[] v=(loose ? model.outer : model.base)[seg.ordinal()];
                    for (int i=0; i<v.length; i+=10) {
                        float elbow=seg==upper ? v[i+1]-Body.ARM_CUT : .5f-v[i+1];
                        float roll=clamp(1-Math.abs(elbow-1.5f)/.7f);
                        float scale=1+clamp(1-elbow/1.3f)*(seg==upper ? .12f : .19f)+roll*(loose ? .055f : .022f);
                        v[i]*=scale;
                        v[i+2]*=scale;
                    }
                }
            }
            float[][] cloth=jacket || top.loose()>0 ? model.outer : model.base;
            float seam=Body.ARM_TOP-length*.5f;
            turnCloth(cloth[upper.ordinal()],x,z,seam,Body.ARM_TOP+.25f,.74f);
            if (length>12) turnCloth(cloth[lower.ordinal()],x,z,seam-Body.ARM_CUT,.5f,.74f);
            float h=length>14 ? .63f : .31f;
            int cuff = jacket ? shade(c,.9f) : top.layer()==Outfit.LAYER_OVER_TUNIC ? shade(c,1.26f) : switch (a.top) {
                case 24 -> 0x242439;
                case 25, 28 -> 0xf7f1e1;
                default -> shade(c,.81f);
            };
            float y=Body.ARM_TOP-length*.5f+h*.5f;
            block(cuff,0,length>12 ? y-Body.ARM_CUT : y,0,2*(x+extra),h,2*(z+extra));
            if (length>=19) {
                block(shade(cuff,1.17f),0,y-Body.ARM_CUT+h*.42f,0,2*(x+extra)+.06f,.12f,2*(z+extra)+.06f);
                if (jacket || top.detail()==Outfit.T_BUTTONS)
                    block(jacket ? 0x997955 : 0xe4ded1,side*(x+extra),y-Body.ARM_CUT,0,.17f,.25f,.25f);
            }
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
                block(band.cut()==Cut.DIGITAL ? 0x9fb992 : 0x171920,-x-.38f,-3.18f,0,.13f,.88f,.93f);
                if (band.cut()==Cut.DIGITAL) {
                    for (int j : new int[]{-1,1}) block(0x252833,-x-.46f,-3.18f,j*.21f,.06f,.27f,.18f);
                } else {
                    block(0xf6d389,-x-.46f,-3.08f,0,.06f,.37f,.09f);
                    block(0xf6d389,-x-.46f,-3.2f,.12f,.06f,.09f,.29f);
                }
                if (band.graphic()==Apparel.Graphic.SCUFF) {
                    block(0x8b8374,-x-.34f,-2.68f,-.41f,.08f,.13f,.32f);
                    block(0x827970,-x-.21f,-3.72f,.23f,.14f,.13f,.21f);
                }
            } else {
                if (band.graphic()==Apparel.Graphic.BRAID) {
                    for (int j=-2;j<=2;j++)
                        tape(band.accent(),j*.58f-.21f,-3.38f,j*.58f+.21f,-2.98f,-z-.12f,.14f,.17f);
                }
                for (int j : new int[]{-1,1}) block(band.trim(),0,-3.18f+j*.32f,0,2*x+.29f,.14f,2*z+.29f);
                if (band.cut()==Cut.CHARM) block(band.accent(),x+.19f,-3.51f,0,.34f,.68f,.49f);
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
            block(socks.trim(),0,-3.02f,0,x*2,.18f,z*2);
            for(int rib=-2;rib<=2;rib++) block(shade(socks.rgb(),.86f),rib*x*.34f,-2.68f,-z,.12f,.31f,.12f);
            sew(shin);
        }
        float skirt=Outfit.skirtLength(a);
        if (skirt>0) {
            // The swinging panels can separate over a bent leg. A short lining on each
            // thigh keeps the cloth continuous where the lap meets the waistband.
            float lining=Math.min(Body.THIGH,skirt-.86f);
            if (lining>0) {
                block(shade(Outfit.skirtRgb(a),.91f),0,-lining*.5f,0,2*x+.08f,lining,2*z+.08f);
                sew(thigh);
            }
            return;
        }
        if (bareLegs) return;
        boolean cargo=legs.detail()==Outfit.D_CARGO || a.apparel.cut(LEGS,Cut.CARGOS)
                || a.apparel.cut(LEGS,Cut.CARGO_SHORTS) || a.apparel.cut(LEGS,Cut.HIGH_CARGOS);
        boolean flare=a.bottom==23 || a.apparel.cut(LEGS,Cut.FLARES);
        boolean baggy=legs.loose()>.22f || a.apparel.cut(LEGS,Cut.RELAXED);
        boolean elastic=legs.detail()==Outfit.D_DRAWSTRING;
        int c=a.bottomRgb();
        float puff=legs.loose()>0 ? .25f : 0;
        float hem=-Body.SHIN+shoes.hemRows(bareFeet)*.5f;
        // All the extra width belongs on the outside. Moving the inseams would join both legs.
        for (Seg seg : new Seg[]{thigh, shin}) {
            float[] v=model.outer[seg.ordinal()];
            for (int i=0; i<v.length; i+=10) {
                float low=seg==shin ? clamp(-v[i+1]/4) : 0;
                float knee=clamp(1-Math.abs(seg==shin ? v[i+1]-.5f : v[i+1]+Body.THIGH)/1.5f);
                float ease=(baggy ? .19f : 0)+(flare ? .48f*low : elastic ? -.105f : .04f)*low;
                ease+=knee*(seg==shin ? .17f : .09f);
                float breakFold=clamp(1-Math.abs(v[i+1]-hem-1.1f)/.62f);
                if (seg==shin && !flare && legs.kind()==Outfit.L_TROUSERS) ease+=breakFold*.065f;
                if (side*v[i]>0) v[i]*=1+ease;
                else v[i]*=.93f;
                v[i+2]*=1+ease*.6f;
            }
        }
        float[][] fabric=puff>0 ? model.outer : model.base;
        turnCloth(fabric[thigh.ordinal()],x+puff,z+puff,-Body.THIGH,.25f,.65f);
        if (legs.kind()==Outfit.L_TROUSERS || legs.kind()==Outfit.L_CROPPED) {
            float end=legs.kind()==Outfit.L_CROPPED ? Math.max(-3.5f,hem) : hem;
            turnCloth(fabric[shin.ordinal()],x+puff,z+puff,end,.5f,.64f);
        }
        if (legs.kind()==Outfit.L_TROUSERS || legs.kind()==Outfit.L_SHORTS) {
            float front=-z-puff-.06f;
            tape(shade(c,.63f),side*x*.89f,-.6f,side*x*.42f,-1.96f,front,.16f,.16f);
            tape(shade(c,1.17f),side*x*.94f,-.7f,side*x*.47f,-2.06f,front-.08f,.08f,.09f);
        }
        if (cargo) {
            float outside=side*(x+puff+(baggy ? .38f : 0));
            block(shade(c,.8f),outside,-3.94f,0,.83f,2.57f,2.83f);
            block(shade(c,1.16f),outside+side*.21f,-3.04f,0,.74f,.76f,3);
            block(shade(c,.5f),outside+side*.59f,-3.12f,0,.18f,.26f,.36f);
        } else if (legs.kind()==Outfit.L_TROUSERS && !elastic) {
            block(shade(c,.78f),side*.23f,-1.54f,z+puff,1.35f*x,1.56f,.29f);
            if (legs.detail()==Outfit.D_SEAMS) {
                for (int j : new int[]{-1,1})
                    tape(shade(c,1.28f),side*.23f+j*x*.58f,-1.63f,side*.23f,-2.09f,z+puff+.16f,.1f,.1f);
                block(0xbf8654,side*x*.65f,-1.15f,z+puff+.19f,.17f,.17f,.15f);
            }
            block(shade(c,1.14f),side*.23f,-.92f,z+puff+.13f,1.39f*x,.22f,.18f);
        }
        sew(thigh);
        if (legs.kind()==Outfit.L_CROPPED || legs.kind()==Outfit.L_SHORTS || elastic) {
            float bottom=legs.kind()==Outfit.L_CROPPED ? Math.max(-3.5f,hem)
                    : legs.kind()==Outfit.L_SHORTS ? Math.max(-.5f,hem) : hem;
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

    /** One section of the last. Both widths are half widths. A shared edge
     * lets the toe narrow without a row of square steps across the vamp. */
    private void toeSection(int color, float y, float height, float rear, float tip, float w0, float w1) {
        int start=q.n;
        block(color,0,y+height*.5f,(rear+tip)*.5f,2*w0,height,rear-tip);
        float slope=(w0-w1)/(rear-tip);
        float unit=1/(float)Math.sqrt(1+slope*slope);
        for (int i=start;i<q.n;i+=10) {
            if (q.v[i+2] < (rear+tip)*.5f) q.v[i]=Math.copySign(w1,q.v[i]);
            if (q.v[i+7]!=0) {
                q.v[i+7]*=unit;
                q.v[i+9]=-slope*unit;
            }
        }
    }

    private int footColor() {
        var socks=a.apparel.at(SOCKS);
        return socks==null ? a.skinRgb() : socks.rgb();
    }

    private void unshod(int side) {
        // The leg atlas stops at the ankle. Continue the instep and ball to the
        // ground on the same segment as the shin, even when only socks are worn.
        float x=(2*b.limb-.13f)*.87f, front=-2*b.limb*.92f;
        int c=footColor();
        toeSection(c,-Body.SHIN,.72f,front+.12f,front-.68f,x,x*.94f);
        toeSection(shade(c,.95f),-Body.SHIN,.54f,front-.68f,front-1.08f,x*.94f,x*.78f);
        sew(side>0 ? Seg.R_LEG_LO : Seg.L_LEG_LO);
    }

    private void shoe(int side) {
        var style=a.apparel.at(SHOES);
        int c=a.shoesRgb();
        boolean heel=a.apparel.cut(SHOES,Cut.STILETTO) || a.apparel.cut(SHOES,Cut.PUMP);
        boolean dress=shoes.style()==Outfit.S_POINTED || shoes.style()==Outfit.S_BUCKLE;
        boolean sandal=shoes.sandal(), boot=shoes.rows()>=7, platform=a.apparel.cut(SHOES,Cut.PLATFORM);
        boolean lace=shoes.style()==Outfit.S_LACES;
        int sole=heel || sandal ? shade(c,.63f) : switch (a.shoes) {
            case 23 -> 0xdbb681;
            case 8,21,22,24 -> 0xe4e0d8;
            case 25 -> 0xb9b09c;
            default -> shade(c,.46f);
        };
        float x=(2*b.limb-.13f)*.91f, z=2*b.limb*.93f;
        float soleH=platform ? .79f : dress || sandal ? .24f : boot ? .48f : .37f;
        float base=-Body.SHIN, toe=-z-(dress ? 1.56f : 1.33f);
        // A separate welt keeps the sole continuous around the heel. Its bottom is exactly on the rig floor.
        float[] foot=model.base[(side>0 ? Seg.R_LEG_LO : Seg.L_LEG_LO).ordinal()];
        if (!heel) {
            // On a stride the full underside faces the camera. The atlas and the
            // new rubber tread used to share a plane, giving the shoes a noisy grey sole.
            for (int i=0;i<foot.length;i+=10) if (foot[i+1]<=base+.001f)
                foot[i+1]=base+Math.min(.17f,soleH*.65f);
        }
        if (heel) {
            // Lift the back of the foot, keeping the ball on the pavement. A heel drawn over
            // a flat shoe disappears into the leg as soon as you turn the model sideways.
            for(int i=0; i<foot.length; i+=10) {
                float rise=clamp((foot[i+2]+z)/(2*z))*clamp((base+2-foot[i+1])/2);
                foot[i+1]+=rise*1.4f+clamp((base+.5f-foot[i+1])*2)*.14f;
            }
            block(c,0,base+.78f,z-.28f,a.apparel.cut(SHOES,Cut.PUMP) ? .87f : .33f,1.56f,.42f);
            block(sole,0,base+.11f,z-.28f,.49f,.22f,.53f);
            block(c,0,base+1.59f,z-.27f,x*1.83f,.31f,.84f);
            block(c,0,base+2.1f,0,x*2+.19f,.22f,z*2+.24f);
        } else {
            float groove=sandal || dress ? 0 : .055f;
            block(sole,0,base+(soleH+groove)/2,.08f,2*x+.22f,soleH-groove,2*z+.08f);
        }
        if (!heel && !sandal && !dress) {
            for (int j=0;j<4;j++)
                block(shade(sole,.68f),0,base+.04f,(j-1.5f)*z*.42f,x*1.66f,.08f,z*.18f);
        }
        float tipWidth=x*(dress ? .49f : boot ? .81f : .71f);
        float ballWidth=x*(dress ? .84f : .98f);
        float ball=toe+.58f;
        toeSection(sole,base,soleH,-z+.22f,ball,x+.09f,ballWidth);
        toeSection(sole,base,soleH,ball,toe,ballWidth,tipWidth);
        int stitch=shade(sole,1.22f);
        toeSection(stitch,base+soleH-.11f,.11f,ball,toe-.03f,ballWidth+.025f,tipWidth+.025f);
        float y=base+soleH;
        if (!heel) {
            // A heel counter and a narrow welt carry the toe colour around the back.
            block(stitch,0,y-.09f,.08f,2*x+.26f,.14f,2*z+.13f);
            if (!sandal) {
                int tab=style!=null && lace ? style.trim() : shade(c,1.25f);
                block(shade(c,.82f),0,y+.45f,z,x*1.72f,.87f,.27f);
                block(tab,0,y+.64f,z+.16f,x*.72f,.54f,.13f);
            }
        }
        if (sandal) {
            // We all know the real Miami dress code. At least give the slides a footbed.
            toeSection(shade(c,.74f),y,.1f,-z+.16f,toe+.05f,x*.91f,tipWidth);
            toeSection(footColor(),y+.1f,.42f,-z+.16f,toe+.14f,x*.86f,tipWidth*.9f);
            block(c,0,y+.51f,-z-.41f,x*1.83f,.31f,.48f);
            if (shoes.style()==Outfit.S_SANDAL_CROSS) block(c,0,y+.51f,-z-.97f,x*1.68f,.25f,.23f);
        } else {
            int cap=a.shoes==24 ? 0xf4ebdd : shade(c,1.09f);
            toeSection(c,y,.68f,-z+.13f,ball,x*.95f,ballWidth-.09f);
            if (lace) {
                for(int s : new int[]{-1,1})
                    tape(shade(c,1.23f),s*x*.54f,y+1.39f,s*x*.84f,y+.52f,-z-.29f,.27f,.48f);
            }
            toeSection(cap,y,.5f,ball,toe+.03f,ballWidth-.09f,tipWidth-.06f);
            if (dress && !heel) toeSection(shade(c,.79f),y+.49f,.08f,ball,ball-.14f,ballWidth-.11f,ballWidth-.21f);
            if(lace) {
                block(shade(c,.74f),0,y+.84f,-z-.09f,x,.68f,.74f);
                int cord=style!=null ? style.trim() : boot ? shade(c,1.85f) : 0xe2dfd4;
                for(int i=0;i<3;i++) {
                    int s=(i%2==0 ? side : -side);
                    tape(cord,s*x*.54f,y+.7f+i*.23f,-s*x*.54f,y+.92f+i*.23f,-z-.54f+i*.14f,.125f,.21f);
                }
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

            if (a.apparel.cut(SHOES,Cut.BROGUE)) {
                for (int s : new int[]{-1,1}) for(int j=0;j<4;j++)
                    block(shade(c,.46f),s*(.1f+.23f*j),y+.53f,ball-.38f+.11f*j,.1f,.12f,.11f);
            }
            if (shoes.style()==Outfit.S_BUCKLE) {
                for(int end : new int[]{-1,1})
                    block(0xc79748,end*x*.6f,y+.78f,-z-.39f,.23f,.52f,.27f);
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
        // Catch light along one edge of the inverted pleat, then recess its other edge.
        if (style.cut()!=Cut.PENCIL_SKIRT && style.cut()!=Cut.SLIP) {
            boxes.rgb(-.41f,.036f,.508f,.043f,.9f,.076f,shade(cloth,.83f));
            boxes.rgb(-.375f,.036f,.52f,.023f,.9f,.053f,shade(cloth,1.12f));
        }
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
                    float dip=(sun ? .025f : .05f)*i*i;
                    block(c,0,6.99f-dip,i*depth,span,.34f,depth);
                    block(shade(c,.74f),0,6.77f-dip,i*depth,span+.08f,.13f,depth);
                }
                block(rim,0,7.46f,0,9.15f,.56f,9.15f);
                block(shade(rim,1.24f),0,7.74f,0,9.19f,.11f,9.19f);
                if (hat.graphic()==Apparel.Graphic.WOVEN) {
                    for (int i=-4;i<=4;i++) block(shade(c,1.16f),i*.88f,8.06f,-4.52f,.5f,.22f,.09f);
                }
            } else if (a.apparel.cut(HAT,Cut.SCARF)) {
                block(rim,0,6.33f,4.57f,1.28f,.95f,.88f);
                for (int s=-1; s<=1; s+=2) tape(c,0,6.22f,s*1.68f,4.68f,4.66f,1.06f,.64f);
            } else if (a.hat==Appearance.HAT_HELMET || a.hat==Appearance.HAT_HARD) {
                int band=a.hat==Appearance.HAT_HARD ? 0xf4be27 : 0x393b37;
                for(int s=-1; s<=1; s+=2) {
                    block(band,s*4.59f,6.66f,0,.42f,.52f,5.19f);
                    block(shade(band,1.21f),s*1.76f,8.54f,0,.49f,.51f,7.52f);
                }
            } else {
                boolean service=a.hat==Appearance.HAT_POLICE || a.hat==Appearance.HAT_TOWN;
                toeSection(rim,6.66f,.36f,-4.21f,-5.83f,3.48f,3.18f);
                toeSection(shade(rim,.86f),6.59f,.33f,-5.83f,-6.4f,3.18f,2.51f);
                if (service) {
                    block(0xc4ae72,0,7.71f,-4.58f,.97f,1.02f,.27f);
                    block(0x43424a,0,7.77f,-4.78f,.51f,.48f,.18f);
                } else if (!a.apparel.cut(HAT,Cut.VISOR)) {
                    block(c,0,8.58f,0,.74f,.27f,.74f);
                    block(shade(c,.73f),0,7.72f,4.53f,3.28f,.67f,.22f);
                    block(rim,0,7.48f,4.66f,3.28f,.26f,.14f);
                    if (hat!=null && hat.cut()==Cut.CAP && hat.graphic()!=Apparel.Graphic.NONE) {
                        int ink=hat.accent();
                        switch(hat.graphic()) {
                            case TROPICA -> {
                                block(rim,0,7.94f,-4.61f,1.09f,.7f,.23f);
                                block(ink,0,7.65f,-4.76f,1.84f,.19f,.12f);
                            }
                            case COLLEGE -> {
                                for(int j:new int[]{-1,1}) block(ink,0,7.99f+j*.38f,-4.65f,1.03f,.21f,.16f);
                                block(ink,-.43f,7.99f,-4.65f,.23f,.71f,.15f);
                            }
                            case GENTRIFRIED -> block(ink,2.72f,7.72f,-4.57f,.62f,.28f,.17f);
                            default -> {
                                for(int j:new int[]{-1,1}) tape(ink,j*.75f,7.67f,0,8.21f,-4.65f,.25f,.21f);
                            }
                        }
                    }
                }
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
                if (round) {
                    for (int i=0;i<8;i++) {
                        double start=(i+.5)*Math.PI/4, end=start+Math.PI/4;
                        tape(c,x+w*.52f*(float)Math.cos(start),4.04f+h*.53f*(float)Math.sin(start),
                               x+w*.52f*(float)Math.cos(end),4.04f+h*.53f*(float)Math.sin(end),-4.24f,.24f,.5f);
                    }
                } else {
                    block(c,x,4.95f,-4.23f,w,.26f,.53f);
                    block(c,x,4.95f-h,-4.23f,w,.22f,.5f);
                    for (int edge : new int[]{-1,1}) block(c,x+edge*w/2,4.95f-h/2,-4.23f,.24f,h,.54f);
                }
                if (!round) {
                    int glint=pair==null ? 0x646674 : shade(pair.trim(),.74f);
                    tape(glint,x-.93f,4.95f-h*.51f,x-.48f,4.76f,-4.52f,.11f,.08f);
                }
                block(pair==null ? 0x767379 : pair.accent(),s*3.25f,4.71f,-4.46f,.22f,.19f,.13f);
                if (cat) tape(c,x,4.95f,x+s*1.87f,5.37f,-4.21f,.31f,.47f);
                block(c,s*4.07f,4.37f,-1.88f,.26f,.26f,4.32f);
            }
            block(c,0,4.27f,-4.31f,1.19f,.23f,.46f);
        }
        var earrings=a.apparel.at(EARS);
        if (earrings!=null && a.mask!=Appearance.MASK_BALACLAVA)
            for (int s=-1; s<=1; s+=2) {
                block(earrings.rgb(),s*4.08f,2.14f,0,.4f,1.14f,.35f);
                block(earrings.trim(),s*4.19f,1.57f,0,.65f,.64f,.53f);
                tape(0xfff4da,s*4.19f,1.91f,s*4.48f,1.58f,-.29f,.22f,.14f);
                tape(0xd8e8ff,s*4.48f,1.58f,s*4.19f,1.21f,-.29f,.22f,.14f);
            }
        if (a.mask==Appearance.MASK_BALACLAVA) {
            for (int i=0; i<2; i++) block(shade(a.maskRgb(),.78f),0,3+i*1.55f,-4.04f,6.35f,.25f,.3f);
            for (int s : new int[]{-1,1}) block(shade(a.maskRgb(),.78f),s*3.15f,3.77f,-4.04f,.25f,1.55f,.3f);
        } else if (a.apparel.cut(MASK,Cut.GOALIE)) {
            for (int s : new int[]{-1,1}) for (int j=0; j<3; j++)
                block(0x322f2d,s*(1.19f+j*.56f),1.55f+j*.28f,-4.34f,.28f,.31f,.27f);
            block(0xd3cab2,0,3.2f,-4.28f,1.34f,2.34f,.78f);
            block(0xa9a499,0,.51f,-4.24f,4.24f,.66f,.62f);
        } else if (a.mask!=0) {
            for(int s=-1; s<=1; s+=2) {
                tape(shade(a.maskRgb(),.76f),0,2.93f,s*3.95f,2.38f,-4.08f,.39f,.36f);
                tape(a.maskRgb(),0,2.21f,s*3.58f,1.52f,-4.13f,.43f,.31f);
            }
            block(a.maskRgb(),0,1.94f,4.17f,.96f,.86f,.66f);
            for (int s : new int[]{-1,1}) tape(shade(a.maskRgb(),.82f),0,1.81f,s*1.39f,.71f,4.26f,.53f,.42f);
        }
        sew(Seg.HEAD);
    }
}
