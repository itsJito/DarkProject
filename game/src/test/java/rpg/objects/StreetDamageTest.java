package rpg.objects;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import rpg.objects.Furniture.Kind;
import rpg.item.ItemDef.DamageType;
import rpg.render.Props;

class StreetDamageTest {
    @Test void allStreetModelsHaveFiniteSurfacesAndDifferentResponses() {
        int count=0;
        for(Kind k:Kind.values()) {
            if(k.failure==null) continue;
            count++;
            var model=Props.furniture(k,k.span,1,k.height,0);
            var damage=new StreetDamage();
            float[] p={0,.7f,0}, v={0,0,1};
            assertFalse(damage.hit(k,p,v,10,DamageType.PIERCE));
            assertEquals(0,damage.stress);
            assertTrue(damage.hit(k,p,v,500,DamageType.BLUNT),k.name());
            int vertices=0;
            for(var layer:model) {
                float[] mesh=damage.mesh(k,layer.boxes().vertices());
                for(float value:mesh) assertTrue(Float.isFinite(value),k.name());
                vertices+=mesh.length/10;
            }
            assertTrue(vertices>100,k.name());
        }
        assertEquals(18,count);
    }

    @Test void sheetMetalDentsLocallyAndPiercingDoesNotToppleIt() {
        var d=new StreetDamage();
        float[] p={0,.7f,-.36f},v={0,0,1};
        for(int i=0;i<20;i++) assertFalse(d.hit(Kind.DUMPSTER,p,v,55,DamageType.PIERCE));
        assertFalse(d.hit(Kind.DUMPSTER,p,v,35,DamageType.BLUNT));
        var src=Props.furniture(Kind.DUMPSTER,2,1,2,0)[0].boxes().vertices();
        float[] mesh=d.mesh(Kind.DUMPSTER,src);
        boolean dent=false;
        for(int i=0;i<mesh.length;i+=10) {
            if(Math.abs(mesh[i])<.1 && Math.abs(mesh[i+1]-.7)<.1 && mesh[i+2]<0 && mesh[i+2]>-.25) dent=true;
            if(mesh[i]>.8) assertTrue(Math.abs(mesh[i+2])<=.405f);
        }
        assertTrue(dent);
    }
}
