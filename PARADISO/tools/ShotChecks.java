package astratto.exstress;

import astratto.cam.AstrattoCam;
import astratto.cam.AstrattoCam.*;
import java.awt.image.BufferedImage;
import java.util.List;

public final class ShotChecks {
    private static void check(boolean value,String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var cam=new AstrattoCam(new Sight() {
            public boolean solid(float x,float y,float z) {return false;}
            public boolean clear(float x,float y,float z,float a,float b,float c) {return true;}
        });
        var cast=List.of(new Subject("test",Role.LEAD,0,0,0,1.8f,.3f,0,1));
        var full=Brief.of(Size.FULL,Angle.FRONT);
        var best=cam.find(cast,full,null);
        var low=cam.grade(0,1,3,0,-.7f,0,cast,full,null);
        var high=cam.grade(0,1,3,0,2.7f,0,cast,full,null);
        var edge=cam.grade(0,1,3,2.4f,1,0,cast,full,null);
        check(best.grade10()>=7f && best.grade10()<=10 && best.grade10()==10*best.score(),"scale");
        check(low.wishes().get("headroom")<.5 && low.grade10()<best.grade10(),"top");
        check(high.wishes().get("footroom")<.5 && high.grade10()<best.grade10(),"bottom");
        check(edge.wishes().get("margin")<.5 && edge.grade10()<best.grade10(),"side");
        for (var clipped:List.of(low,high,edge)) check(clipped.grade10()<4,"clipping must survive smoothing");
        // At this pitch the head clears the right edge, but the nearer foot does not.
        var side=List.of(new Subject("side",Role.LEAD,2.05f,0,0,1.8f,.3f,0,1));
        var tilted=cam.grade(0,-1,3,0,1,0,side,full,null);
        var medium=cam.grade(0,-1,3,0,1,0,side,Brief.of(Size.MEDIUM,Angle.FRONT),null);
        check(tilted.wishes().get("margin")<.25 && medium.wishes().get("margin")>.9,"perspective crop");
        check(!medium.wishes().containsKey("footroom"),"medium crop");
        check(Review.rejection(4.96,6,0)!=null,"rounding");
        check(Review.rejection(8,4.9f,.05f)!=null,"sustained fault");
        check(Review.rejection(5,5,.25f)==null,"boundary");
        check(Review.rejection(8,7,.26f)!=null,"too many weak frames");
        check(Review.rejection(Double.NaN,7,0)!=null,"invalid");
        var close=cam.grade(0,1,3,0,1,0,cast,Brief.of(Size.CLOSE,Angle.FRONT),null);
        check(!close.wishes().containsKey("footroom"),"intentional crop");
        var image=new BufferedImage(320,180,BufferedImage.TYPE_INT_RGB);
        check(Review.exposure(image).grade()==0,"black");
        for (int y=0;y<180;y++) for(int x=0;x<320;x++) image.setRGB(x,y,(32+x/2)*0x010101);
        check(Review.exposure(image).grade()==5,"tonal separation");
        for (int y=0;y<180;y++) for(int x=0;x<320;x++) image.setRGB(x,y,x<160?0:0xffffff);
        check(Review.exposure(image).grade()==0,"clipping");
        System.out.printf("PASS full %.2f/10, top %.2f, bottom %.2f, side %.2f, close crop and exposure%n",
                best.grade10(),low.grade10(),high.grade10(),edge.grade10());
    }
}
