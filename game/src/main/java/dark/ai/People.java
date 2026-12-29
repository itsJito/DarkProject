package dark.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.Items;
import rpg.skill.Skill;
import rpg.world.Places;

/**
 * The kinds of people the city can make on demand - the developer console's 'spawn' and the random events (a mugger
 * walking up out of the dark) both come here, so a person made either way is dressed, armed, paid and walks the same as
 * the city's own residents of that kind.
 */
public final class People {
    private People() {}

    /**
     * The kinds of people 'spawn' makes (DarkProject): who they are, what they wear and carry, and how they behave, the
     * same as the city's own residents of that kind.
     */
    public enum Kind {
        CIVILIAN("a local in everyday clothes"), TOURIST("a visitor in holiday clothes"), VAGRANT("someone sleeping rough"),
        POLICE("a sworn officer of the local department, armed"), SWAT("a tactical officer with a carbine"),
        MEDIC("a medical responder"), SOLDIER("a soldier in field gear with a rifle"),
        MAFIA("a Family associate with a pistol"), DEMONIOS("one of Los Demonios, in yellow, armed"), KINFOLK("one of the Kinfolk Nation, in dark purple, armed"), YAKUZA("a Yakuza associate in a dark suit, armed"),
        HUSTLER("an independent street criminal"),
        MUGGER("a street robber with a knife, after you"), BERSERKER("an angry gunman who attacks whoever is nearest");
        public final String what;
        Kind(String what) { this.what = what; }
    }

    // Common first names in Jacksonville's historical Police Officer roll.
    private static final String[] FIRST = {"William","Robert","John","James","Michael","David","Donald","Thomas",
            "Ronald","Kenneth","George","Richard","Charles","Jack","Jerry","Larry","Walter","Stephen","Joseph","Edward"};
    private static final String[] LAST = {"Smith","Johnson","Brown","Davis","Miller","Wilson","Moore","Taylor",
            "Jackson","Martin","Lee","Garcia","Clark","Lewis","Walker","Hall","Allen","Young","King","Wright",
            "Murphy","Kelly","Reyes","Campbell","Anderson","Baker","Harris","Hill","Williams","Jones","Scott","Torres"};

    static long identitySeed(Rpg g,long id) {
        return g.profile==null ? id : id ^ (g.profile.populationSeed<<20);
    }
    static boolean officerFemale(Rpg g,long id) { return g.roll(identitySeed(g,id),7)<.10; }

    static String officerName(long id, boolean female) {
        var rng = new java.util.SplittableRandom(id);
        return (female ? rpg.ai.Names.drawn(id,true) : FIRST[rng.nextInt(FIRST.length)]) + " " + LAST[rng.nextInt(LAST.length)];
    }

    /** The names of every kind, lower case. */
    public static List<String> names() {
        List<String> l = new ArrayList<>();
        for (Kind k : Kind.values()) l.add(k.name().toLowerCase(Locale.ROOT));
        return l;
    }
    /** Every kind and what it is, for a listing. */
    public static String help() {
        StringBuilder b = new StringBuilder();
        for (Kind k : Kind.values()) b.append(b.length() == 0 ? "" : "; ").append(k.name().toLowerCase(Locale.ROOT)).append(" - ").append(k.what);
        return b.toString();
    }

    /**
     * A person of a kind, made where asked: dressed and armed as that kind of person is in the city, at a fitting level
     * (or the one asked for), under the jurisdiction of the ground. Null: no such kind, or no city to put them in.
     */
    public static Npc make(Rpg g, Kind kind, float x, float z, int level) {
        if (kind == null || g.city == null) return null;
        var city = g.city;
        Npc.Role role = switch (kind) {
            case POLICE, SWAT -> Npc.Role.OFFICER;
            case MEDIC -> Npc.Role.MEDIC;
            case VAGRANT -> Npc.Role.VAGRANT;
            case MUGGER -> Npc.Role.MUGGER;
            default -> Npc.Role.CITIZEN;
        };
        String juris = Places.jurisdiction(x, z);
        boolean town = dark.world.DevCity.TOWN.equals(juris);
        String title = switch (kind) {
            case CIVILIAN -> "Local"; case TOURIST -> "Tourist"; case VAGRANT -> "Vagrant";
            case POLICE -> town ? "Town officer" : "Police officer"; case SWAT -> "Tactical officer"; case MEDIC -> "Medic";
            case SOLDIER -> "Private"; case MAFIA -> "Family associate"; case HUSTLER -> "Street hustler";
            case DEMONIOS -> "Demonios chequeo"; case KINFOLK -> "Kinfolk BG"; case YAKUZA -> "Yakuza associate";
            case MUGGER -> "Mugger"; case BERSERKER -> "Gunman";
        };
        long nid = g.state.newEntityId();
        boolean officer = kind == Kind.POLICE || kind == Kind.SWAT;
        boolean female = officer ? officerFemale(g,nid) : g.roll(nid,7)<.40;
        long seed = identitySeed(g,nid);
        var gang = gang(kind);
        String name = gang != null ? GangStyle.name(gang,seed,female) : kind == Kind.MAFIA ? FamilyStyle.name(seed,female) : kind == Kind.YAKUZA ? YakuzaStyle.name(seed,female)
                : officer ? officerName(seed,female) : rpg.ai.Names.drawn(nid, female);
        Npc n = g.ai.addPerson(nid, name, role, gang != null ? GangStyle.title(gang,seed) : title, x, z, seed);
        if (n.look.female != female) { n.look = rpg.actor.Appearance.of(rpg.ai.AiSystem.group(role), identitySeed(g,nid), female); n.fitBody(); }
        if (kind == Kind.MAFIA) FamilyStyle.style(n.look,seed);
        if (kind == Kind.YAKUZA) YakuzaStyle.style(n.look,seed);
        if (gang != null) GangStyle.style(gang,n.look,seed);
        int lv = level > 0 ? Math.min(99, level) : switch (kind) {
            case SWAT -> 45; case SOLDIER -> 38; case POLICE -> 30; case BERSERKER -> 28; case MAFIA -> 22; case YAKUZA -> 24; case DEMONIOS, KINFOLK -> 20; case MUGGER, HUSTLER -> 15; default -> 1;
        };
        boolean fighter = lv > 1;
        if (fighter) for (Skill s : new Skill[]{Skill.ATTACK, Skill.STRENGTH, Skill.DEFENSE, Skill.HEALTH}) n.skills.setLevel(s, lv);
        n.homeJurisdiction = juris;
        n.postX = n.spawnX = n.dutyX = x; n.postZ = n.spawnZ = n.dutyZ = z; n.postY = rpg.world.Ground.at(x, z);
        // what they wear: the department's issue, the Family's suit, or everyday clothes from the city's catalog
        Map<String, String> on = new LinkedHashMap<>();
        var w = city.wardrobe;
        switch (kind) {
            case POLICE -> { issue(w, policePrefix(juris), on); on.putIfAbsent("shoes", "loafers_black"); }
            case SWAT -> issue(w, "swat_", on);
            case MEDIC -> { issue(w, "medical_responder_", on); on.putIfAbsent("shoes", "sneakers_white"); }
            case SOLDIER -> on.putAll(Map.of("top", "military_shirt", "legs", "military_trousers", "shoes", "military_boots", "hat", "military_helmet", "outer", "military_vest"));
            case DEMONIOS, KINFOLK -> GangStyle.dress(gang, seed, on);
            case YAKUZA -> YakuzaStyle.dress(seed, on);
            case MAFIA -> { boolean navy = (nid & 1) == 0; on.putAll(Map.of("top", "dress_shirt_white", "outer", navy ? "pinstripe_jacket_navy" : "pinstripe_jacket_charcoal", "legs", navy ? "pinstripe_trousers_navy" : "pinstripe_trousers_charcoal", "shoes", "loafers_black")); }
            default -> {
                String[] tops = switch (kind) { case VAGRANT -> new String[]{"hoodie_grey", "hoodie_black"}; case TOURIST -> new String[]{"tee_white", "polo_green", "tee_red", "shirt_blue"}; case BERSERKER, MUGGER, HUSTLER -> new String[]{"hoodie_black", "jacket_leather", "hoodie_grey"}; default -> new String[]{"tee_white", "shirt_blue", "hoodie_grey", "polo_green", "jacket_leather"}; };
                String[] legs = switch (kind) { case TOURIST -> new String[]{"shorts_navy", "chinos_tan"}; case VAGRANT, BERSERKER, MUGGER, HUSTLER -> new String[]{"jeans_black", "joggers_grey"}; default -> new String[]{"jeans_blue", "chinos_tan", "jeans_black"}; };
                String[] shoes = {"sneakers_white", "boots_brown", "loafers_black", "sneakers_red"};
                on.put("top", tops[(int) Math.floorMod(nid, tops.length)]);
                on.put("legs", legs[(int) Math.floorMod(nid >> 3, legs.length)]);
                on.put("shoes", shoes[(int) Math.floorMod(nid >> 5, shoes.length)]);
            }
        }
        on.entrySet().removeIf(e -> !w.shop.containsKey(e.getValue()) && !w.issuedDefs.containsKey(e.getValue()));
        w.dress(n, on);
        // what they carry: the service weapons, the Family's pistol, the street's knife, the gunman's guns
        switch (kind) {
            case POLICE, SWAT -> {
                var club = dark.item.CityItems.NIGHTSTICK;
                if (club != null) { n.eq.set(club.slot, new rpg.item.ItemStack(club, 1)); g.state.mint(club, 1); }
                dark.ai.PoliceArms.issue(g, n, kind == Kind.SWAT ? "tactical" : "officer");
                g.give(n, dark.item.CityItems.DONUT, 1);
            }
            case SOLDIER -> { n.soldier = true; carry(g, n, "assault_rifle", 3); }
            case MAFIA -> { if (!city.roles.join(n, dark.role.Roles.Role.MAFIA)) dark.ai.PoliceArms.arm(g, n); }
            case DEMONIOS, KINFOLK -> { int rank = GangStyle.rank(seed); if (!city.roles.join(n, gang)) GangStyle.arm(g, n, gang, rank); else if (city.roles.record(n.id, gang) != null) city.roles.record(n.id, gang).rank = rank; }
            case YAKUZA -> { city.roles.join(n, dark.role.Roles.Role.YAKUZA); YakuzaStyle.arm(g, n, 0); }
            case HUSTLER -> carry(g, n, "compact_pistol", 1);
            case MUGGER -> { ItemDef k = Items.find("knife"); if (k != null) { n.eq.set(k.slot, new rpg.item.ItemStack(k, 1)); g.state.mint(k, 1); } }
            case BERSERKER -> {
                carry(g, n, (nid & 1) == 0 ? "pistol" : "pump_shotgun", 3);
                n.berserk = true; n.hostileToPlayer = true; n.aggroRange = 30;
            }
            default -> { }
        }
        n.hostileToPlayer = n.hostileToPlayer || kind == Kind.MUGGER;
        n.gaitStyle = switch (kind) {
            case POLICE -> rpg.actor.Gait.Style.POLICE; case SWAT, SOLDIER -> rpg.actor.Gait.Style.SWAT;
            case MAFIA -> rpg.actor.Gait.Style.MAFIA; case DEMONIOS -> rpg.actor.Gait.Style.DEMONIOS; case KINFOLK -> rpg.actor.Gait.Style.KINFOLK; case YAKUZA -> rpg.actor.Gait.Style.YAKUZA;
            case HUSTLER, MUGGER, BERSERKER -> rpg.actor.Gait.Style.THUG; default -> rpg.actor.Gait.Style.CIVILIAN;
        };
        city.money.openResident(n.id, n.name);
        // a Family associate is one: on the Family's books at the bottom rank, so their own know them as one of theirs
        if (kind == Kind.MAFIA && city.roles.orgs.get("mafia") instanceof dark.role.Roles.Org fam) {
            city.roles.enrol(n.id, dark.role.Roles.Role.MAFIA, 0, fam.id);
            fam.members.add(n.id);
        }
        n.fitBody(); n.restore();
        n.yaw = (float) Math.atan2(x - g.player.x, z - g.player.z);
        g.ai.clearSpawn(n);
        g.ai.spawnBody(n);
        return n;
    }
    static dark.role.Roles.Role gang(Kind k) { return k == Kind.DEMONIOS ? dark.role.Roles.Role.DEMONIOS : k == Kind.KINFOLK ? dark.role.Roles.Role.KINFOLK : null; }
    /** Every issued garment of a department's uniform. */
    static String policePrefix(String jurisdiction) {
        if(dark.world.DevCity.TOWN.equals(jurisdiction)) return "town_police_";
        String key=jurisdiction==null?"":jurisdiction.toLowerCase(java.util.Locale.ROOT);
        return switch(key) {
            case "puerto","rockstone" -> "puerto_police_";
            case "avista","suerte" -> "avista_police_";
            case "palmera","ventura" -> "palmera_police_";
            default -> "law_enforcement_";
        };
    }

    private static void issue(dark.life.Wardrobe w, String prefix, Map<String, String> on) {
        for (var st : w.issuedDefs.values()) if (st.sku.startsWith(prefix)) on.put(st.slot, st.sku);
    }
    /** A gun into the pack, loaded, with spare boxes of its ammunition. */
    /** A gun of the city's catalogue, loaded, with boxes of its rounds. */
    public static void carry(Rpg g, Npc n, String id, int boxes) {
        ItemDef d = Items.find(id);
        var st = d == null ? null : dark.item.CityItems.GUNS.get(id);
        if (st == null) return;
        var gun = new rpg.item.ItemStack(d, 1);
        gun.charges = st.magazine(); gun.origin = g.state.newEntityId();
        if (n.store(gun)) g.state.mint(d, 1);
        if (st.ammo() != null) for (int i = 0; i < boxes; i++) if (n.store(new rpg.item.ItemStack(st.ammo(), st.ammo().box))) g.state.mint(st.ammo(), st.ammo().box);
    }
}
