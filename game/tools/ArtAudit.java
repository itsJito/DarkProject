package rpg.world;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import rpg.render.*;
import rpg.actor.Appearance;
public class ArtAudit {
    public static void main(String[] args) throws Exception {
        int t=Blocks.TEX, cols=12, n=Blocks.LAYERS;
        BufferedImage atlas=new BufferedImage(cols*t,((n+cols-1)/cols)*t,BufferedImage.TYPE_INT_ARGB);
        for(int i=0;i<n;i++){
            int[][] pixels=Blocks.layer(i);
            if(pixels==null) {System.out.println("No raster "+i);continue;}
            if(pixels.length!=4096) throw new AssertionError(i);
            for(int j=0;j<pixels.length;j++){
                int[] c=pixels[j];
                atlas.setRGB(i%cols*t+j%t,i/cols*t+j/t,c[3]<<24|c[0]<<16|c[1]<<8|c[2]);
            }
        }
        javax.imageio.ImageIO.write(atlas,"png",new java.io.File("build/materials-fit.png"));
        int count=0;
        for(int rig=0;rig<6;rig++) for(int hair=0;hair<16;hair++)
        for(int hat=0;hat<5;hat++) for(int mask=0;mask<3;mask++) for(int eyes=0;eyes<2;eyes++){
            Appearance a=new Appearance();
            a.female=rig>2; a.bodyType=rig%3; a.hair=hair; a.beard=a.female?0:hair;
            a.hat=hat;a.mask=mask;a.glasses=eyes;
            a.top=count%Appearance.TOPS; a.bottom=count%Appearance.BOTTOMS;
            a.outer=count%3; a.shoes=count%Appearance.SHOES;
            Appearance b=Appearance.fromArray(a.toArray());
            if(!Arrays.equals(a.toArray(),b.toArray())) throw new AssertionError("restore "+count);
            Skin skin=Skin.paint(a,null);
            if(!Arrays.equals(skin.px,Skin.paint(b,null).px)) throw new AssertionError("paint "+count);
            CharModel model=CharModel.build(skin);
            for(float[][] layer:new float[][][]{model.base,model.outer}) for(float[] vs:layer)
                for(float v:vs) if(!Float.isFinite(v)) throw new AssertionError("mesh "+count);
            count++;
        }
        System.out.println(count+" appearance round trips and finite body meshes passed");
    }
}

