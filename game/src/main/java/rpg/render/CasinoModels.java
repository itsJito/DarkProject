package rpg.render;

import java.util.ArrayList;
import java.util.List;

/** Paradiso ?4.21 equipment. Metres, floor origin, front -Z. Cache each mesh by enum and finish.
 * No bets, prizes, money or hands are baked into an idle station. Supply pieces from public state. */
public final class CasinoModels {
    private CasinoModels() {}

    public enum Finish { CASINO, STREET }
    public enum Station {
        CLASSIC, VIDEO, JACKPOT, THREE_CARD, HOLDEM, BLACKJACK, DOMINOES,
        ROULETTE, CRAPS, BACCARAT, LOTTERY, EVEN_ODD, CONVERTIBLE, CASHIER, OFFICE, SAFE, STOOL
    }
    public record Anchor(String role, float x, float y, float z) {}
    public record Model(Props.Layer[] layers, List<Anchor> anchors) {}
    public enum Chip {
        GRAY(1,0x93979C), RED(5,0xCE343D), BLUE(10,0x2559BB),
        GREEN(25,0x198454), BLACK(100,0x19212C), PURPLE(500,0x833BAD);
        public final int dollars, color;
        Chip(int dollars,int color) { this.dollars=dollars; this.color=color; }
    }
    public enum Suit { HEART, DIAMOND, SPADE, CLUB }
    public enum Reel { CHERRY, BELL, BAR, SEVEN, WILD, SCATTER }

    private static final int INK=0x16202B, LEATHER=0x39202A, WOOD=0x743934, OAK=0xAA6942,
            GOLD=0xE5AB56, MILK=0xFFF3D8, RED=0xCC3540, GREEN=0x09715D, TEAL=0x33DAD1;
    private static final int[] WHEEL={0,32,15,19,4,21,2,25,17,34,6,27,13,36,11,30,8,23,10,
            5,24,16,33,1,20,14,31,9,22,18,29,7,28,12,35,3,26};

    private static final class Kit {
        final Meshes.Boxes body=new Meshes.Boxes(), metal=new Meshes.Boxes(), light=new Meshes.Boxes();
        final List<Anchor> sockets=new ArrayList<>();
        void at(String role,double x,double y,double z) {
            sockets.add(new Anchor(role,(float)x,(float)y,(float)z));
        }
        Props.Layer[] layers() {
            List<Props.Layer> out=new ArrayList<>();
            if(body.count()>0) out.add(new Props.Layer(body,.59f,.04f,0));
            if(metal.count()>0) out.add(new Props.Layer(metal,.28f,.72f,0));
            if(light.count()>0) out.add(new Props.Layer(light,.35f,.05f,.57f));
            return out.toArray(Props.Layer[]::new);
        }
    }

    // Dimensions are full extents. Split rounded profiles into contiguous strips, never coplanar slabs.
    private static void box(Meshes.Boxes b,double x,double y,double z,double w,double h,double d,int c) {
        b.rgb((float)x,(float)y,(float)z,(float)w,(float)h,(float)d,c);
    }
    private static void round(Meshes.Boxes b,double x,double y,double z,double w,double h,double d,double radius,int c) {
        int n=radius<.05?6:15;
        if(w>radius*2+.00001) box(b,x,y,z,w-radius*2,h,d,c);
        double step=radius/n;
        for(int i=0;i<n;i++) {
            double a=(i+.5)*step, depth=d-2*(radius-Math.sqrt(radius*radius-a*a));
            for(int s:new int[]{-1,1}) box(b,x+s*(w/2-radius+a),y,z,step,h,depth,c);
        }
    }
    private static void disc(Meshes.Boxes b,double x,double y,double z,double r,double h,int c) {
        round(b,x,y,z,r*2,h,r*2,r,c);
    }

    // Three-column lettering, ordered left-to-right from the -Z camera.
    private static final String ALPHABET="0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ+:";
    private static final int[] FONT={
        075557,026227,071747,071717,055711,074717,074757,071111,075757,075717,
        025755,065656,074447,065556,074747,074744,074557,055755,072227,011157,
        055655,044447,057555,057775,075557,075744,075573,075655,074717,072222,
        055557,055552,055575,055255,055222,071247,002720,002020
    };
    private static void text(Meshes.Boxes b,String t,double x,double y,double z,double p,int c,boolean upright) {
        for(int k=0;k<t.length();k++) {
            int id=ALPHABET.indexOf(t.charAt(k));
            if(id<0) continue;
            for(int j=0;j<5;j++) {
                int row=(FONT[id]>>(12-3*j))&7;
                for(int i=0;i<3;i++) if((row&(4>>i))!=0) {
                    int start=i;
                    while(i<2 && (row&(2>>i))!=0) i++;
                    double xx=x+(2*(t.length()-1)-4*k+1-(start+i)*.5)*p;
                    double delta=(2-j)*p;
                    box(b,xx,y+(upright?delta:0),z+(upright?0:delta),(1+i-start)*p,
                            upright?p:.0008,upright?.001:p,c);
                }
            }
        }
    }
    private static void label(Meshes.Boxes b,String t,double x,double y,double z,double p,int c) {
        text(b,t,x,y+.0004,z,p,c,false);
    }

    public static Model station(Station s,Finish finish) {
        Kit k=new Kit();
        boolean street=finish==Finish.STREET;
        switch(s) {
            case CLASSIC, VIDEO, JACKPOT -> cabinet(k,s,street);
            case STOOL -> stool(k,street);
            case OFFICE, CASHIER, SAFE, LOTTERY -> service(k,s,street);
            default -> table(k,s,street);
        }
        return new Model(k.layers(),List.copyOf(k.sockets));
    }

    private static void legs(Kit k,double w,double d,double h,boolean street) {
        for(int i:new int[]{-1,1}) for(int j:new int[]{-1,1}) {
            double x=i*w*.37,z=j*d*.31;
            box(k.body,x,h/2,z,street?.052:.098,h,street?.052:.098,street?INK:WOOD);
            box(k.metal,x,.06,z,street?.06:.107,.062,street?.06:.107,street?0x768483:GOLD);
        }
        for(int i:new int[]{-1,1}) box(k.body,i*w*.37,.23,0,.046,.05,d*.62,street?INK:WOOD);
    }
    private static void cabinet(Kit k,Station s,boolean street) {
        boolean video=s==Station.VIDEO, prize=s==Station.JACKPOT;
        double y=street?.77:.84,h=street?.60:.87;
        int accent=prize?GOLD:video?TEAL:0xFF6B50;
        if(street) {
            legs(k,.91,.7,.72,true);
            box(k.body,0,.745,0,.91,.05,.7,OAK);
        } else {
            round(k.body,0,.04,0,.78,.08,.74,.11,INK);
            box(k.body,0,.46,.029,.65,.76,.59,LEATHER);
            for(int i=-3;i<=3;i++) box(k.body,i*.084,.47,-.275,.078,.63,.022,WOOD);
            box(k.metal,0,.14,-.30,.65,.032,.032,GOLD);
            box(k.body,0,.64,-.3,.4,.105,.046,INK);
            box(k.metal,0,.586,-.326,.41,.021,.079,GOLD);
        }
        round(k.body,0,y+.036,0,.75,.072,.66,.09,INK);
        box(k.body,0,y+h*.5,.095,.67,h,.4,video?0x193854:LEATHER);
        for(int i:new int[]{-1,1}) {
            box(k.metal,i*.325,y+h*.52,-.11,.036,h*.96,.055,street?0x96A5AA:GOLD);
            box(k.light,i*.32,y+h*.57,-.142,.013,h*.72,.01,accent);
        }
        box(k.body,0,y+.18,-.115,.71,.104,.44,INK);
        box(k.metal,0,y+.15,-.339,.71,.021,.012,street?0x9DA6AC:GOLD);
        for(int i=-2;i<=2;i++) disc(k.light,i*.103,y+.241,-.24,i==2?.04:.027,.022,i==2?accent:MILK);
        double mid=y+(street?.383:.49);
        box(k.body,0,mid,-.12,.596,street?.24:.42,.04,video?0x07213F:INK);
        int count=video?5:3;
        for(int i=0;i<count;i++) {
            double x=(i-(count-1)/2.)*.54/count;
            box(k.body,x,mid,-.146,.51/count,street?.157:.277,.012,video?0x264570:MILK);
            for(int j=video?-1:0;j<=(video?1:0);j++) k.at("reel"+i+"."+j,x,mid+j*(street?.049:.088),-.154);
        }
        for(int i:new int[]{-1,1}) box(k.light,.282*i,mid,-.154,.024,.011,.005,accent);
        box(k.body,0,y+h-.04,-.118,.596,.086,.038,street?MILK:INK);
        text(street?k.body:k.light,prize?"JACKPOT":video?"VIDEO":"CLASSIC",0,y+h-.04,-.138,.012,street?INK:accent,true);
        if(prize) {
            box(k.metal,0,y+h+.071,.02,.56,.142,.18,GOLD);
            box(k.body,0,y+h+.071,-.074,.515,.104,.01,INK);
            k.at("pool",0,y+h+.071,-.08);
        }
        if(!street && !video) {
            box(k.metal,-.354,y+.16,.046,.078,.075,.081,GOLD);
            box(k.metal,-.378,y+.315,.046,.052,.38,.047,GOLD);
            box(k.body,-.378,y+.526,.046,.084,.084,.084,RED);
        }
        box(k.body,0,y+.183,-.337,.26,.045,.005,0x060A13);
        k.at("meter",0,y+.183,-.34);
        k.at("paytable",0,y+h-.091,-.143);
        k.at("player0",0,0,-.73);
    }
    private static void table(Kit k,Station s,boolean street) {
        boolean dice=s==Station.CRAPS, wheel=s==Station.ROULETTE, community=s==Station.HOLDEM,
                small=s==Station.DOMINOES || s==Station.EVEN_ODD;
        double w=small?1.17:wheel||dice?2.88:2.48,d=small?1.17:1.36;
        double r=street?.06:small?.15:wheel||dice?.19:community?.68:.48;
        double y=.84;
        int cloth=street?0x667265:s==Station.BACCARAT?0x194276:s==Station.HOLDEM?0x126876:GREEN;
        legs(k,w,d,.7,street);
        round(k.body,0,.743,0,w,.086,d,r,street?OAK:WOOD);
        round(k.metal,0,.791,0,w,.01,d,r,street?OAK:GOLD);
        round(k.body,0,.815,0,w-.13,.05,d-.13,Math.max(.015,r-.065),cloth);
        if(street) {
            for(int i=-3;i<=3;i++) {
                box(k.body,i*.125,.797,-d/2+.028,.08+i*.01,.002,.004,WOOD);
            }
            for(int i:new int[]{-1,1}) {
                for(int j:new int[]{-1,1})
                    box(k.metal,i*(w/2-.06),.801,j*(d/2-.04),.043,.011,.043,0x798781);
                box(k.body,i*(w/2-.095),.842,0,.007,.004,d-.228,0xBEB994);
            }
            k.at("rules",w/2-.22,.841,-d/2+.204);
        } else {
            for(int j:new int[]{-1,1}) {
                box(k.body,0,dice?.89:.827,j*(d/2-.034),w-2*r,dice?.19:.062,.068,LEATHER);
                box(k.body,j*(w/2-.034),dice?.89:.827,0,.068,dice?.19:.062,Math.max(.01,d-2*r),LEATHER);
                for(int i=0;i<12;i++) {
                    double a=(i+.5)*Math.PI/24;
                    for(int side:new int[]{-1,1}) box(k.body,side*(w/2-r+(r-.034)*Math.cos(a)),
                            dice?.89:.827,j*(d/2-r+(r-.034)*Math.sin(a)),
                            .07+(r-.034)*.13*Math.sin(a),dice?.19:.062,.07+(r-.034)*.13*Math.cos(a),LEATHER);
                }
            }
        }
        int seats=small?4:dice||wheel?8:6;
        for(int i=0;i<seats;i++) {
            double a=2*Math.PI*i/seats;
            double x=(w/2+.36)*Math.sin(a), z=-(d/2+.36)*Math.cos(a);
            if(!small&&!community&&!dice&&!wheel) {
                a=(i-2.5)*Math.PI/5;
                x=(w/2+.36)*Math.sin(a);
                z=-(d/2+.36)*Math.cos(a);
            } else if(dice||wheel) {
                x=(i%4-1.5)*.72;
                z=i<4?-1.04:1.04;
            }
            k.at("player"+i,x,0,z);
            if(!small&&!dice&&!wheel) {
                double bx=x*.59,bz=z*.39;
                if(community) disc(k.body,bx,y+.001,bz,.046,.002,GOLD);
                else if(s==Station.BLACKJACK) {
                    disc(k.body,bx,y+.001,bz,.069,.002,MILK);
                    disc(k.body,bx,y+.003,bz,.059,.002,cloth);
                } else if(s==Station.THREE_CARD || s==Station.BACCARAT) {
                    String[] marks=s==Station.BACCARAT?new String[]{"P","B","T"}:new String[]{"A","P","+"};
                    for(int j=0;j<3;j++) {
                        disc(k.body,bx,y+.001,bz+.093*j,.04,.002,j==1?RED:INK);
                        label(k.body,marks[j],bx,y+.002,bz+.093*j,.008,MILK);
                    }
                }
                k.at("stake"+i,bx,y+.005,bz);
            }
        }
        if(!community&&!small) {
            k.at("dealer",0,0,wheel||dice?1.55:1.03);
            if(!dice&&!wheel) {
                tray(k,0,y,.46);
                if(s==Station.BLACKJACK || s==Station.BACCARAT) shoe(k,.51,y,.425);
            }
        }
        switch(s) {
            case ROULETTE -> roulette(k,street);
            case CRAPS -> craps(k);
            case HOLDEM -> {
                for(int i=-2;i<=2;i++) {
                    box(k.body,i*.103,y+.001,0,.088,.002,.127,MILK);
                    box(k.body,i*.103,y+.003,0,.08,.002,.119,cloth);
                    k.at("board"+(i+2),i*.103,y+.004,0);
                }
                label(k.body,"HOLD EM",0,y,.186,.012,GOLD);
            }
            case DOMINOES -> {
                box(k.body,0,y+.006,.41,.31,.012,.132,street?MILK:INK);
                label(k.body,"A   B",0,y+.012,.43,.009,street?INK:MILK);
                for(int i:new int[]{-1,1}) disc(k.body,i*.216,y+.007,.4,.025,.014,i==1?RED:TEAL);
                k.at("score",0,y+.013,.378);
            }
            case EVEN_ODD -> {
                for(int i:new int[]{-1,1}) {
                    disc(k.body,i*.239,y+.001,0,.193,.002,i==1?RED:INK);
                    label(k.body,i==1?"EVEN":"ODD",i*.239,y+.002,0,.017,MILK);
                }
            }
            default -> label(k.body,switch(s) {
                case BLACKJACK -> "BLACKJACK 3:2";
                case THREE_CARD -> "ANTE PLAY PAIR+";
                case BACCARAT -> "PLAYER BANKER TIE";
                default -> "CARD ROOM";
            },0,y,.235,.012,MILK);
        }
        k.at("surface",0,y+.005,0);
    }

    private static void tray(Kit k,double x,double y,double z) {
        box(k.body,x,y+.01,z,.42,.02,.143,INK);
        for(int i=-3;i<=3;i++) box(k.metal,x+i*.065,y+.026,z,.006,.016,.138,GOLD);
        k.at("tray",x,y+.02,z);
    }
    private static void shoe(Kit k,double x,double y,double z) {
        box(k.body,x,y+.018,z,.108,.036,.232,INK);
        for(int i:new int[]{-1,1}) box(k.body,x+i*.05,y+.06,z+.02,.009,.06,.19,LEATHER);
        box(k.body,x,y+.064,z+.039,.086,.056,.14,MILK);
        box(k.body,x,y+.099,z+.039,.081,.014,.13,INK);
        k.at("shoe",x,y+.036,z-.075);
    }
    private static int pocket(int value) {
        for(int i=0;i<WHEEL.length;i++) if(WHEEL[i]==value) return i==0?GREEN:i%2==1?RED:INK;
        throw new IllegalArgumentException("Missing wheel number");
    }
    private static void roulette(Kit k,boolean street) {
        double x=.843,r=street?.276:.406;
        disc(k.body,x,.879,0,r,.078,WOOD);
        disc(k.metal,x,.921,0,r*.95,.006,GOLD);
        disc(k.body,x,.926,0,r*.9,.006,INK);
        for(int i=0;i<37;i++) {
            double a=-i*2*Math.PI/37;
            double xx=x+r*.762*Math.sin(a), zz=-r*.762*Math.cos(a);
            box(k.body,xx,.932,zz,r*.102,.006,r*.102,pocket(WHEEL[i]));
            k.at("pocket"+WHEEL[i],xx,.935,zz);
        }
        disc(k.body,x,.942,0,r*.63,.026,WOOD);
        disc(k.metal,x,.974,0,r*.29,.038,GOLD);
        disc(k.metal,x,1.019,0,.029,.052,GOLD);
        box(k.metal,x,1.047,0,r*.68,.014,.014,GOLD);
        box(k.metal,x,1.047,0,.014,.014,r*.68,GOLD);
        box(k.body,-.454,.841,0,1.646,.002,.797,MILK);
        for(int j=0;j<3;j++) for(int i=0;i<12;i++) {
            int n=3*i+j+1;
            double xx=.19-i*.116,zz=.07+j*.128;
            box(k.body,xx,.843,zz,.112,.002,.124,pocket(n));
            label(k.body,""+n,xx,.844,zz,.011,MILK);
            k.at("number"+n,xx,.845,zz);
        }
        for(int j=0;j<3;j++) {
            box(k.body,-1.21,.843,.07+j*.128,.113,.002,.124,GREEN);
            label(k.body,"2:1",-1.21,.844,.07+j*.128,.008,MILK);
            box(k.body,.016-j*.464,.843,-.088,.46,.002,.16,GREEN);
            label(k.body,(1+j*12)+" TO "+(12+j*12),.016-j*.464,.844,-.088,.01,MILK);
        }
        box(k.body,.306,.843,.198,.109,.002,.38,GREEN);
        label(k.body,"0",.306,.844,.198,.014,MILK);
        k.at("number0",.306,.845,.198);
        String[] side={"LOW","EVEN","RED","BLACK","ODD","HIGH"};
        for(int j=0;j<6;j++) {
            double xx=.132-j*.232;
            box(k.body,xx,.843,-.283,.228,.002,.216,j==2?RED:j==3?INK:GREEN);
            label(k.body,side[j],xx,.844,-.283,.01,MILK);
        }
    }
    private static void craps(Kit k) {
        String[] rows={"PASS","DONT PASS","FIELD 2 3 4 9 10 11 12","COME","DONT COME"};
        for(int s:new int[]{-1,1}) {
            double x=.69*s;
            for(int i=0;i<5;i++) {
                box(k.body,x,.841,-.53+.176*i,1.18,.002,.007,MILK);
                label(k.body,rows[i],x,.84,-.443+.176*i,.012,i==3?GOLD:MILK);
            }
            int[] nums={4,5,6,8,9,10};
            for(int i=0;i<6;i++) {
                double xx=x+.19*(2.5-i);
                box(k.body,xx,.841,.433,.181,.002,.16,INK);
                label(k.body,""+nums[i],xx,.842,.433,.017,MILK);
                k.at("point"+s+"."+nums[i],xx,.843,.433);
            }
        }
    }
    private static void stool(Kit k,boolean street) {
        if(street) legs(k,.4,.4,.53,true);
        else {
            disc(k.body,0,.031,0,.247,.062,INK);
            disc(k.metal,0,.292,0,.062,.494,GOLD);
            disc(k.metal,0,.21,0,.197,.019,GOLD);
        }
        disc(k.metal,0,.538,0,.219,.026,street?INK:GOLD);
        disc(k.body,0,.592,0,.211,.082,street?OAK:LEATHER);
        k.at("seat",0,.633,0);
    }
    private static void service(Kit k,Station s,boolean street) {
        if(s==Station.SAFE) {
            box(k.body,0,.49,.023,.81,.98,.71,INK);
            box(k.body,0,.49,-.366,.715,.885,.066,0x445060);
            box(k.metal,.164,.59,-.425,.238,.111,.051,GOLD);
            for(int i=-1;i<=1;i++) box(k.body,.164+i*.065,.59,-.456,.04,.083,.011,INK);
            box(k.metal,.164,.373,-.438,.038,.18,.076,GOLD);
            k.at("storage",0,0,-.84);
            return;
        }
        boolean office=s==Station.OFFICE, cage=s==Station.CASHIER;
        double y=office?.785:.945;
        legs(k,1.72,.78,y-.075,street);
        if(!street) {
            box(k.body,0,y*.5,-.302,1.64,y-.112,.072,LEATHER);
            for(int j=-8;j<=8;j++) box(k.body,j*.093,y*.5,-.35,.08,y-.175,.024,WOOD);
        }
        round(k.body,0,y-.04,0,1.78,.08,.81,.085,street?OAK:INK);
        if(cage||office) {
            box(k.metal,.53,y+.14,.09,.065,.28,.076,GOLD);
            box(k.body,.53,y+.32,.09,.428,.253,.04,INK);
            box(k.light,.53,y+.32,.112,.399,.224,.004,0x326871);
            box(k.body,.53,y+.013,.262,.31,.026,.115,0x505761);
            if(cage) tray(k,-.15,y,.061);
            k.at("management",.53,y+.32,.12);
        }
        if(!office) {
            for(int i:new int[]{-1,1}) {
                box(k.metal,.807*i,y+.415,0,.048,.83,.069,street?INK:GOLD);
                if(cage) for(int j=0;j<7;j++) box(k.metal,(.29+.074*j)*i,y+.415,-.079,.013,.83,.013,GOLD);
            }
            box(k.body,0,y+.879,0,1.69,.171,.127,street?MILK:LEATHER);
            text(street?k.body:k.light,cage?"CASHIER":"LOTTERIA ITALIANA",0,y+.879,-.066,.019,street?INK:GOLD,true);
            if(!cage) {
                box(k.body,0,y+.601,0,1.568,.394,.044,street?0x314341:INK);
                text(k.body,"DRAW 20:00",0,y+.687,-.024,.019,MILK,true);
                k.at("draw",0,y+.52,-.024);
                box(k.body,.41,y+.018,0,.337,.036,.252,INK);
                for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++)
                    box(k.body,.41+.097*i,y+.044,.074*j,.088,.016,.068,MILK);
                box(k.body,-.47,y+.027,.022,.146,.054,.195,MILK);
                k.at("ticket",-.47,y+.054,.022);
            }
            k.at("customer",0,0,-.81);
        }
        k.at("staff",0,0,.83);
    }
    public static Props.Layer[] chips(Chip chip,int count) {
        if(count<1||count>40) throw new IllegalArgumentException("1 to 40 chips per column");
        Kit k=new Kit();
        double h=.0034*count;
        disc(k.body,0,h/2,0,.02,h,chip.color);
        for(int i=0;i<8;i++) {
            double a=i*Math.PI/4;
            box(k.body,.018*Math.cos(a),h/2,.018*Math.sin(a),.005,h+.0001,.005,MILK);
        }
        disc(k.body,0,h+.0004,0,.014,.0008,MILK);
        label(k.body,""+chip.dollars,0,h+.0008,0,.002,INK);
        return k.layers();
    }
    public static Props.Layer[] cardBack() {
        Kit k=new Kit();
        box(k.body,0,.0005,0,.064,.001,.089,MILK);
        box(k.body,0,.0011,0,.059,.0002,.084,0x263C72);
        for(int i=-2;i<=2;i++) for(int j=-3;j<=3;j++)
            box(k.body,.01*i,.0014,.01*j,.005,.0004,.005,GOLD);
        return k.layers();
    }
    public static Props.Layer[] card(int rank,Suit suit) {
        if(rank<1||rank>13) throw new IllegalArgumentException("Rank 1 through 13");
        Kit k=new Kit();
        box(k.body,0,.0005,0,.064,.001,.089,MILK);
        int color=suit==Suit.HEART||suit==Suit.DIAMOND?RED:INK;
        String r=switch(rank){case 1->"A";case 11->"J";case 12->"Q";case 13->"K";default->""+rank;};
        label(k.body,r,.019,.001,.032,.003,color);
        label(k.body,r,-.019,.001,-.032,.003,color);
        int[] shape=switch(suit) {
            case HEART -> new int[]{54,127,127,62,28,8,0};
            case DIAMOND -> new int[]{8,28,62,127,62,28,8};
            case SPADE -> new int[]{8,28,62,127,119,8,28};
            case CLUB -> new int[]{28,28,8,119,119,8,28};
        };
        for(int i=0;i<7;i++) for(int j=0;j<7;j++)
            if((shape[i]&(1<<j))!=0) box(k.body,(j-3)*.005,.0014,(3-i)*.005,.005,.0008,.005,color);
        return k.layers();
    }
    private static void pips(Kit k,int number,double x,double y,int color) {
        if(number<0||number>6) throw new IllegalArgumentException("Pips 0 through 6");
        if(number%2==1) box(k.body,x,y,0,.003,.0006,.003,color);
        for(int i:new int[]{-1,1}) {
            if(number>=2) box(k.body,x+i*.005,y,i*.005,.003,.0006,.003,color);
            if(number>=4) box(k.body,x+i*.005,y,-i*.005,.003,.0006,.003,color);
            if(number==6) box(k.body,x+i*.005,y,0,.003,.0006,.003,color);
        }
    }
    public static Props.Layer[] tile(int left,int right) {
        Kit k=new Kit();
        box(k.body,0,.005,0,.048,.01,.024,MILK);
        box(k.body,0,.0103,0,.001,.0006,.022,INK);
        pips(k,left,.012,.0103,INK);
        pips(k,right,-.012,.0103,INK);
        return k.layers();
    }
    public static Props.Layer[] die(int top) {
        if(top==0) throw new IllegalArgumentException("Die faces start at one");
        Kit k=new Kit();
        box(k.body,0,.01,0,.02,.02,.02,RED);
        pips(k,top,0,.0203,MILK);
        // Opposites total seven. Rotate the same handed cube for each committed top.
        int front=switch(top) { case 2 -> 6; case 5 -> 1; default -> 2; };
        int right=switch(top) { case 3 -> 6; case 4 -> 1; case 6 -> 4; default -> 3; };
        for(int sign:new int[]{-1,1}) {
            Kit dots=new Kit();
            pips(dots,sign<0?front:7-front,0,0,MILK);
            for(float[] d:dots.body.list) box(k.body,d[0],.01+d[2],sign*.0103,.003,.003,.0006,MILK);
            dots.body.list.clear();
            pips(dots,sign<0?right:7-right,0,0,MILK);
            for(float[] d:dots.body.list) box(k.body,sign*.0103,.01+d[0],d[2],.0006,.003,.003,MILK);
        }
        pips(k,7-top,0,-.0003,MILK);
        return k.layers();
    }
    public static Props.Layer[] reel(Reel symbol,boolean portable) {
        Kit k=new Kit();
        text(k.body,switch(symbol) {
            case CHERRY -> "C"; case BELL -> "B"; case BAR -> "BAR"; case SEVEN -> "7";
            case WILD -> "W"; case SCATTER -> "X";
        },0,0,0,portable?.006:.008,symbol==Reel.BAR?GOLD:RED,true);
        return k.layers();
    }
    public enum Loose { BALL, BUTTON, ON, OFF, EVEN, ODD, CASH, SLIP, TICKET, RULES }
    public static Props.Layer[] loose(Loose p) {
        Kit k=new Kit();
        switch(p) {
            case BALL -> {
                disc(k.body,0,.01,0,.01,.012,MILK);
                disc(k.body,0,.002,0,.007,.004,MILK);
                disc(k.body,0,.018,0,.007,.004,MILK);
            }
            case CASH -> {
                box(k.body,0,.009,0,.154,.018,.066,0x789477);
                box(k.body,0,.01,0,.033,.02,.067,MILK);
            }
            case SLIP, TICKET, RULES -> {
                box(k.body,0,.0005,0,.124,.001,.174,MILK);
                label(k.body,p==Loose.RULES?"RULES":"LOTTERIA",0,.001,.063,.003,INK);
                for(int i=0;i<5;i++) box(k.body,0,.0014,.028-.022*i,.101,.0008,.001,WOOD);
            }
            default -> {
                disc(k.body,0,.006,0,.04,.012,p==Loose.OFF?INK:MILK);
                label(k.body,p==Loose.BUTTON?"D":p.name(),0,.012,0,.004,p==Loose.OFF?MILK:INK);
            }
        }
        return k.layers();
    }
}

