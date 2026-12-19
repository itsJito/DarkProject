package dark.econ;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import rpg.item.*;
import rpg.render.*;
import astratto.voxel.VoxRaster;

class DrugTest {
    @Test void variantsAndRoundTrips() throws Exception {
        var image=new java.awt.image.BufferedImage(8*88,6*88,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var hashes=new HashSet<Integer>();
        for(Drug drug:Drug.values()) {
            int row=drug.ordinal();
            var def=Items.register(new ItemDef("package_"+(char)('a'+row),drug.name()));
            def.stackable=true;
            def.color=new int[]{0x7eaf55,0xed843d,0x5ebbd5,0xec649a,0xb5cddd,0xb18e72}[row];
            for(String f:List.of("independent","crew","mafia")) for(int i=0;i<8;i++) {
                int units=(row==0?new int[]{1,12,80,300}:new int[]{1,5,20,40})[i%4];
                var lot=Drug.lot(def,units,f);
                if(i>=4) Drug.toggle(lot);
                var saved=ItemIO.stack((Object)ItemIO.stack(lot));
                assertTrue(lot.sameKind(saved));
                assertEquals(units,saved.amount);
                assertEquals(1<<(i%4),drug.multiplier(units));
                var model=ItemModels.of(DrugModels.look(saved)).vox();
                assertTrue(hashes.add(Arrays.hashCode(model.col)),drug.describe(saved)+" "+drug);
                if(f.equals("crew")) {
                    int[] pixels=VoxRaster.render(model,88,88,.55f,.5f,0,.86f,true);
                    for(int j=0;j<pixels.length;j++) if(pixels[j]==0) pixels[j]=0x17202b;
                    image.setRGB(i*88,row*88,88,88,pixels,0,88);
                }
                Drug.toggle(saved);
                assertFalse(lot.sameKind(saved));
            }
        }
        assertEquals(144,hashes.size());
        javax.imageio.ImageIO.write(image,"png",new java.io.File("build/drug-variants.png"));
    }
    @Test void repeatedSplits() {
        Random rng=new Random(1800);
        for(Drug drug:Drug.values()) {
            var def=new ItemDef("package_"+(char)('a'+drug.ordinal()),drug.name());
            def.stackable=true;
            var inv=new Inventory(8,8);
            for(String f:List.of("independent","crew","mafia")) assertTrue(inv.add(Drug.lot(def,10,f)));
            for(int k=0;k<2000;k++) {
                var parts=inv.remove(def,1+rng.nextInt(30));
                for(var s:parts) { if(rng.nextBoolean()) Drug.toggle(s); assertTrue(inv.add(s)); }
                assertEquals(30,inv.count(def));
                for(var grade:Drug.Grade.values()) assertEquals(10,inv.stacks().stream().filter(s->Drug.grade(s)==grade).mapToInt(s->s.amount).sum());
            }
        }
    }
    @Test void expansionAndShrink() {
        ItemDef pills=new ItemDef("package_b","Pills"); pills.stackable=true;
        Inventory inv=new Inventory(2,2);
        assertTrue(inv.add(new ItemStack(pills,5)));
        assertEquals(3,inv.freeSlots());
        assertTrue(inv.add(new ItemStack(pills,15)));
        assertEquals(2,inv.freeSlots());
        assertTrue(inv.add(new ItemStack(pills,1)));
        assertEquals(0,inv.freeSlots());
        assertFalse(inv.add(new ItemStack(pills,20)));
        assertEquals(21,inv.count(pills));
        inv.take(0,16);
        assertEquals(3,inv.freeSlots());
        inv.remove(pills,5);
        assertEquals(4,inv.freeSlots());
        Inventory big=new Inventory(4,2);
        assertTrue(big.add(new ItemStack(pills,80)));
        assertEquals(2,big.stacks().size());
        assertEquals(0,big.freeSlots());
    }
    @Test void reports() {
        for(String kind:List.of("DEALING","POSSESSION"))
            assertTrue(new rpg.ai.Memory(kind,1,0,"city",0,1,"witnessed",12,50,"").pendingReport());
    }
}
