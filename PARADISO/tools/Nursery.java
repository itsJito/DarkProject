package dark.paradiso;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.geom.Path2D;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import javax.imageio.ImageIO;
import static dark.paradiso.IslandFlora.Kind;

/** Orthographic studio card for spotting holes, brittle silhouettes and lost details at the first LOD change. */
public final class Nursery {
    record Face(Path2D.Float triangle, Color color, float depth) {}

    static void draw(Graphics2D g, float[] mesh, int cx, int base, float scale) {
        var faces=new ArrayList<Face>();
        for (int i=0;i<mesh.length;i+=30) {
            var path=new Path2D.Float();
            float depth=0;
            for (int j=i;j<i+30;j+=10) {
                float x=.8f*mesh[j]+.6f*mesh[j+2], z=.8f*mesh[j+2]-.6f*mesh[j];
                float y=mesh[j+1]-.14f*z;
                if (j==i) path.moveTo(cx+x*scale,base-y*scale);
                else path.lineTo(cx+x*scale,base-y*scale);
                depth+=z+.14f*mesh[j+1];
            }
            float light=.82f+.31f*(.74f*mesh[i+4]+.67f*mesh[i+5]);
            Color c=new Color(Math.min(1,mesh[i+6]*light),Math.min(1,mesh[i+7]*light),Math.min(1,mesh[i+8]*light));
            faces.add(new Face(path,c,depth));
        }
        faces.sort(Comparator.comparingDouble(Face::depth));
        for (var f:faces) {
            g.setColor(f.color);
            g.fill(f.triangle);
        }
    }

    public static void main(String[] args) throws Exception {
        int w=540,h=290;
        var page=new BufferedImage(w*2,h*7+100,BufferedImage.TYPE_INT_RGB);
        var g=page.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x173A38));
        g.fillRect(0,0,page.getWidth(),page.getHeight());
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif",Font.BOLD,28));
        g.drawString("PARADISO   /   The island nursery",26,42);
        g.setFont(new Font("SansSerif",Font.PLAIN,17));
        g.drawString("Near and middle distance  /  Each pair shares a scale  /  Studio projection  /  Leslie Mills, South  0.0.2.4",26,76);
        for (Kind k:Kind.values()) {
            int x=k.ordinal()%2*w,y=100+k.ordinal()/2*h;
            g.setColor(new Color(0xF3F2E9));
            g.fillRect(x+1,y+1,w-2,h-2);
            g.setColor(new Color(0x173A38));
            g.setFont(new Font("SansSerif",Font.BOLD,16));
            float scale=1000;
            var models=new float[][]{IslandPlants.mesh(k,0),IslandPlants.mesh(k,1)};
            for (var m:models) for (int i=0;i<m.length;i+=10) {
                float radius=(float)Math.hypot(m[i],m[i+2]);
                scale=Math.min(scale,Math.min(116/radius,196/(Math.max(0,m[i+1])+.14f*radius)));
            }
            g.drawString(k.name().replace('_',' '),x+23,y+28);
            g.setClip(x,y+33,w,220);
            draw(g,models[0],x+135,y+234,scale);
            draw(g,models[1],x+405,y+234,scale);
            g.setClip(null);
            g.setColor(new Color(0x476B60));
            g.setFont(new Font("SansSerif",Font.PLAIN,15));
            g.drawString("Near    "+models[0].length/30+" triangles",x+60,y+272);
            g.drawString("Middle    "+models[1].length/30+" triangles",x+327,y+272);
        }
        g.dispose();
        ImageIO.write(page,"png",Path.of(args[0]).toFile());
    }
}

