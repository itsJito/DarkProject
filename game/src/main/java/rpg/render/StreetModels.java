package rpg.render;

import rpg.objects.Furniture.Kind;
import static rpg.objects.Furniture.Kind.*;

/** Dimensions in metres. Structural steel, breakable glazing, lamps, timber and polymer
 * remain separate so impacts can distinguish a lens from its housing. */
final class StreetModels {
    private static final int DARK=0x263438, EDGE=0x627679, WHITE=0xEBE7D4, RED=0xCA4131,
            GREEN=0x246451, BLUE=0x226691, GOLD=0xE9A930, GLASS=0x91B4BD;
    private final Meshes.Boxes frame=new Meshes.Boxes(), glass=new Meshes.Boxes(),
            light=new Meshes.Boxes(), timber=new Meshes.Boxes(), plastic=new Meshes.Boxes();

    static Props.Layer[] make(Kind k) {
        StreetModels m=new StreetModels();
        m.build(k);
        return new Props.Layer[]{new Props.Layer(m.frame,.42f,.73f,0),
                new Props.Layer(m.glass,.08f,.1f,0),new Props.Layer(m.light,.24f,0,1.6f),
                new Props.Layer(m.timber,.84f,0,0),new Props.Layer(m.plastic,.7f,0,0)};
    }

    private void build(Kind k) {
        if(k.failure==Kind.Failure.MAST) {
            float top=switch(k) {
                case STREET_LIGHT -> 4.5f;
                case LAMP_POST -> 2.44f;
                case TRAFFIC_LIGHT -> 3.15f;
                case PARKING_METER -> 1.12f;
                default -> 2.4f;
            };
            frame.rgb(0,.055f,0,.38f,.11f,.38f,DARK);
            frame.rgb(0,.24f,0,.23f,.32f,.23f,EDGE);
            frame.rgb(0,.4f,0,.26f,.05f,.26f,DARK);
            frame.rgb(0,top/2,0,.135f,top,.135f,DARK);
            for(int s:new int[]{-1,1}) for(int t:new int[]{-1,1})
                frame.rgb(.145f*s,.12f,.145f*t,.034f,.04f,.034f,EDGE);
        }
        switch(k) {
            case STREET_LIGHT -> {
                frame.rgb(0,4.48f,-.52f,.115f,.115f,1.19f,EDGE);
                for(int i=0;i<5;i++) frame.rgb(0,4.13f+i*.07f,-.09f-i*.1f,.085f,.09f,.13f,DARK);
                frame.rgb(0,4.48f,-1.23f,.46f,.15f,.87f,DARK);
                frame.rgb(0,4.58f,-1.23f,.37f,.07f,.67f,EDGE);
                for(int i=0;i<3;i++) light.rgb(0,4.39f,-1.47f+i*.22f,.36f,.06f,.2f,0xFFF1CF);
            }
            case LAMP_POST -> {
                frame.rgb(0,2.42f,0,.44f,.09f,.44f,EDGE);
                light.rgb(0,2.66f,0,.35f,.4f,.35f,0xFFE5AD);
                for(int s:new int[]{-1,1}) for(int t:new int[]{-1,1})
                    frame.rgb(.18f*s,2.66f,.18f*t,.034f,.4f,.034f,DARK);
                frame.rgb(0,2.88f,0,.54f,.08f,.54f,DARK);
                frame.rgb(0,2.95f,0,.34f,.07f,.34f,EDGE);
            }
            case TRAFFIC_LIGHT, CROSSING_LIGHT -> {
                boolean road=k==TRAFFIC_LIGHT;
                float y=road?3.32f:2.38f;
                frame.rgb(0,y,-.18f,.48f,road?1.18f:.57f,.3f,GOLD);
                frame.rgb(0,y,-.34f,.42f,road?1.12f:.51f,.04f,DARK);
                if(road) for(int i=-1;i<=1;i++) {
                    frame.rgb(0,y+i*.36f+.15f,-.44f,.32f,.035f,.2f,EDGE);
                    (i==1?light:glass).rgb(0,y+i*.36f,-.37f,.24f,.24f,.04f,i==1?0xFF3725:i==0?0x825620:0x144736);
                } else {
                    light.rgb(0,y,-.38f,.19f,.18f,.04f,RED);
                    for(int i=-1;i<=2;i++) light.rgb(i*.05f-.025f,y+.11f,-.38f,.033f,.11f,.04f,RED);
                    frame.rgb(0,1.12f,-.1f,.18f,.28f,.11f,GOLD);
                    plastic.rgb(0,1.12f,-.17f,.1f,.1f,.05f,DARK);
                }
            }
            case PARKING_METER, STREET_SIGN -> {
                boolean sign=k==STREET_SIGN;
                float y=sign?2.45f:1.26f;
                frame.rgb(0,y,0,sign?1.12f:.32f,sign?.34f:.43f,sign?.08f:.21f,sign?WHITE:EDGE);
                (sign?frame:glass).rgb(0,y,-(sign?.05f:.11f),sign?1.07f:.25f,sign?.29f:.18f,.03f,sign?GREEN:DARK);
                for(int i=-2;i<=2;i++) frame.rgb(i*(sign?.15f:.04f),y,sign?-.073f:-.13f,sign?.1f:.022f,.042f,.018f,WHITE);
                if(!sign) frame.rgb(0,1.13f,-.12f,.1f,.024f,.04f,DARK);
            }
            case HYDRANT -> {
                frame.rgb(0,.06f,0,.52f,.12f,.52f,DARK);
                frame.rgb(0,.42f,0,.31f,.62f,.31f,RED);
                frame.rgb(0,.69f,0,.43f,.07f,.43f,WHITE);
                frame.rgb(0,.78f,0,.36f,.12f,.36f,RED);
                frame.rgb(0,.88f,0,.12f,.09f,.12f,EDGE);
                frame.rgb(0,.49f,0,.59f,.16f,.16f,RED);
                for(int i:new int[]{-1,1}) frame.rgb(i*.3f,.49f,0,.09f,.23f,.23f,GOLD);
                frame.rgb(0,.39f,-.2f,.23f,.23f,.16f,EDGE);
            }
            case PHONE_BOOTH, BUS_STOP -> {
                boolean bus=k==BUS_STOP;
                float w=bus?2.88f:.94f;
                int paint=bus?BLUE:RED;
                for(int i:new int[]{-1,1}) {
                    for(int j:new int[]{-1,1}) frame.rgb(i*(w/2-.05f),1.16f,j*.4f,.09f,2.32f,.09f,paint);
                    glass.rgb(i*(w/2-.05f),1.34f,0,.03f,1.81f,.72f,GLASS);
                }
                for(int i=0;i<k.span;i++) glass.rgb((i-(k.span-1)*.5f)*.93f,1.34f,.4f,(w-.16f)/k.span,1.81f,.04f,GLASS);
                frame.rgb(0,2.36f,0,w,.19f,1,paint);
                light.rgb(0,2.35f,-.505f,.7f,.1f,.022f,WHITE);
                if(bus) {
                    for(int i:new int[]{-1,1}) frame.rgb(i*.9f,.23f,.1f,.11f,.46f,.35f,DARK);
                    for(int i=0;i<3;i++) timber.rgb(0,.48f,i*.14f-.08f,2.4f,.06f,.12f,0xAF7141);
                } else {
                    frame.rgb(0,1.31f,.23f,.52f,.78f,.28f,EDGE);
                    plastic.rgb(-.16f,1.37f,.05f,.12f,.49f,.13f,DARK);
                    for(int i=0;i<12;i++) plastic.rgb(.04f+i%3*.05f,1.4f-i/3*.06f,.07f,.04f,.04f,.05f,WHITE);
                }
            }
            case WOOD_FENCE, GARDEN_FENCE, CHAIN_LINK, METAL_FENCE -> {
                boolean wood=k.failure==Kind.Failure.TIMBER;
                Meshes.Boxes b=wood?timber:frame;
                float h=k==GARDEN_FENCE?.92f:1.8f;
                int c=wood?(k==GARDEN_FENCE?WHITE:0xA67347):k==CHAIN_LINK?EDGE:DARK;
                for(int i:new int[]{-1,1}) {
                    b.rgb(i*1.43f,h/2,0,.13f,h,.13f,c);
                    b.rgb(0,h*(.49f+.31f*i),.04f,2.8f,.08f,.08f,c);
                }
                int n=k==CHAIN_LINK?23:14;
                for(int i=0;i<n;i++) b.rgb((i-(n-1)*.5f)*2.72f/n,h*.51f,-.035f,
                        wood?(k==WOOD_FENCE?.18f:.115f):k==CHAIN_LINK?.017f:.05f,h*.91f,wood?.055f:.028f,c);
                if(k==CHAIN_LINK) for(int i=1;i<14;i++) frame.rgb(0,i*.125f,-.036f,2.76f,.015f,.018f,c);
            }
            case ROAD_BARRIER -> {
                for(int i:new int[]{-1,1}) {
                    frame.rgb(i*.72f,.07f,0,.21f,.14f,.78f,DARK);
                    frame.rgb(i*.72f,.46f,0,.1f,.82f,.1f,EDGE);
                    light.rgb(i*.72f,.91f,0,.16f,.13f,.16f,GOLD);
                }
                for(int i=0;i<10;i++) plastic.rgb(i*.19f-.855f,.6f,-.1f,.19f,.31f,.09f,i%2==0?0xEB6522:WHITE);
            }
            case NEWS_BOX, TRASH_CAN, WHEEL_BIN, DUMPSTER -> {
                boolean news=k==NEWS_BOX, big=k==DUMPSTER, bin=k==WHEEL_BIN;
                float w=big?1.86f:.66f,h=big?1.18f:news?1.13f:bin?1:.78f;
                int color=news?BLUE:big?GREEN:bin?0x486351:EDGE;
                Meshes.Boxes b=bin?plastic:frame;
                b.rgb(0,.14f,0,w,.09f,.72f,DARK);
                for(int i:new int[]{-1,1}) {
                    b.rgb(i*(w/2-.025f),h/2+.12f,0,.05f,h,.72f,color);
                    b.rgb(0,h/2+.12f,i*.335f,w-.09f,h,.05f,color);
                    if(big||bin) for(int j:new int[]{-1,1}) plastic.rgb(i*(w/2-.06f),.08f,j*.26f,.1f,.16f,.16f,DARK);
                }
                plastic.rgb(0,h+.16f,0,w+.05f,.085f,.79f,DARK);
                if(news) {
                    glass.rgb(0,.78f,-.38f,.56f,.58f,.035f,GLASS);
                    frame.rgb(0,1.13f,-.39f,.28f,.045f,.08f,WHITE);
                } else for(int i=-2;i<=2;i++) b.rgb(i*w*.18f,h/2+.12f,-.38f,.038f,h*.79f,.048f,color);
            }
            default -> throw new IllegalArgumentException(k.name());
        }
    }
}
