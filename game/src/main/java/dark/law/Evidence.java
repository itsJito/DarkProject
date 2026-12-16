package dark.law;

import dark.City;
import dark.item.CityItems;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.item.ItemStack;
import rpg.objects.Container;

/**
 * Evidence custody (GDD 6.2, 6.3): what an arrest seizes - contraband (goods with no paperwork) and firearms the arrested
 * person does not own - goes into the station's evidence locker as a recorded transfer, never into an officer's pocket.
 */
public final class Evidence {
    private Evidence() {}

    public static Container locker(Rpg g) {
        for (var o : g.objects.all()) if (o instanceof Container c && "evidence".equals(c.def)) return c;
        float[] at = DevCity.place("police").point("evidence");
        Container c = g.objects.add(new Container(g.state.newEntityId(), "evidence", "Evidence lockers", "vault", at[0], DevCity.FLOOR, at[2], 100, 0));
        c.locked = true;
        return c;
    }

    /** Moves what is seized out of an arrested person's held possessions into evidence; returns how many stacks. */
    public static int seize(Rpg g, City city, Container held) {
        if (held == null) return 0;
        Container ev = locker(g);
        int n = 0;
        for (int i = 0; i < held.contents.size(); i++) {
            ItemStack s = held.contents.get(i);
            if (s == null) continue;
            boolean contraband = s.def == CityItems.HOT_GOODS || s.stolen || city.market.commodity(s.def);
            boolean unownedGun = CityItems.firearm(s.def) && !city.loadout.owns(city.me, s);
            if (!contraband && !unownedGun) continue;
            held.contents.set(i, null);
            city.market.seized(s.def, s.amount);
            if (!ev.contents.add(s)) g.state.burn(s.def, s.amount);
            g.state.commit("EvidenceSeized", 0, city.me, DevCity.CITY, 0, s.amount + " " + s.def.name + (contraband ? " (contraband)" : " (not the arrested person's)"));
            n++;
        }
        return n;
    }
}
