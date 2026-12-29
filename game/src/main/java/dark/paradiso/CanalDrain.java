package dark.paradiso;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import rpg.render.Meshes;

/** Provisional buried drainage reservations. The open water and its collision
 * end at the screens. Phase 2 owns detailed invert grades under the streets. */
record CanalDrain(Island.Point inlet, Island.Point outlet, double level, double ux, double uz) {
    static List<CanalDrain> routes(Island map) {
        var drains=new ArrayList<CanalDrain>();
        for (var c:map.channels) if (c.canal()) {
            for (int i:new int[]{0,c.path().length-1}) {
                var a=c.path()[i];
                var b=c.path()[i==0?1:i-1];
                double len=Math.hypot(b.x()-a.x(),b.z()-a.z());
                double land=a.z(),sea=map.terrain.z0+map.terrain.depth;
                for (int j=0;j<24;j++) {
                    double z=(land+sea)/2;
                    if (map.coast.contains(a.x(),z)) land=z;
                    else sea=z;
                }
                drains.add(new CanalDrain(a,new Island.Point(a.x(),sea),c.levels()[i],
                        (b.x()-a.x())/len,(b.z()-a.z())/len));
            }
        }
        return drains;
    }

    void geometry(FloatBuffer v,IntBuffer indices) {
        // Set the grate behind the last wet sample, leaving the approach open.
        portal(v,indices,new Island.Point(inlet.x()-1.5*ux,inlet.z()-1.5*uz),level,ux,uz,1);
        portal(v,indices,outlet,Island.SEA,0,1,.72);
    }

    // Twin screened bays with a projecting coping, recessed ironwork and
    // stepped wing walls. Local +Z faces the water.
    private static void portal(FloatBuffer v,IntBuffer indices,Island.Point p,double y,
                               double dx,double dz,double scale) {
        var m=new Meshes.Boxes();
        m.rgb(0,-.65f,-.33f,11,4.6f,.74f,0x525650);
        m.rgb(0,1.67f,.32f,11.6f,.34f,2.28f,0x979280);
        for (int i=-1;i<=1;i++) m.rgb(i*5,-.74f,.61f,.83f,4.5f,1.45f,0x726f61);
        for (int side:new int[]{-1,1}) {
            m.rgb(side*2.5f,-.25f,1.06f,4.25f,3.48f,.15f,0x16252a);
            for (int j=0;j<12;j++) m.rgb(side*(.62f+j*.34f),-.22f,1.27f,.084f,3.5f,.11f,0x49483c);
            m.rgb(side*2.5f,.68f,1.36f,4.21f,.12f,.15f,0x574d3c);
            for (int j=0;j<3;j++) m.rgb(side*5.14f,-1-j*.14f,1.93f+j*1.17f,.66f,4.5f-j*.32f,1.18f,0x79796c);
        }
        float[] mesh=m.vertices();
        for (int i=0;i<mesh.length;i+=10) {
            indices.put(v.position()/10);
            v.put((float)(p.x()+scale*(dz*mesh[i]+dx*mesh[i+2]))).put((float)(y+scale*mesh[i+1]))
                    .put((float)(p.z()+scale*(dz*mesh[i+2]-dx*mesh[i])));
            v.put((float)(dz*mesh[i+7]+dx*mesh[i+9])).put(mesh[i+8]).put((float)(dz*mesh[i+9]-dx*mesh[i+7]));
            v.put(mesh[i+3]).put(mesh[i+4]).put(mesh[i+5]).put(1);
        }
    }
}
