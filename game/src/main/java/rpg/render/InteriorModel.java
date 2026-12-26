package rpg.render;

import rpg.objects.Furniture.Kind;
import static rpg.render.Furnishings.*;

/** Single-bay modules. Local front is -Z, origin at the centre of the floor cell. */
public enum InteriorModel {
    FRIDGE(2), RANGE, SINK, DISHWASHER, PANTRY(2),
    WASHER, DRYER, VANITY, LINEN(2), HAMPER,
    FILES, PRINTER, WORKSTATION(2), BOOKS(2), LOCKER(2),
    TV(2), SPEAKER, RECORDS, CONSOLE, COFFEE_TABLE,
    OTTOMAN(Kind.STOOL), LOUNGE(Kind.ARMCHAIR), DINING_CHAIR(Kind.CHAIR), BAR_STOOL(Kind.STOOL), FOOTSTOOL(Kind.STOOL);

    public final int height;
    public final Kind kind;
    InteriorModel() { this(1); }
    InteriorModel(int h) { height=h; kind=Kind.DRESSER; }
    InteriorModel(Kind k) { height=1; kind=k; }

    private static final int OAK_FACE=0xB27E52, INK=0x222933, STEEL=0x9AA5AB, BONE=0xE3DFD2, TEAL=0x296669;

    public Props.Layer[] build() { return build(0); }
    /** Jim: 1 is on (a picture, a light on the washer), 2 is a finished load. */
    public Props.Layer[] build(int state) {
        Meshes.Boxes frame=new Meshes.Boxes(), hardware=new Meshes.Boxes(), soft=new Meshes.Boxes();
        float h=switch(this) {
            case COFFEE_TABLE -> .43f;
            case TV, RECORDS, CONSOLE -> .57f;
            case WORKSTATION -> .74f;
            default -> height==2 ? 1.89f : .9f;
        };
        if (kind!=Kind.DRESSER) {
            float w=this==LOUNGE ? .86f : this==OTTOMAN ? .75f : .52f;
            float seat=.46f;
            for (int x : new int[]{-1,1}) for (int z : new int[]{-1,1}) {
                frame.rgb(x*w*.39f,.2f,z*w*.39f,.052f,.4f,.052f,WALNUT);
                hardware.rgb(x*w*.39f,.03f,z*w*.39f,.056f,.06f,.056f,STEEL);
            }
            frame.rgb(0,.36f,0,w,.08f,w,WALNUT);
            soft.rgb(0,seat-.04f,0,w-.02f,.1f,w-.02f,TEAL);
            soft.rgb(0,seat+.005f,0,w-.05f,.028f,w-.05f,0x44847D);
            if (this==LOUNGE || this==DINING_CHAIR) {
                for(int x:new int[]{-1,1}) frame.rgb(x*w*.41f,.65f,w*.42f,.055f,.62f,.055f,WALNUT);
                soft.rgb(0,.79f,w*.4f,w,.34f,.1f,TEAL);
                if(this==LOUNGE) for(int x:new int[]{-1,1}) soft.rgb(x*.38f,.53f,0,.11f,.29f,.82f,TEAL);
            }
            if(this==BAR_STOOL) hardware.rgb(0,.19f,-.2f,.46f,.028f,.04f,STEEL);
            if(this==OTTOMAN || this==FOOTSTOOL) soft.rgb(0,.24f,0,w,.32f,w,TEAL);
        } else {
            boolean open=this==WORKSTATION || this==COFFEE_TABLE || this==CONSOLE;
            boolean books=this==BOOKS || this==RECORDS || this==LINEN;
            int finish=switch(this) {
                case FRIDGE, RANGE, WASHER, DRYER, DISHWASHER, VANITY -> BONE;
                case LOCKER, FILES, SPEAKER -> INK;
                default -> OAK_FACE;
            };
            frame.rgb(0,h-.025f,0,.96f,.05f,.82f,finish);
            if(open) {
                for(int x:new int[]{-1,1}) for(int z:new int[]{-1,1})
                    hardware.rgb(x*.42f,h/2,z*.33f,.045f,h,.045f,INK);
                if(this!=WORKSTATION) frame.rgb(0,.14f,0,.89f,.035f,.72f,WALNUT);
            } else {
                frame.rgb(0,.055f,0,.82f,.11f,.68f,INK);
                frame.rgb(0,h/2,.36f,.92f,h-.07f,.05f,WALNUT);
                for(int x:new int[]{-1,1}) frame.rgb(x*.44f,h/2,0,.045f,h-.06f,.75f,finish);
                if(books) {
                    int rows=height==2 ? 5 : 1;
                    for(int i=0;i<rows;i++) {
                        float y=.1f+i*.345f;
                        frame.rgb(0,y,0,.87f,.04f,.76f,WALNUT);
                        if(this==LINEN) for(int k=0;k<3;k++)
                            soft.rgb(0,y+.071f+k*.09f,0,.68f,.089f,.64f,k==1?TEAL:BONE);
                        else for(int k=0;k<11;k++) {
                            float size=.19f+.018f*((i*7+k*3)%7);
                            soft.rgb(-.37f+k*.073f,y+.02f+size/2,-.16f,.065f,size,.34f,
                                    new int[]{TEAL,INK,BONE,0xA34333,WALNUT}[(k+i)%5]);
                        }
                    }
                } else {
                    int rows=switch(this) { case FRIDGE, PANTRY, VANITY -> 2; case FILES -> 3; default -> 1; };
                    float rise=(h-.15f)/rows;
                    for(int i=0;i<rows;i++) {
                        float y=.1f+(i+.5f)*rise;
                        frame.rgb(0,y,-.36f,.82f,rise-.014f,.06f,finish);
                        if(this!=SPEAKER && this!=HAMPER)
                            hardware.rgb(0,y+rise*.32f,-.42f,.31f,.03f,.05f,STEEL);
                    }
                }
            }
            switch(this) {
                case FRIDGE, LOCKER, HAMPER, DISHWASHER -> {
                    int n=this==HAMPER?12:4;
                    for(int i=0;i<n;i++) hardware.rgb(0,.16f+.046f*i,-.397f,
                            this==FRIDGE?.61f:.46f,.018f,.012f,this==LOCKER?STEEL:INK);
                    if(this==DISHWASHER) hardware.rgb(0,.83f,-.402f,.8f,.06f,.02f,INK);
                }
                case RANGE -> {
                    if(state==1) { hardware.rgb(-.2f,h+.012f,-.14f,.2f,.012f,.2f,0xF0641E); hardware.rgb(-.2f,h+.045f,-.14f,.27f,.05f,.27f,INK); hardware.rgb(-.2f,h+.05f,-.36f,.04f,.03f,.2f,INK); }   // ring, pan, handle
                    hardware.rgb(0,.4f,-.405f,.68f,.38f,.035f,INK);
                    for(int x:new int[]{-1,1}) for(int z:new int[]{-1,1})
                        hardware.rgb(.23f*x,h+.012f,.19f*z,.28f,.025f,.25f,INK);
                    for(int i=0;i<4;i++) hardware.rgb(-.27f+i*.18f,.83f,-.415f,.058f,.058f,.05f,STEEL);
                }
                case SINK, VANITY -> {
                    hardware.rgb(0,h+.01f,0,.68f,.025f,.48f,STEEL);
                    hardware.rgb(0,h+.025f,0,.58f,.01f,.4f,INK);
                    hardware.rgb(0,h+.12f,.3f,.04f,.25f,.04f,STEEL);
                    hardware.rgb(0,h+.24f,.18f,.04f,.04f,.27f,STEEL);
                }
                case WASHER, DRYER, SPEAKER -> {
                    for(int i=0;i<(this==SPEAKER?2:1);i++) {
                        float y=this==SPEAKER?.27f+i*.36f:.435f;
                        int radius=this==SPEAKER?4:7;
                        for(int j=-radius;j<=radius;j++) {
                            float span=.08f*(float)Math.sqrt((radius+.5f)*(radius+.5f)-j*j);
                            hardware.rgb(0,y+j*.04f,-.408f,span,.04f,.033f,STEEL);
                            if(span>.16f) hardware.rgb(0,y+j*.04f,-.43f,span-.105f,.04f,.018f,this==DRYER?BONE:INK);
                        }
                    }
                }
                case WORKSTATION, TV -> {
                    hardware.rgb(0,h+.1f,.15f,.12f,.2f,.12f,INK);
                    hardware.rgb(0,h+.37f,.15f,.94f,.53f,.07f,INK);
                    hardware.rgb(0,h+.37f,.108f,.89f,.47f,.016f,state==1?0x8FC4E8:0x334B5B);
                    if(this==TV && state==1) {
                        hardware.rgb(0,h+.23f,.098f,.89f,.19f,.006f,0x5E9A58);
                        hardware.rgb(-.21f,h+.34f,.095f,.1f,.24f,.006f,0xD8A27A);
                        hardware.rgb(.2f,h+.32f,.095f,.13f,.2f,.006f,0xC24A3A);
                        hardware.rgb(.3f,h+.53f,.095f,.1f,.06f,.006f,0xF5E9A0);
                    }
                    if(this==WORKSTATION) for(int i=0;i<5;i++) hardware.rgb(0,h+.02f,-.27f+i*.04f,.49f,.032f,.035f,INK);
                }
                case PRINTER -> {
                    hardware.rgb(0,h+.14f,0,.72f,.28f,.54f,BONE);
                    hardware.rgb(0,h+.11f,-.275f,.57f,.12f,.025f,INK);
                    soft.rgb(0,h+.08f,-.31f,.41f,.014f,.24f,BONE);
                    hardware.rgb(0,h+.29f,0,.69f,.032f,.52f,INK);
                }
                case FILES -> { for(int i=0;i<3;i++) soft.rgb(0,.21f+i*.25f,-.396f,.16f,.065f,.01f,BONE); }
                case CONSOLE -> frame.rgb(0,.41f,0,.82f,.19f,.69f,OAK_FACE);
                case PANTRY -> { for(int i=0;i<6;i++) frame.rgb(-.33f+i*.13f,.95f,-.395f,.02f,1.53f,.018f,WALNUT); }
                default -> {}
            }
        }
        return new Props.Layer[]{wood(frame),metal(hardware),cloth(soft)};
    }
}
