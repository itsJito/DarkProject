package dark.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

/** Nine classes, nine boxes, and nothing borrows out of anybody else's. */
class AmmoTest {
    @Test void everyClassHasItsOwnRounds() {
        assertEquals("knife", CityItems.KNIFE.id);   // wakes the catalogue up
        Map<Guns.GunClass, Set<String>> by = new EnumMap<>(Guns.GunClass.class);
        for (Guns.Model m : Guns.MODELS.values()) { assertNotNull(m.ammo(), m.id()); by.computeIfAbsent(m.cls(), k -> new TreeSet<>()).add(m.ammo().id); }
        assertEquals(27, Guns.MODELS.size());
        Set<String> all = new TreeSet<>();
        for (var e : by.entrySet()) { assertEquals(1, e.getValue().size(), e.toString()); all.addAll(e.getValue()); }
        assertEquals(new TreeSet<>(CityItems.AMMO), all);
        for (String id : all) assertNotEquals("rounds", dark.law.Forensics.words(id), id);
    }
}
