package dark.world;

import dark.item.CityItems;
import java.util.HashMap;
import java.util.Map;
import rpg.Ids;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.item.Items;
import rpg.objects.Container;
import rpg.objects.Door;
import rpg.objects.Furniture;

/**
 * DevCity's fixtures, made where the map laid them out (DevCity.PLACES): every door (the units' locked with their own
 * keys, the homes' with their residents', the cell doors registered with the jail), every piece of furniture, and the
 * service points the city's systems hang on furniture (dark.Services binds them once the city exists). Numbered in
 * DevCity's own id band so a save finds each one again.
 */
public final class CityFixtures {
    private CityFixtures() {}

    /** Every fixture by place and name ("store/Store counter"), for the services to bind. */
    public static final Map<String, Furniture> FURNITURE = new HashMap<>();
    public static final Map<String, Door> DOORS = new HashMap<>();
    /** The units' keys, by unit id. */
    public static final Map<String, ItemDef> KEYS = new HashMap<>();

    public static void build(Rpg g) {
        CityItems.init();
        FURNITURE.clear(); DOORS.clear(); Placing.LOOKS.clear(); Placing.turned = 0;
        long id = Ids.CITY_FIXTURES;
        long extra=Ids.CITY_FIXTURES+100_000, mess=Ids.CITY_FIXTURES+185_000, late=Ids.CITY_FIXTURES+191_000;   // the mess came late: numbers of its own, or every chair after it swaps places in an old save
        for (DevCity.Place p : DevCity.PLACES) {
            g.loadingStep();
            for (DevCity.DoorSpec d : p.doors) {
                ItemDef key = null;
                boolean unit = p.use == DevCity.Use.UNIT || p.use == DevCity.Use.COMMERCIAL && d.name().startsWith("Storefront");
                if (unit) key = KEYS.computeIfAbsent(p.id, k -> keyFor(p));
                boolean cell = d.name().startsWith("Cell ");
                String name = !cell ? d.name() : p.id.equals("prison") ? "State Prison " + d.name().toLowerCase() : d.name().equals("Cell 1 door") ? DevCity.CITY + " cell door" : d.name();
                Door door = new Door(p.extension ? extra++ : id++, name, d.cells(), d.locked(), key, unit ? 30 : cell ? 60 : 20, 0, d.floor());
                // The public entrance owns its sign. Interior doors and loading bays stay unmarked.
                if (d == p.doors.get(0)) door.fascia = frontage(p, door);
                g.objects.add(door);
                door.spawn(g);
                DOORS.put(p.id + "/" + d.name(), door);
                if (cell) g.objects.addJailDoor(door);
            }
            for (DevCity.Furnish f : p.furniture) {
                Furniture.Kind kind;
                try { kind = Furniture.Kind.valueOf(f.kind()); } catch (IllegalArgumentException e) { continue; }
                Furniture fu = new Furniture(f.late() ? late++ : p.id.equals("military") ? mess++ : p.extension ? extra++ : id++, kind, f.x0(), f.z0(), f.x1(), f.z1(), f.h(), Placing.facing(g, p, f, kind), 0, false, f.floor());
                float[] look = Placing.look(p, f, kind); if (look != null) Placing.LOOKS.put(fu, look);
                fu.name = f.name();
                g.objects.add(fu);
                g.objects.furniture.add(fu);
                fu.place(g, true);
                FURNITURE.put(p.id + "/" + f.name(), fu);
                FURNITURE.putIfAbsent(p.id + "/" + f.name() + "#" + f.x0() + "," + f.z0(), fu);
            }
        }
        // the plaza's street ATM and notice board: free-standing pieces of their own
        var plaza = DevCity.place("plaza");
        float[] atm = plaza.point("atm"), notice = plaza.point("notice");
        Furniture a = new Furniture(id++, Furniture.Kind.DISPLAY_CABINET, (int) atm[0], (int) atm[2], (int) atm[0], (int) atm[2], 2, 3, 3, false, DevCity.FLOOR);
        a.name = "ATM"; g.objects.add(a); g.objects.furniture.add(a); a.place(g, true); FURNITURE.put("plaza/ATM", a);
        Furniture n = new Furniture(id++, Furniture.Kind.NOTICE_BOARD, (int) notice[0], (int) notice[2], (int) notice[0], (int) notice[2], 2, 2, 0, false, DevCity.FLOOR);
        n.name = "Notice board"; g.objects.add(n); g.objects.furniture.add(n); n.place(g, true); FURNITURE.put("plaza/Notice board", n);
        // the store's own ATM by its door, the police front desk's report book, the hospital's reception
        var store = DevCity.place("store");
        float[] satm = store.point("atm");
        Furniture sa = new Furniture(id++, Furniture.Kind.DISPLAY_CABINET, (int) satm[0], (int) satm[2], (int) satm[0], (int) satm[2], 2, Placing.facing(g, Furniture.Kind.DISPLAY_CABINET, (int) satm[0], (int) satm[2], DevCity.FLOOR, 2), 3, false, DevCity.FLOOR);
        sa.name = "ATM"; g.objects.add(sa); g.objects.furniture.add(sa); sa.place(g, true); FURNITURE.put("store/ATM", sa);
        // the maintenance hatch at the back of the jail's common area (the designed way out)
        var police = DevCity.place("police");
        float[] h = police.point("hatch");
        Furniture hatch = new Furniture(id++, Furniture.Kind.PAINTING, (int) Math.floor(h[0]) - 1, (int) Math.floor(h[2]), (int) Math.floor(h[0]) - 1, (int) Math.floor(h[2]), 1, 1, 0, false, DevCity.FLOOR);
        hatch.name = "Maintenance hatch"; g.objects.add(hatch); g.objects.furniture.add(hatch); hatch.place(g, true); FURNITURE.put("police/Maintenance hatch", hatch);
        // the units' lockers: a container behind each "Storage locker" piece (its contents survive any change of tenant)
        for (DevCity.Place p : DevCity.PLACES) if (p.use == DevCity.Use.UNIT || p.use == DevCity.Use.COMMERCIAL) {
            float[] at = p.has("locker") ? p.point("locker") : p.point("counter");
            Container c = new Container(id++, "unit_locker", p.name + " locker", "vault", at[0], at[1], at[2], 80, 0);
            c.locked = true;
            g.objects.add(c);
            var u = g.city == null ? null : g.city.leases.register(p.id, p.name, p.use == DevCity.Use.UNIT);
            if (u != null) {
                u.locker = c;
                u.key = KEYS.get(p.id);
                u.door = DOORS.values().stream().filter(dd -> dd.name.equals(p.name + " door") || dd.name.equals("Storefront door") && p.use == DevCity.Use.COMMERCIAL).findFirst().orElse(null);
                u.bed = FURNITURE.get(p.id + "/Bed");
                u.wardrobe = FURNITURE.get(p.id + "/Wardrobe");
                u.spawn = p.has("spawn") ? p.point("spawn") : p.has("manage") ? p.point("manage") : null;
            }
        }
        // the world's rays and lines of sight, and the routes, know every door (gamefixes: AI saw through shut doors - the
        // city's doors were never handed to the voxel world, so every sight line passed their leaves as if open)
        // building security: cameras, footage computers and panels, numbered after every other fixture
        Interiors.install(g);
        DevCity.Place bank = DevCity.placeOrNull("bank");
        if (bank != null) {
            float[] c = bank.point("counter");
            int x = (int) c[0], z = (int) c[2];
            Furniture f = new Furniture(Ids.CITY_FIXTURES + 190_000, Furniture.Kind.COUNTER, x, z, x + 5, z, 1, bank.point("customer")[2] > z ? 2 : 0, 0, false, DevCity.FLOOR);
            f.name = "Bank counter"; g.objects.add(f); g.objects.furniture.add(f); f.place(g, true); FURNITURE.put("bank/Bank counter", f);
        }
        SmartFixtures.install(g);
        Homes.install(g);
        dark.property.Storage.install(g);
        dark.property.Security.install(g);
        Streets.install(g);
        g.objects.registerDoors();
        System.out.printf("[Load] DevCity fixtures: %d doors, %d pieces of furniture%n", DOORS.size(), FURNITURE.size());
    }

    /** Howard: when they'll serve you. Saves rattling the handle at breakfast. */
    private static String opening(DevCity.Place p) {
        if (!java.util.Set.of("store", "diner", "restaurant", "clothing", "gunstore", "jeweler").contains(p.id)) return null;
        double[] h = dark.econ.Trade.hours(p.id); return String.format("OPEN %d:%02d-%d:%02d", (int) h[0], Math.round(h[0] % 1 * 60), (int) h[1], Math.round(h[1] % 1 * 60));
    }
    private static Door.Fascia frontage(DevCity.Place p, Door door) {
        int color = p == DevCity.placeOrNull("bank") ? 0x1F4B3A : switch (p.use) {
            case STORE, SHOP -> 0x175852;
            case CLOTHING -> 0x653D54;
            case RESTAURANT, DINER -> 0x943D30;
            case POLICE -> 0x263E60;
            case HOSPITAL -> 0x196675;
            case GUNSTORE -> 0x46493F;
            default -> 0;
        };
        if (color == 0) return null;
        float yaw, clearance;
        if ((int)door.x == p.x0 || (int)door.x == p.x1) {
            yaw = (int)door.x == p.x0 ? 1.5707964f : -1.5707964f;
            clearance = Math.min(door.z - p.z0, p.z1 + 1 - door.z);
        } else if ((int)door.z == p.z0 || (int)door.z == p.z1) {
            yaw = (int)door.z == p.z0 ? 0 : (float)Math.PI;
            clearance = Math.min(door.x - p.x0, p.x1 + 1 - door.x);
        } else return null;
        float width = Math.min(2 * clearance - 0.3f, Math.clamp(p.name.length() * 0.53f, 4, 10));
        return width < 3 ? null : new Door.Fascia(p.name, yaw, width, color, opening(p));
    }

    /** A unit's own key (one per unit, registered as an item so it can be carried, stored and taken back). */
    static ItemDef keyFor(DevCity.Place p) {
        String id = "key_" + p.id;
        ItemDef k = Items.find(id);
        if (k != null) return k;
        k = new ItemDef(id, p.name + " key");
        k.value = 0; k.color = 0xC8A040; k.examine = "The key to " + p.name + ".";
        return Items.register(k);
    }
}
