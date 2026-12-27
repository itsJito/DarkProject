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
        check(best.grade5()>=3.5f && best.grade5()<=5 && best.grade5()==5*best.score(),"scale");
        check(low.wishes().get("headroom")<.5 && low.grade5()<best.grade5(),"top");
        check(high.wishes().get("footroom")<.5 && high.grade5()<best.grade5(),"bottom");
        check(edge.wishes().get("margin")<.5 && edge.grade5()<best.grade5(),"side");
        var close=cam.grade(0,1,3,0,1,0,cast,Brief.of(Size.CLOSE,Angle.FRONT),null);
        check(!close.wishes().containsKey("footroom"),"intentional crop");
        var image=new BufferedImage(320,180,BufferedImage.TYPE_INT_RGB);
        check(Review.exposure(image).grade()==0,"black");
        for (int y=0;y<180;y++) for(int x=0;x<320;x++) image.setRGB(x,y,(32+x/2)*0x010101);
        check(Review.exposure(image).grade()==5,"tonal separation");
        for (int y=0;y<180;y++) for(int x=0;x<320;x++) image.setRGB(x,y,x<160?0:0xffffff);
        check(Review.exposure(image).grade()==0,"clipping");
        System.out.printf("PASS full %.2f/5, top %.2f, bottom %.2f, side %.2f, close crop and exposure%n",
                best.grade5(),low.grade5(),high.grade5(),edge.grade5());
    }
}
