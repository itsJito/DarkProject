package dark.ai;

import dark.Data;
import dark.world.DevCity;
import java.util.List;
import java.util.Map;
import rpg.Ids;
import rpg.Rpg;
import rpg.ai.AiSystem;
import rpg.ai.Npc;

/**
 * DevCity's persistent residents: twenty people from the fixture - the landlord, the store's manager and clerk,
 * the supplier, the police, the medic, the Union and the Family, the independents (a contact and two street hustlers), the shop staff and ordinary
 * neighbours - each with one primary role, a workplace, a home, a schedule and a short ambition. Their money opens in the
 * ledger when the city starts (dark.City); their role and rank are recorded in dark.role.Roles.
 */
public final class Residents {
    private Residents() {}

    /** The fixture's people by key ("landlord", "sergeant" ...) to their ids, in fixture order. */
    public static final Map<String, Long> IDS = new java.util.LinkedHashMap<>();

    public static long id(String key) { Long id = IDS.get(key); if (id == null) throw new IllegalArgumentException("no resident " + key); return id; }

    /** Posts with nobody to cover them. Take the clerk away and the shop's shut. */
    static final java.util.Set<String> SOLO = java.util.Set.of("clerk", "clerk2", "teller2", "floor", "floor2", "aisle", "cook", "teller", "medic", "dispatcher", "landlord", "deskOfficer", "guard", "intakeGuard", "host", "contact", "corner");
    record Address(DevCity.Place place,String point) {}
    static final List<Address> beds=new java.util.ArrayList<>(), jobs=new java.util.ArrayList<>();

    static void house(Npc n,Routine r,int index) {
        if(index<0 || index>=beds.size()) return;
        Address address=beds.get(index);
        r.home=address.place.id;
        r.bedName="Bed"+address.point.substring(3);
        float[] at=address.place.point(address.point);
        n.homeX=at[0]; n.homeY=at[1]; n.homeZ=at[2];
        var door=dark.world.CityFixtures.DOORS.get(r.home+"/Front door");
        if(door!=null && !door.keeps(n.id)) {
            if(door.owner==0) door.owner=n.id;
            else door.keepers.add(n.id);
        }
        var bed=dark.world.CityFixtures.FURNITURE.get(r.home+"/"+r.bedName);
        if(bed!=null) { bed.owner=n.id; bed.name=n.name.split(" ")[0]+"'s bed"; }
    }

    public static void roster(Rpg g, AiSystem ai) {
        IDS.clear();
        int previousNames=g.profile==null ? 0 : g.profile.officerNames.size();
        List<Map<String, Object>> people = Data.list(Data.root(), "residents");
        beds.clear();
        jobs.clear();
        for(var place:DevCity.PLACES) {
            if(place.use==DevCity.Use.HOME) {
                for(var point:place.points.keySet()) if(point.startsWith("bed")) beds.add(new Address(place,point));
            } else if(place.use==DevCity.Use.SHOP || place.use==DevCity.Use.OFFICE) {
                for(var point:place.points.keySet()) if(point.startsWith("desk") || point.startsWith("stock"))
                    jobs.add(new Address(place,point));
            }
        }
        int i = 0, duty = 0;
        for (Map<String, Object> p : people) {
            g.loadingStep();
            String key = Data.str(p, "key", "r" + i);
            long id = key.equals("sergeant") ? Ids.SERGEANT : key.equals("officer") ? Ids.OFFICER : Ids.CITY_PEOPLE + i;
            String[] post = Data.str(p, "post", "plaza:gather").split(":");
            DevCity.Place place = DevCity.place(post[0]);
            float[] at = place.point(post[1]);
            Npc.Role role = Npc.Role.parse(Data.str(p, "npc", "CITIZEN"), Npc.Role.CITIZEN);
            boolean generated = Data.bool(p,"generateOfficer",false) && (g.profile==null || g.profile.populationSeed!=0);
            long seed=generated ? People.identitySeed(g,g.profile==null ? id : key.hashCode()) : 3000+i*37L;
            boolean female = generated ? g.roll(seed,7)<.10 : Data.bool(p,"female",false);
            String name = Data.str(p,"name","Resident");
            if(generated) {
                name=g.profile==null ? People.officerName(seed,female) :
                        g.profile.officerNames.computeIfAbsent(key,k->{
                            long draw=seed;
                            String candidate;
                            do { candidate=People.officerName(draw++,female); }
                            while(g.profile.officerNames.containsValue(candidate));
                            return candidate;
                        });
            }
            Npc n = ai.addPerson(id,name,role,Data.str(p,"title","Resident"),at[0],at[2],seed);
            if (n.look.female != female) { n.look = rpg.actor.Appearance.of(AiSystem.group(role), seed, female); n.fitBody(); }
            if ("MAFIA".equals(Data.str(p,"role","")) && (g.profile==null || g.profile.populationSeed!=0))
                FamilyStyle.style(n.look,People.identitySeed(g,id));
            var gang = dark.role.Roles.Role.parse(Data.str(p,"role",""));
            if (gang == dark.role.Roles.Role.YAKUZA) YakuzaStyle.style(n.look, People.identitySeed(g,id));
            if (gang != null && gang.gang()) GangStyle.face(gang, n.look, People.identitySeed(g,id));
            Routine r = new Routine(key, Data.str(p, "title", "Resident"), Routine.Schedule.valueOf(Data.str(p, "schedule", "idle").toUpperCase()),
                    post[0], post[1], Data.str(p, "employer", null), Data.str(p, "trait", ""), Data.str(p, "ambition", ""));
            r.postX = at[0]; r.postY = at[1]; r.postZ = at[2];
            r.alone = SOLO.contains(post[1]);
            // Howard: the food shops turn round the clock between them. One cook doing ten hours and nobody for breakfast isn't a diner
            List<Object> rota = Data.raw(p, "rota");
            if (!rota.isEmpty()) { r.rota = rota.stream().mapToDouble(o -> ((Number) o).doubleValue()).toArray(); r.slot = (int) Data.lng(p, "slot", 0); }
            if (post[1].equals("duty")) r.watch = 1 + (duty++ & 1);   // two watches, so there's somebody in all day and nobody does twelve hours
            if (p.containsKey("pet")) r.pet = rpg.animal.Species.valueOf(Data.str(p,"pet",""));
            n.postX = at[0]; n.postZ = at[2]; n.postY = at[1];
            n.dutyX = at[0]; n.dutyZ = at[2];
            // a home of their own: a residence near the centre (a bed and a door that is theirs)
            house(n,r,i);
            n.spawnX = at[0]; n.spawnZ = at[2];
            n.homeJurisdiction = Data.str(p, "jurisdiction", DevCity.CITY);
            n.pickpocketLevel = 5;
            n.routine = r;
            n.gaitStyle = style(p, role);
            IDS.put(key, id);
            // one in four smokes, same ones every time. before this nobody with a name had a fag in the whole bloody town
            if (Math.floorMod(key.hashCode() * 31 >>> 7, 4) == 0) g.give(n, dark.item.CityItems.PACKS.get(Math.floorMod(key.hashCode(), dark.item.CityItems.PACKS.size())), 1);
            // the police carry a baton to make an arrest (tactical and reserve officers are trained harder); nobody else goes armed
            // beyond what their trade gives them
            if (role == Npc.Role.GUARD || role == Npc.Role.OFFICER) {
                int lv = key.startsWith("tactical") ? 45 : key.startsWith("reserve") ? 40 : 30;
                n.skills.setLevel(rpg.skill.Skill.ATTACK, lv); n.skills.setLevel(rpg.skill.Skill.STRENGTH, lv - 5); n.skills.setLevel(rpg.skill.Skill.DEFENSE, lv); n.skills.setLevel(rpg.skill.Skill.HEALTH, lv);
                var club = dark.item.CityItems.NIGHTSTICK;
                if (club != null) { n.eq.set(club.slot, new rpg.item.ItemStack(club, 1)); g.state.mint(club, 1); }
                // sworn officers also carry a service pistol (a sergeant a shotgun, the tactical team carbines) in the pack
                PoliceArms.issue(g, n, key);
                if (PoliceArms.sworn(key)) g.give(n, dark.item.CityItems.DONUT, 2);
            }
            i++;
        }
        if(g.profile!=null && previousNames!=g.profile.officerNames.size()) rpg.Profiles.write(g.profile);
    }

    /**
     * How a resident carries themselves on foot (locomotion sets): from what they do, not from who they are - the
     * tactical team as SWAT, sworn officers and guards as police, the Family and street crime with a swagger, shop and
     * counter staff brisk and neat, everyone else as any townsperson walks.
     */
    static rpg.actor.Gait.Style style(Map<String, Object> p, Npc.Role role) {
        String key = Data.str(p, "key", ""), fac = Data.str(p, "role", ""), post = Data.str(p, "post", "");
        boolean tactical = Data.raw(Data.obj(Data.obj(Data.root(), "enforcement"), "rosters"), "tactical").contains(key);
        if (tactical) return rpg.actor.Gait.Style.SWAT;
        if (role == Npc.Role.GUARD || role == Npc.Role.OFFICER || fac.equals("LAW_ENFORCEMENT")) return rpg.actor.Gait.Style.POLICE;
        if (fac.equals("MAFIA")) return rpg.actor.Gait.Style.MAFIA;
        if (fac.equals("YAKUZA")) return rpg.actor.Gait.Style.YAKUZA;
        if (fac.equals("DEMONIOS")) return rpg.actor.Gait.Style.DEMONIOS;
        if (fac.equals("KINFOLK")) return rpg.actor.Gait.Style.KINFOLK;
        if (fac.equals("INDEPENDENT_CRIMINAL")) return rpg.actor.Gait.Style.THUG;
        if (fac.equals("SERVICE_WORKER") || post.endsWith(":clerk") || post.endsWith(":aisle") || post.endsWith(":cook")) return rpg.actor.Gait.Style.CLERK;
        return rpg.actor.Gait.Style.CIVILIAN;
    }

    /**
     * What each resident wears: real garments in their equipment slots, projected through the same resolver as
     * the player's - the fixture's "wear" list if it gives one, else a modern everyday outfit from the clothing catalog. The
     * police and medics wear their issued uniforms (garments, not a costume over the body).
     */
    /** Every issued garment of an organisation's uniform (shirt, trousers, cap, boots - whatever the fixture issues). */
    static void uniform(dark.life.Wardrobe w, String prefix, Map<String, String> on) {
        for (var st : w.issuedDefs.values()) if (st.sku.startsWith(prefix)) on.put(st.slot, st.sku);
    }
    public static void dressAll(Rpg g, dark.life.Wardrobe w) {
        String[] tops = {"tee_white", "shirt_blue", "hoodie_grey", "polo_green", "tee_red", "hoodie_black", "jacket_leather"};
        String[] legs = {"jeans_blue", "chinos_tan", "jeans_black", "joggers_grey", "shorts_navy"};
        String[] shoes = {"sneakers_white", "boots_brown", "loafers_black", "sneakers_red"};
        int i = 0;
        for (Map<String, Object> p : Data.list(Data.root(), "residents")) {
            String key = Data.str(p, "key", "");
            if (!(g.actor(IDS.getOrDefault(key, 0L)) instanceof Npc n)) { i++; continue; }
            Map<String, String> on = new java.util.LinkedHashMap<>();
            List<Object> given = Data.raw(p, "wear");
            if (!given.isEmpty()) for (Object o : given) { String sku = String.valueOf(o); var s = w.shop.containsKey(sku) ? w.shop.get(sku) : w.issuedDefs.get(sku); if (s != null) on.put(s.slot, sku); }
            else if (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER || "LAW_ENFORCEMENT".equals(Data.str(p, "role", ""))) {
                // each department its own issue: the city's navy, the town's brown and tan, and the city's
                // tactical team in charcoal with helmet and ballistic vest
                on.put("shoes", "loafers_black");
                boolean tactical = Data.raw(Data.obj(Data.obj(Data.root(), "enforcement"), "rosters"), "tactical").contains(key);
                uniform(w, tactical ? "swat_" : People.policePrefix(n.homeJurisdiction), on);
            }
            else if (n.role == Npc.Role.MEDIC || "MEDICAL_RESPONDER".equals(Data.str(p, "role", ""))) { on.put("shoes", "sneakers_white"); uniform(w, "medical_responder_", on); }
            else { on.put("top", tops[i % tops.length]); on.put("legs", legs[(i * 3) % legs.length]); on.put("shoes", shoes[(i * 5) % shoes.length]); }
            w.dress(n, on);
            n.fitBody();
            i++;
        }
    }
}
