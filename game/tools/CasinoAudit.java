import rpg.render.Props;
import static rpg.render.CasinoModels.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/** Headless review of the actual layer geometry. Orthographic raster, +X to screen left. */
public class CasinoAudit {
    static final int W=1100,H=850;
    static final double A=.36, C=Math.cos(A), S=Math.sin(A);
    static BufferedImage view;
    static double[] depth;
    static double tilt,scale,center;
    static void render(Props.Layer[] layers,double ox,double oy,double oz) {
        double co=Math.cos(tilt),si=Math.sin(tilt);
        for(var layer:layers) for(float[] b:layer.boxes().list) {
            if(!(b[3]>0&&b[4]>0&&b[5]>0)) throw new AssertionError(Arrays.toString(b));
            double x=b[0]+ox,y=b[1]+oy-center,z=b[2]+oz;
            double u=W*.5+scale*(-C*x+S*z),v=H*.5-scale*((x*S+z*C)*si+y*co);
            double rx=scale*(C*b[3]+S*b[5])/2+1;
            double ry=scale*((S*b[3]+C*b[5])*si+co*b[4])/2+1;
            for(int j=Math.max(0,(int)(v-ry));j<Math.min(H,v+ry);j++)
                for(int i=Math.max(0,(int)(u-rx));i<Math.min(W,u+rx);i++) {
                    double a=(i-u)/scale,q=(v-j)/scale;
                    double xx=-a*C+q*si*S,yy=q*co,zz=a*S+q*si*C;
                    double tx=(xx+b[3]/2)/(S*co),ty=(b[4]/2-yy)/si,tz=(zz+b[5]/2)/(C*co);
                    double t=Math.min(tx,Math.min(ty,tz));
                    if(xx-t*S*co>b[3]/2+1e-8||yy+t*si< -b[4]/2-1e-8||zz-t*C*co>b[5]/2+1e-8)continue;
                    double d=t+y*si-(x*S+z*C)*co;
                    if(d<=depth[j*W+i]) continue;
                    depth[j*W+i]=d;
                    double l=(t==ty?1.07:t==tx?.67:.88)+layer.emissive()*.42+layer.metal()*.09;
                    int rgb=0;
                    for(int h=6;h<9;h++)rgb=rgb*256+(int)Math.min(255,b[h]*255*l);
                    view.setRGB(i,j,rgb);
                }
        }
    }
    static void sheet(File dir,String title,Finish f,Object... objects)throws Exception {
        int cols=3,w=555,h=505;
        BufferedImage out=new BufferedImage(w*cols,115+h*((objects.length+2)/3),BufferedImage.TYPE_INT_RGB);
        var g=out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(new Color(0x101A23)); g.fillRect(0,0,out.getWidth(),out.getHeight());
        g.setColor(new Color(0xEFC076));g.setFont(new Font("SansSerif",Font.BOLD,31));
        g.drawString("PARADISO    /    "+title,30,52);
        g.setFont(new Font("SansSerif",Font.PLAIN,20));g.setColor(Color.WHITE);
        g.drawString("ASTRATTO SOUTH      +      LESLIE MILLS      /      0.0.3.0   MODEL REVIEW",30,87);
        int index=0;
        for(Object o:objects) {
            int X=index%cols*w,Y=index/cols*h+115;index++;
            view=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
            depth=new double[W*H];Arrays.fill(depth,Double.NEGATIVE_INFINITY);
            var v=view.createGraphics();
            v.setPaint(new GradientPaint(0,0,new Color(0x263846),0,H,new Color(0x46555D)));
            v.fillRect(0,0,W,H);
            v.dispose();
            String name=o.toString().replace('_',' ');
            if(o instanceof Station s) {
                var m=station(s,f);
                double height=0,width=0;
                for(var l:m.layers())for(float[] b:l.boxes().list) {
                    height=Math.max(height,b[1]+b[4]*.5);
                    width=Math.max(width,Math.abs(b[0])*2+b[3]);
                }
                tilt=height>1.4?.25:.64;
                center=height*.52;
                scale=Math.min(935/(width+.41),710/(height+.6));
                render(m.layers(),0,0,0);
                Set<String> seen=new HashSet<>();
                for(var a:m.anchors()) {
                    if(!seen.add(a.role())||!Float.isFinite(a.x()+a.y()+a.z()))throw new AssertionError(a);
                    if(a.role().startsWith("reel"))render(reel(Reel.values()[seen.size()%(s==Station.VIDEO?6:4)],f==Finish.STREET),a.x(),a.y(),a.z());
                }
                if(s==Station.ROULETTE) for(int n=0;n<=36;n++)
                    if(!seen.contains("number"+n)||!seen.contains("pocket"+n))throw new AssertionError("Missing "+n);
                long seats=seen.stream().filter(t->t.startsWith("player")).count();
                int expected=switch(s) {
                    case VIDEO, JACKPOT, CLASSIC -> 1;
                    case HOLDEM, BLACKJACK, THREE_CARD, BACCARAT, CONVERTIBLE -> 6;
                    case DOMINOES, EVEN_ODD -> 4;
                    case CRAPS, ROULETTE -> 8;
                    default -> 0;
                };
                if(seats!=expected)throw new AssertionError(s+" seats "+seats);
            } else {
                tilt=1.055;center=.01;scale=4300;
                switch(name) {
                    case "CHIPS" -> {
                        scale=5800;
                        for(int i=0;i<6;i++)render(chips(Chip.values()[i],3+i),.05*(1-i%3),0,.031-.062*(i/3));
                    }
                    case "CARDS" -> {
                        scale=3350;
                        for(int i=0;i<4;i++)render(card(i==3?10:i==0?1:10+i,Suit.values()[i]),.072*(1.5-i),0,0);
                    }
                    case "DOMINOES" -> {
                        scale=7200;
                        for(int i=0;i<6;i++)render(tile(i,6-i),.028-.056*(i%2),0,.031*(1-i/2));
                    }
                    case "DICE" -> {
                        scale=10100;
                        for(int i=0;i<6;i++)render(die(1+i),.023*(1-i%3),0,.014-.028*(i/3));
                    }
                    case "TOKENS" -> {
                        scale=2800;
                        for(int i=1;i<=5;i++)render(loose(Loose.values()[i]),.1*(1-(i-1)%3),0,i<4?.05:-.05);
                    }
                    case "TICKET" ->render(loose(Loose.TICKET),0,0,0);
                }
            }
            if(o instanceof Station) {
                int cy=(int)(H*.5+scale*center*Math.cos(tilt));
                double rw=Math.min(515,scale*.5+205),rh=rw*Math.sin(tilt)*.61;
                for(int y=Math.max(0,(int)(cy-rh)); y<Math.min(H,cy+rh);y++)
                    for(int x=(int)(W/2-rw);x<W/2+rw;x++) if(depth[y*W+x]==Double.NEGATIVE_INFINITY) {
                        double r=Math.pow((x-W*.5)/rw,2)+Math.pow((y-cy)/rh,2);
                        if(r<1) {
                            double a=.48+.52*r;
                            int rgb=view.getRGB(x,y);
                            view.setRGB(x,y,(int)((rgb>>16&255)*a)*65536+(int)((rgb>>8&255)*a)*256+(int)((rgb&255)*a));
                        }
                    }
            }
            g.drawImage(view,X+8,Y+4,w-16,417,null);
            g.setFont(new Font("SansSerif",Font.BOLD,22));g.setColor(Color.WHITE);
            g.drawString(name,X+24,Y+458);
        }
        g.dispose();ImageIO.write(out,"png",new File(dir,title+".png"));
    }
    public static void main(String[] args)throws Exception {
        File dir=new File(args[0]);dir.mkdirs();
        for(Finish f:Finish.values()) {
            sheet(dir,f.name(),f,(Object[])Arrays.copyOfRange(Station.values(),0,12));
        }
        sheet(dir,"SERVICE",Finish.CASINO,Station.CONVERTIBLE,Station.CASHIER,Station.OFFICE,Station.SAFE,Station.STOOL,Station.LOTTERY);
        sheet(dir,"PIECES",Finish.CASINO,"CHIPS","CARDS","DOMINOES","DICE","TOKENS","TICKET");
        for(var s:Suit.values())for(int i=1;i<=13;i++)card(i,s);
        for(int i=0;i<=6;i++)for(int j=i;j<=6;j++)tile(i,j);
        for(var p:Loose.values())loose(p);
        System.out.println("Casino equipment review complete.");
    }
}

