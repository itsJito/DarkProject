package dark.law;

import dark.City;
import dark.Data;
import dark.ai.Routine;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;

/**
 * The Military: fifty service posts in the census. A valid six-star authorization deploys up to
 * 35 of them with rifles and field gear from the base armory, in fire teams that advance by bounding overwatch or hold a
 * containment ring; they share contact through the incident, engage only an armed or violent suspect and hold anyone else
 * for the police, who keep warrants, arrest and custody. On recall they walk back and hand the kit in.
 */
public final class Military {
    private final City city;
    private final Rpg g;
    private final List<Npc> posts = new ArrayList<>();
    private final Map<Long,Long> returning = new LinkedHashMap<>();
    private final Set<Long> recalling = new LinkedHashSet<>();
    public boolean assigned(long unit) { return assignments.containsKey(unit); }
    public boolean returning(long unit) { return returning.containsKey(unit); }
    public boolean recalling(long incident) { return recalling.contains(incident); }
    private final Set<Long> authorizations = new LinkedHashSet<>();
    private final Map<Long,Long> assignments = new LinkedHashMap<>();
    public int emergencies() { return authorizations.size(); }
    public int assignedTo(long incident) { return Collections.frequency(assignments.values(),incident); }
    private double nextCheck;
    /**
     * The armory: finite stock by item id or garment line, issued as real instances on an emergency
     * assignment and returned on recall. What a soldier loses in the field is recorded, never replaced from nothing.
     */
    public final Map<String,Integer> armory = new LinkedHashMap<>();
    /** What each deployed soldier drew from the armory and has not yet handed back (unit -> item id or garment line). */
    public final Map<Long,List<String>> issued = new LinkedHashMap<>();
    /** Bounding overwatch: which pair of each fire team is moving (incident:team -> 0 or 1) and since when. */
    private final Map<String,Integer> bound = new HashMap<>();
    private final Map<String,Double> boundSince = new HashMap<>();
    /** When a soldier holding the suspect at gunpoint last asked the police to come and take custody (incident -> time). */
    private final Map<Long,Double> custodyCall = new HashMap<>();
    public long contacts, engagements, losses;
    private final Map<Long,Double> sightedAt = new HashMap<>();
    public static final String RIFLE = "assault_rifle", AMMO = "rifle_ammo", HELMET = "military_helmet", VEST = "military_vest";
    static final int AMMO_BOXES = 3, TEAM = 4;
    static final float BOUND = 14, SIGHT = 60;
    /** Bounding overwatch starts this close to the last contact (m). Further out they just bloody run. */
    static final float MARCH = 55;

    public Military(City city) { this.city = city; g = city.g; }
    public int size() { return posts.size(); }
    public boolean enlisted(long id) { return posts.stream().anyMatch(n->n.id==id); }
    public int living() { return (int)posts.stream().filter(n -> n.alive).count(); }
    public int deployed() { return assignments.size(); }
    public static int limit(int living) { return Math.min(35, Math.max(0, living-15)); }

    public void initialize() {
        var base = DevCity.place("military");
        for (int i=0; i<Data.lng("population","militaryPosts",50); i++) {
            long id = rpg.Ids.FIXED + 1_400_000 + i;
            String rank = i==0 ? "General" : i<3 ? "Captain" : i<8 ? "Sergeant" : i<18 ? "Corporal" : "Private";
            String point = "post"+i;
            float[] at = base.point(point);
            String name = rpg.ai.Names.drawn(id, g.roll(id,1)<0.5);
            Npc n = g.ai.addPerson(id,name,Npc.Role.WORKER,rank,at[0],at[2],id);
            n.loaded = false;
            n.routine = new Routine("military:"+i,rank,Routine.Schedule.OFFICE,base.id,point,null,"",""); n.routine.alone = false; rota(n.routine, i);
            n.postX = n.dutyX = n.spawnX = n.homeX = n.routine.postX = at[0];
            n.postZ = n.dutyZ = n.spawnZ = n.homeZ = n.routine.postZ = at[2];
            n.postY = n.homeY = n.y = n.routine.postY = at[1];
            // home is a bunk in the barracks, not the parade ground
            float[] bunk = base.has("bunk"+i) ? base.point("bunk"+i) : at;
            n.homeX = bunk[0]; n.homeZ = bunk[2];
            n.homeJurisdiction = DevCity.TOWN;
            n.meetGear(); n.restore();
            city.money.openResident(id,name);
            city.wardrobe.dress(n,duty(false));
            n.fitBody();
            n.soldier = true;
            n.gaitStyle = rpg.actor.Gait.Style.POLICE;
            // trained: rank adds a little; every soldier is a qualified rifleman
            int lv = 34 + (i==0 ? 12 : i<3 ? 9 : i<8 ? 6 : i<18 ? 3 : 0);
            for (var sk : new rpg.skill.Skill[]{rpg.skill.Skill.ATTACK, rpg.skill.Skill.STRENGTH, rpg.skill.Skill.DEFENSE, rpg.skill.Skill.HEALTH}) n.skills.setLevel(sk, lv);
            n.restore();
            posts.add(n);
        }
        armory.clear();
        Map<String,Object> stock = Data.obj(Data.obj("military"), "armory");
        for (var e : stock.entrySet()) armory.put(e.getKey(), ((Number)e.getValue()).intValue());
    }

    /** The service uniform, and with the field gear (helmet and vest from the armory) when deployed. */
    static Map<String,String> duty(boolean field) {
        Map<String,String> on = new LinkedHashMap<>(Map.of("top","military_shirt","legs","military_trousers","shoes","military_boots"));
        if (field) { on.put("hat",HELMET); on.put("outer",VEST); }
        return on;
    }
    /** Every post on the roster (stable order). */
    public List<Npc> roster() { return Collections.unmodifiableList(posts); }

    // ------------------------------------------------------------------ the armory
    /** Draws a deployed soldier's kit: rifle, spare boxes, helmet and vest, as far as the armory holds them. */
    void issue(Npc n) {
        if (issued.containsKey(n.id)) return;
        List<String> got = new ArrayList<>();
        var def = rpg.item.Items.find(RIFLE);
        var st = def == null ? null : dark.item.CityItems.GUNS.get(RIFLE);
        if (st != null && draw(RIFLE)) {
            var gun = new rpg.item.ItemStack(def, 1);
            gun.charges = st.magazine();
            dark.item.Guns.setMod(gun,"light","flashlight");
            gun.origin = g.state.newEntityId();
            if (n.store(gun)) { g.state.mint(def, 1); got.add(RIFLE); } else armory.merge(RIFLE, 1, Integer::sum);
        }
        var box = rpg.item.Items.find(AMMO);
        for (int i=0; box!=null && i<AMMO_BOXES && draw(AMMO); i++) {
            if (n.store(new rpg.item.ItemStack(box,box.box))) { g.state.mint(box,box.box); got.add(AMMO); } else { armory.merge(AMMO,1,Integer::sum); break; }
        }
        boolean helmet = draw(HELMET), vest = draw(VEST);
        Map<String,String> on = duty(false);
        if (helmet) { on.put("hat",HELMET); got.add(HELMET); }
        if (vest) { on.put("outer",VEST); got.add(VEST); }
        city.wardrobe.dress(n,on);
        n.fitBody();
        issued.put(n.id,got);
        g.state.commit("ArmoryIssued",n.id,0,DevCity.TOWN,0,String.join(",",got));
    }
    private boolean draw(String id) {
        int left = armory.getOrDefault(id,0);
        if (left <= 0) return false;
        armory.put(id,left-1);
        return true;
    }
    /** Hands the kit back at the base: what is still carried returns to stock; what is gone is recorded as lost. */
    void returnKit(Npc n) {
        List<String> got = issued.remove(n.id);
        if (got == null) return;
        int lost = 0;
        for (String id : new LinkedHashSet<>(got)) {
            int want = Collections.frequency(got,id);
            if (id.equals(HELMET) || id.equals(VEST)) {
                if (city.wardrobe.undress(n, id.equals(HELMET) ? "hat" : "outer")) armory.merge(id,1,Integer::sum); else lost++;
                continue;
            }
            var def = rpg.item.Items.find(id);
            if (def == null) continue;
            int back = 0;
            var held = n.eq.get(rpg.item.ItemDef.Slot.MAIN);
            if (held != null && held.def == def) { n.eq.set(rpg.item.ItemDef.Slot.MAIN,null); back++; }
            // only full boxes go back on the shelf. The loose ones he keeps
            int carried = Math.min(want-back, n.count(def)/def.box)*def.box;
            if (carried > 0) n.takeItems(def, carried);
            back += Math.max(0,carried/def.box);
            if (back > 0) { g.state.burn(def,back*def.box); armory.merge(id,back,Integer::sum); }
            // spent ammunition is consumption, not loss
            if (!id.equals(AMMO)) lost += want-back;
        }
        n.fitBody();
        if (lost > 0) { losses += lost; g.state.commit("ArmoryLoss",n.id,0,DevCity.TOWN,0,lost+" item(s) not returned"); }
        g.state.commit("ArmoryReturned",n.id,0,DevCity.TOWN,0,n.name);
    }

    private boolean available(Npc n) {
        // a soldier already in contact with the incident's suspect stays on it (a fight is the assignment, not a competing
        // duty) unless badly hurt; anyone else needs to be fit and free
        Long mine = assignments.get(n.id);
        boolean engaged = mine != null && (n.fightTarget == g.player.id || n.hunt != null && n.hunt.target == g.player.id);
        return n.alive && (n.hp >= n.maxHp() || engaged && n.hp >= n.maxHp()*0.4f) && !n.asleep() && (n.ragdoll==0 || engaged)
                && (n.fightTarget==0 || engaged) && (n.hunt==null || engaged)
                && !g.law.inCustody(n) && n.companionOf==0 && n.goal!=rpg.ai.Brain.Goal.AID
                && (n.duty==null || (n.duty.kind==Duty.Kind.CORDON || n.duty.kind==Duty.Kind.PURSUE) && Objects.equals(mine,n.duty.incident));
    }

    private void record(String phase,long incident) {
        g.state.commit("Emergency"+phase,0,0,DevCity.TOWN,incident,"Military service, "+assignedTo(incident)+" assigned");
    }

    private boolean authorized(Enforcement.Incident in) {
        var link=in.links.get(city.me);
        return in.stars==6 && link!=null && !link.cleared && !link.sources.isEmpty()
                && link.stage.ordinal()>=Enforcement.Stage.CONFIRMED.ordinal()
                && city.enforcement.live(in.id,city.me)
                && switch (in.pursuit) { case PURSUING, CONTAINMENT, SEARCHING -> true; default -> false; };
    }

    /** Only the named suspect of a live deployment is covered by the order. */
    public boolean authorizedForce(Npc soldier, rpg.actor.Actor target) {
        if (!soldier.soldier || target != g.player || g.law.inCustody(target)) return false;
        Long id = assignments.get(soldier.id);
        var incident = id == null ? null : city.enforcement.incidents.get(id);
        return incident != null && authorized(incident);
    }

    /** Parallel emergencies share a single roster. An assignment belongs to at most one incident. */
    public void dispatch(Enforcement.Incident top) {
        List<Enforcement.Incident> cases=new ArrayList<>();
        if (top!=null && top.stars==6) {
            for (var incident:city.enforcement.incidents.values()) if (authorized(incident)) cases.add(incident);
        }
        var ids=new LinkedHashSet<Long>();
        for (var incident:cases) ids.add(incident.id);
        boolean changed=!ids.equals(authorizations);
        if (!changed && g.time<nextCheck) return;
        nextCheck=g.time+0.5;
        garrison();
        for (long old:authorizations) if (!ids.contains(old)) {
            lineSide.remove(old); spots.clear();
            record("Recall",old);
            for (Npc n:posts) if (Objects.equals(assignments.get(n.id),old)) release(n);
            recalling.add(old);
        }
        for (long id:ids) if (!authorizations.contains(id)) {
            recalling.remove(id);
            record("Issued",id);
            // a fresh emergency turns round whoever's still walking home. they used to finish the bloody stroll first, so a
            // second six stars got nobody at all
            for (Npc n:posts) if (n.alive && returning(n.id) && (n.duty==null || n.duty.kind==Duty.Kind.RETURN_POST)) {
                returning.remove(n.id); n.duty=null; n.nextThink=0;
            }
        }
        authorizations.clear();
        authorizations.addAll(ids);
        contact();
        int count=cases.isEmpty() ? 0 : limit(living());
        int reserved=0;
        List<Npc> ready=new ArrayList<>();
        var base=DevCity.place("military");
        boolean nearby=Math.hypot(g.player.x-base.cx(),g.player.z-base.cz())<145;
        for (Npc n : posts) {
            if (!n.alive) {
                if (assignments.containsKey(n.id)) g.state.commit("ServiceCasualty",n.id,0,DevCity.TOWN,assignments.get(n.id),n.name);
                assignments.remove(n.id); returning.remove(n.id);
                List<String> kit=issued.remove(n.id);
                if (kit!=null && !kit.isEmpty()) { losses+=kit.size(); g.state.commit("ArmoryLoss",n.id,0,DevCity.TOWN,0,kit.size()+" item(s) lost with "+n.name); }
                continue;
            }
            boolean essential=reserved++<15;
            if (!n.loaded && (nearby || n.distTo(g.player)<80)) g.ai.reload(n);
            if (essential || ready.size()>=count || !available(n) || returning(n.id)) {
                if (assignments.containsKey(n.id)) release(n);
                if (returning(n.id)) returnToPost(n);
                continue;
            }
            ready.add(n);
        }
        for (var it=recalling.iterator();it.hasNext();) {
            long incident=it.next();
            if (!returning.containsValue(incident)) {
                record("Closed",incident);
                it.remove();
            }
        }
        if (ready.isEmpty()) return;
        // Preserve existing teams across readiness changes. Fill vacancies before transferring anyone.
        Map<Long,List<Npc>> teams=new LinkedHashMap<>();
        for (var in:cases) teams.put(in.id,new ArrayList<>());
        List<Npc> free=new ArrayList<>();
        for (Npc n:ready) {
            var team=teams.get(assignments.get(n.id));
            if (team==null) free.add(n);
            else team.add(n);
        }
        int ceiling=(ready.size()+cases.size()-1)/cases.size();
        for (var team:teams.values()) while (team.size()>ceiling) free.add(team.removeLast());
        for (Npc n:free) Collections.min(teams.values(),Comparator.comparingInt(List::size)).add(n);
        // With an uneven split, move only the minimum needed to keep loads within one.
        for (var team:teams.values()) while (team.size()<ready.size()/cases.size()) {
            var largest=Collections.max(teams.values(),Comparator.comparingInt(List::size));
            team.add(largest.removeLast());
        }
        for (var in:cases) assign(in,teams.get(in.id));
    }

    /**
     * An incident's soldiers, in fire teams of four (two pairs) in a stable order: the first team and every other one
     * after it advance on the last known position by bounding overwatch, one pair moving while the other covers; the
     * rest hold a containment ring around it. Nothing here reads where the suspect is: only the incident's last contact.
     */
    private void assign(Enforcement.Incident in,List<Npc> team) {
        team.sort(Comparator.comparingLong(n -> n.id));
        int teams = (team.size()+TEAM-1)/TEAM;
        List<Npc> ring = new ArrayList<>();
        // (Command) a building the suspect was last seen in is the soldiers' to clear: once the first assault team is
        // close, it takes the building from SWAT (who hold the perimeter) and clears it by its own doctrine
        List<Long> entry = new ArrayList<>();
        var building = in.pursuit == Enforcement.Pursuit.SEARCHING ? city.enforcement.buildingAt(in.lastX, in.lastZ) : null;
        var sweep = city.enforcement.sweeps.get(in.id);
        // a building SWAT has been through while the suspect is still believed inside is cleared again, the soldiers' way;
        // one the soldiers have cleared themselves is not
        if (building != null && !(sweep != null && sweep.done && sweep.force == Command.Force.MILITARY && sweep.place.equals(building.id))) {
            float[] door = city.enforcement.entrance(building);
            // the entry team: the soldiers nearest the door (a team's worth), those already on it first
            List<Npc> byDoor = new ArrayList<>();
            for (Npc n : team) if (n.alive && n.fightTarget!=g.player.id) byDoor.add(n);
            byDoor.sort(Comparator.comparingDouble((Npc n) -> n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CLEAR && n.duty.incident == in.id ? -1 : Math.hypot(n.x-door[0], n.z-door[1])).thenComparingLong(n -> n.id));
            for (int i=0;i<Math.min(TEAM,byDoor.size());i++) entry.add(byDoor.get(i).id);
            boolean close = false;
            for (long id : entry) if (g.actor(id) instanceof Npc s && Math.hypot(s.x-door[0], s.z-door[1]) < 35) close = true;
            if (!close && !(sweep != null && sweep.force == Command.Force.MILITARY)) entry.clear();
        }
        for (int i=0;i<team.size();i++) {
            Npc n=team.get(i);
            int ft=i/TEAM;
            boolean assault = teams==1 || ft%2==0;
            if (!n.loaded) g.ai.reload(n);
            Long prior=assignments.put(n.id,in.id);
            if (!Objects.equals(prior,in.id) && assignedTo(in.id)==1) record("Active",in.id);
            issue(n);
            if (entry.contains(n.id)) continue;   // clearing the building (below)
            if (!assault) { ring.add(n); continue; }
            advance(in,n,ft,(i%TEAM)/2,team.subList(ft*TEAM,Math.min(team.size(),ft*TEAM+TEAM)));
        }
        if (!entry.isEmpty()) city.enforcement.sweep(in, building, entry);
        for (int sector=0;sector<ring.size();sector++) {
            Npc n=ring.get(sector);
            if (n.fightTarget==g.player.id) continue;
            // someone's shooting: the ring opens on the far side, or they're all each other's backstop
            Float side=lineSide.get(in.id);
            double a=side==null ? 2*Math.PI*sector/ring.size() : side+(ring.size()<2?0:(double)sector/(ring.size()-1)-0.5)*LINE_ARC;
            // the ring at 22 m where there is open ground for it, closer or wider where buildings or the map's edge are
            float[] at = null;
            for (float r : new float[]{22, 16, 30, 11}) if (at==null) at = city.enforcement.openGround(in.lastX+(float)Math.cos(a)*r,in.lastZ+(float)Math.sin(a)*r,8);
            if (at==null) { release(n); continue; }
            if (n.duty==null || n.duty.kind!=Duty.Kind.CORDON || n.duty.incident!=in.id || Math.hypot(n.duty.x-at[0],n.duty.z-at[1])>5) {
                n.duty=new Duty(Duty.Kind.CORDON,in.id,at[0],at[1],(float)Math.atan2(at[0]-in.lastX,at[1]-in.lastZ),
                        true,g.time+5,"emergency support");
                n.nextThink=0;
            } else n.duty.until=g.time+5;
        }
    }

    /** One soldier of an assault team: moving with their pair toward the last known position, or covering the other pair. */
    private void advance(Enforcement.Incident in,Npc n,int ft,int pair,List<Npc> mates) {
        if (n.fightTarget==g.player.id) return;
        // they used to leapfrog fourteen metres at a time all the way from the base, across the whole damn city. nobody lived
        // long enough to meet them. now they run till they're near, then do it properly
        float far=(float)Math.hypot(in.lastX-n.x,in.lastZ-n.z);
        if (far>MARCH) {
            Duty d=n.duty;
            if (d==null || d.kind!=Duty.Kind.PURSUE || d.incident!=in.id || d.arrived() || Math.hypot(d.x-in.lastX,d.z-in.lastZ)>MARCH) {
                float side=((n.id&1)==0?1:-1)*(2+pair+ft%3*2);
                float ux=(in.lastX-n.x)/far,uz=(in.lastZ-n.z)/far;
                float[] at=city.enforcement.openGround(in.lastX-ux*30-uz*side,in.lastZ-uz*30+ux*side,10);
                if (at==null) at=new float[]{in.lastX,in.lastZ};
                n.duty=new Duty(Duty.Kind.PURSUE,in.id,at[0],at[1],(float)Math.atan2(-(in.lastX-n.x),-(in.lastZ-n.z)),true,g.time+5,"double time to the last known position");
                n.nextThink=0;
            } else d.until=g.time+5;
            return;
        }
        String key=in.id+":"+ft;
        int moving=bound.getOrDefault(key,0);
        // the moving pair set (both arrived, or stalled ten seconds): the other pair goes
        boolean set=true;
        for (int j=0;j<mates.size();j++) {
            Npc m=mates.get(j);
            if ((j/2)!=moving || !m.alive) continue;
            if (m.duty==null || m.duty.kind!=Duty.Kind.PURSUE || !m.duty.arrived()) set=false;
        }
        double since=boundSince.getOrDefault(key,g.time);
        boundSince.putIfAbsent(key,g.time);
        if (set || g.time-since>10) {
            moving=1-moving; bound.put(key,moving); boundSince.put(key,g.time);
            for (int j=0;j<mates.size();j++) if ((j/2)==moving && mates.get(j).alive && mates.get(j).duty!=null && mates.get(j).duty.kind==Duty.Kind.PURSUE) mates.get(j).duty.arrivedAt=-1;
            Npc lead=mates.isEmpty() ? null : mates.get(Math.min(mates.size()-1,moving*2));
            if (lead!=null && lead.alive && lead.speech==null) g.ai.say(lead,Orders.MOVE.pick(lead,g.time));
            Npc cover=mates.isEmpty() ? null : mates.get(Math.min(mates.size()-1,(1-moving)*2));
            if (cover!=null && cover.alive && cover.speech==null) g.ai.say(cover,Orders.COVER.pick(cover,g.time));
        }
        float face=(float)Math.atan2(-(in.lastX-n.x),-(in.lastZ-n.z));
        boolean mover=pair==moving;
        float tx=n.x,tz=n.z;
        if (mover) {
            float dx=in.lastX-n.x,dz=in.lastZ-n.z,d=(float)Math.hypot(dx,dz);
            float step=Math.min(BOUND,Math.max(0,d-3));
            // a wedge: each soldier a couple of metres off the axis, the pairs on opposite sides
            float side=((n.id&1)==0?1:-1)*(1.5f+pair);
            float ux=d<0.01f?0:dx/d,uz=d<0.01f?0:dz/d;
            tx=n.x+ux*step-uz*side; tz=n.z+uz*step+ux*side;
            float[] at=city.enforcement.openGround(tx,tz,4);
            if (at!=null) { tx=at[0]; tz=at[1]; }
        }
        Duty d=n.duty;
        if (d==null || d.kind!=Duty.Kind.PURSUE || d.incident!=in.id || mover && !d.arrived() && Math.hypot(d.x-tx,d.z-tz)>4) {
            n.duty=new Duty(Duty.Kind.PURSUE,in.id,tx,tz,face,true,g.time+5,mover?"advancing on the last known position":"covering the advance");
            if (!mover) n.duty.arrivedAt=g.time;
            n.nextThink=0;
        } else { d.until=g.time+5; d.faceYaw=face; }
    }

    /**
     * Twice a second, for every deployed soldier: a suspect in plain sight is reported to the incident (last position and
     * time, which every unit on it then works from) and called out. Force follows the ordinary permitted-action rules:
     * someone armed, shooting or attacking is engaged with the rifle; anyone else is held at gunpoint and the police are
     * asked to come and take custody - soldiers have no arrest powers of their own.
     */
    private void contact() {
        var p=g.player;
        if (!p.alive || g.law.inCustody(p)) return;
        for (Npc n:posts) {
            Long incident=assignments.get(n.id);
            if (incident==null || !n.alive || !n.loaded || n.ragdoll!=0) continue;
            var in=city.enforcement.incidents.get(incident);
            if (in==null || n.distTo(p)>SIGHT || !g.ai.canSee(n,p)) continue;
            // each soldier calls it when they acquire the suspect (not again while they keep them in sight)
            boolean fresh=g.time-sightedAt.getOrDefault(n.id,-99.0)>2;
            sightedAt.put(n.id,g.time);
            in.lastX=p.x; in.lastZ=p.z; in.lastContact=g.time;
            if (fresh) { contacts++; if (n.speech==null) g.ai.say(n,Orders.CONTACT.pick(n,g.time)); }
            boolean threat=city.policeArms.lethal(p) || city.policeArms.firedRecently(p)
                    || n.cs.lastAttacker==p.id && g.time-n.cs.lastHurt<20;
            if (!threat) for (Npc m:posts) if (m!=n && m.alive && m.cs.lastAttacker==p.id && g.time-m.cs.lastHurt<20 && Objects.equals(assignments.get(m.id),incident)) { threat=true; break; }
            if (threat) {
                if (n.fightTarget!=p.id || !n.provokedBy(p.id,g.time)) { g.ai.provoked(n,p); engagements++; }
                else n.provokedUntil=Math.max(n.provokedUntil,g.time+20);
                city.policeArms.ready(n,p);
                continue;
            }
            // covered: rifle up, the order given, the police called for the arrest
            city.policeArms.ready(n,p);
            float face=(float)Math.atan2(-(p.x-n.x),-(p.z-n.z));
            n.duty=new Duty(Duty.Kind.CORDON,incident,n.x,n.z,face,false,g.time+3,"holding the suspect for the police");
            n.duty.arrivedAt=g.time;
            n.watchTarget=p.id; n.watchUntil=g.time+3;
            if (!fresh && n.speech==null && Orders.HALT.ready(n,g.time,8))
                g.ai.say(n,Orders.HALT.pick(n,g.time));
            if (g.time-custodyCall.getOrDefault(incident,-99.0)>20) {
                custodyCall.put(incident,g.time);
                city.enforcement.respond(incident,p.x,p.z,"soldiers holding a suspect");
            }
        }
    }

    /** The firing line: how far out it stands (m), and how much of the circle it covers. Never the far side. */
    static final float LINE = 16, LINE_ARC = (float)Math.toRadians(165);
    /** Which side of the suspect each incident's line is on, set at first contact so the whole lot don't orbit him like pricks. */
    private final Map<Long,Float> lineSide = new HashMap<>();
    /**
     * A soldier's own place on the firing line, or null when they're on no incident. Everyone's on one side of the suspect:
     * a full ring had all thirty-five standing behind each other's target, so not one of the poor bastards could shoot.
     */
    public float[] station(Npc n,rpg.actor.Actor t) {
        if (!assignments.containsKey(n.id)) return null;
        Spot had=spots.get(n.id);
        if (had!=null && had.target==t.id && g.time<had.until && g.time>=had.until-SPOT_KEPT) return had.at;
        float[] at=findStation(n,t);
        spots.put(n.id,new Spot(t.id,g.time+SPOT_KEPT,at));
        return at;
    }
    /** Worked out once a second, not every bloody frame for thirty-five of them. */
    private record Spot(long target,double until,float[] at) {}
    private static final double SPOT_KEPT = 1;
    private final Map<Long,Spot> spots = new HashMap<>();
    private float[] findStation(Npc n,rpg.actor.Actor t) {
        long incident=assignments.get(n.id);
        List<Npc> line=new ArrayList<>();
        float mx=0,mz=0;
        for (Npc m:posts) if (m.alive && Objects.equals(assignments.get(m.id),incident)) { line.add(m); mx+=m.x; mz+=m.z; }
        final float cx=mx/line.size(),cz=mz/line.size();
        float side=lineSide.computeIfAbsent(incident,k -> (float)Math.atan2(cz-t.z,cx-t.x));
        int slot=line.indexOf(n);
        float a=side+(line.size()<2?0:((float)slot/(line.size()-1)-0.5f)*LINE_ARC);
        for (float r:new float[]{LINE,12,21}) {
            float[] at=city.enforcement.openGround(t.x+(float)Math.cos(a)*r,t.z+(float)Math.sin(a)*r,3);
            if (at!=null && g.vox.sight(at[0],t.eyeY(),at[1],t.x,t.chestY(),t.z)) return at;
        }
        return null;
    }

    private void release(Npc n) {
        if (!assignments.containsKey(n.id)) return;
        if (n.duty!=null && (n.duty.kind==Duty.Kind.CORDON || n.duty.kind==Duty.Kind.PURSUE) && Objects.equals(assignments.get(n.id),n.duty.incident)) n.duty=null;
        // the authorization is what allowed the pursuit: without it the fight and the search end with it
        if (n.fightTarget==g.player.id) g.ai.calm(n);
        if (n.hunt!=null && n.hunt.target==g.player.id) n.hunt=null;
        returning.put(n.id,assignments.remove(n.id));
        n.nextThink=0;
    }

    private void returnToPost(Npc n) {
        long incident=returning.get(n.id);
        Duty d=n.duty;
        if (d!=null && d.kind!=Duty.Kind.RETURN_POST) return;
        if (n.hp<n.maxHp()*0.6f || n.ragdoll!=0 || n.fightTarget!=0 || n.hunt!=null || n.asleep() || g.law.inCustody(n)
                || n.companionOf!=0 || n.goal==rpg.ai.Brain.Goal.AID) {
            if (d!=null) n.duty=null;
            return;
        }
        // home to their own post (the garrison sets the next activity once they are back)
        n.postX = n.routine.postX; n.postZ = n.routine.postZ; n.postY = n.routine.postY;
        if (Math.hypot(n.x-n.postX,n.z-n.postZ)<1.6 && Math.abs(n.y-n.postY)<1.5) {
            returning.remove(n.id);
            n.duty=null;
            n.nextThink=0;
            returnKit(n);
            g.state.commit("ServiceReturned",n.id,0,n.homeJurisdiction,incident,n.name);
            return;
        }
        if (!n.loaded) g.ai.reload(n);
        if (d==null || d.incident!=incident) {
            n.duty=new Duty(Duty.Kind.RETURN_POST,incident,n.postX,n.postZ,0,false,g.time+5,"returning to base");
            n.duty.y=n.postY;
            n.nextThink=0;
        } else d.until=g.time+5;
    }

    // ------------------------------------------------------------------ the garrison
    /**
     * life on the base for everyone not deployed or returning: two
     * privates keep the gate; four walk the perimeter in pairs, waypoint to waypoint; the General and the Captains hold
     * their posts. Everyone else musters on their own post morning and after lunch, eats in the barracks at noon and at
     * six, and between times works a rotation in forty-minute blocks: drill on their post, a perimeter round, barracks
     * duty or the yard. The activity is a post the ordinary routine walks them to - nothing is placed.
     */
    private double nextGarrison;
    /** What each soldier is doing on the base (for the checks and the inspector), and each patroller's next waypoint. */
    public final Map<Long,String> activity = new LinkedHashMap<>();
    private final Map<Long,Integer> waypoint = new HashMap<>();
    static final String[] ROTATION = {"drill", "rounds", "barracks", "yard"};

    /** The ones who eat where they stand: somebody's got to be on the gate. */
    public boolean minding(long id) { for (int k = 0; k < SLOTS; k++) if (guard[k] != null && guard[k].id == id || relief[k] != null && relief[k].id == id) return true; return false; }
    // ------------------------------------------------------------------ the guard
    // Alex: the same two men had the gate every hour of every day, so at eleven they went to bed and it stood open. Four watches now,
    // ten men each, two days off in seven. The relief turns up first and only then does the old one go. Nobody turns up? He stays.
    /** Two on the gate, four round the fence. */
    private static final int SLOTS = 6, FIRST = 10, WATCH = 10;
    /** How long before the hour the next one sets off (h), and when to give up on him and send another (min). */
    private static final double LEAD = .6, LATE = 60;
    private final Npc[] guard = new Npc[SLOTS], relief = new Npc[SLOTS]; private final double[] sent = new double[SLOTS]; private double kept = -1e9;
    /** Six hours stood there: an hour on his bunk. His place in the yard's four metres from the gate, so it looked like he'd never gone. */
    private static final double BREAK = 60; private final Map<Long, Double> off = new HashMap<>();
    private static void rota(dark.ai.Routine r, int i) {
        if (i < FIRST || i >= FIRST + 4 * WATCH) return;
        int w = (i - FIRST) / WATCH; double s = w * 6;
        r.rota = new double[]{s, s, s, s, s, -1, -1}; r.slot = (i - FIRST) % WATCH; r.sleepFrom = new double[]{7.5, 21, -1, 1}[w];
    }
    private static int watchOf(int i) { return i < FIRST || i >= FIRST + 4 * WATCH ? -1 : (i - FIRST) / WATCH; }
    private boolean fit(Npc n) {
        return n.alive && n.routine != null && !assignments.containsKey(n.id) && !returning.containsKey(n.id) && n.duty == null && n.fightTarget == 0 && n.hunt == null && n.ragdoll == 0
                && !g.law.inCustody(n) && !city.recovery.isDowned(n) && DevCity.place("military").inside(n.x, n.z);
    }
    private Npc pick(int want, int day, int k) {
        for (int pass = 0; pass < 2; pass++) for (int j = 0; j < posts.size(); j++) {
            int i = (j + k + (int) (g.state.minutes / 5)) % posts.size(); Npc n = posts.get(i);
            if (pass == 0 ? watchOf(i) != want || n.routine.rests(day) : i < 3 || n.goal == rpg.ai.Brain.Goal.SLEEP) continue;
            if (!minding(n.id) && fit(n)) return n;
        }
        return null;
    }
    private float[] post(DevCity.Place base, int k) { return base.point("gate" + k); }
    private void watch(DevCity.Place base, double hour, int points) {
        double now = g.state.minutes, ahead = hour + LEAD; int want = (int) (ahead % 24 / 6), day = (int) (now / 1440) + (ahead >= 24 ? 1 : 0);
        boolean fresh = now - kept > 10 || now < kept; kept = now;
        if (fresh) { Arrays.fill(guard, null); Arrays.fill(relief, null); }   // nobody was looking for a while: whoever's on now is just on
        for (int k = 0; k < SLOTS; k++) {
            Npc h = guard[k], r = relief[k];
            if (h != null && !fit(h)) h = guard[k] = null;
            if (r != null && (!fit(r) || now - sent[k] > LATE)) r = relief[k] = null;
            if (h != null && watchOf(posts.indexOf(h)) == want) { relief[k] = null; continue; }
            if (r == null) { r = relief[k] = pick(want, day, k); sent[k] = now; if (r == null) continue; }
            boolean there = fresh || !r.loaded;
            if (!there && k < 2) { float[] p = post(base, k); there = Math.hypot(r.x - p[0], r.z - p[2]) < 2.2; }
            else if (!there) { float[] p = h == null ? base.point("patrol" + way(k, points)) : new float[]{h.x, 0, h.z}; there = Math.hypot(r.x - p[0], r.z - p[2]) < 3; }
            if (!there) continue;
            if (k >= 2) waypoint.put(r.id, h == null ? way(k, points) : waypoint.getOrDefault(h.id, way(k, points)));
            if (h != null) { h.routine.standTo = -1; off.put(h.id, now + BREAK); }
            guard[k] = r; relief[k] = null;
        }
        for (int k = 0; k < SLOTS; k++) { if (guard[k] != null) guard[k].routine.standTo = now + 3; if (relief[k] != null) relief[k].routine.standTo = now + 3; }
    }
    /** Where round the fence the relief waits: the corner the old one's walking to. */
    private int way(int k, int points) { return guard[k] == null ? k * 2 % points : waypoint.getOrDefault(guard[k].id, k * 2 % points); }
    /** Which half of dinner they're in: 0 or 1. */
    public int sitting(long id) { for (int i = 0; i < posts.size(); i++) if (posts.get(i).id == id) return i & 1; return 0; }
    /** Saved where there's a wall now. Out you come. */
    private void clear(rpg.actor.Actor a, float[] to) {
        if (a == null) return; int x = (int) Math.floor(a.x), y = (int) Math.floor(a.y + .5f), z = (int) Math.floor(a.z);
        if (g.vox.solid(x, y, z) && g.objects.furnitureAt(x, y, z) == null) g.teleport(a, to[0], to[1], to[2]);   // a chair's solid too, and that's where he's supposed to be
    }
    private boolean loaded;
    /** The whole base to this hour's posts at once. */
    public void muster() { nextGarrison = 0; garrison(); }
    void garrison() {
        if (g.time < nextGarrison) return;
        nextGarrison = g.time + 0.5;
        var base = DevCity.place("military");
        if (!base.has("gate0")) return;
        if (loaded) { loaded = false; if (g.player != null && base.inside(g.player.x, g.player.z)) clear(g.player, base.point("gather")); for (Npc n : posts) if (n.alive && !n.seated && base.inside(n.x, n.z)) clear(n, base.point("gather")); }
        double hour = g.state.hourOfDay();
        int patrolPoints = 0; while (base.has("patrol"+patrolPoints)) patrolPoints++;
        watch(base, hour, patrolPoints);
        for (int i=0; i<posts.size(); i++) {
            Npc n = posts.get(i);
            if (!n.alive || assignments.containsKey(n.id) || returning.containsKey(n.id) || n.duty!=null || n.fightTarget!=0 || n.hunt!=null
                    || n.ragdoll!=0 || g.law.inCustody(n) || n.routine==null) continue;
            String act = activityFor(i, hour); int slot = -1, coming = -1;
            for (int k = 0; k < SLOTS; k++) { if (guard[k] == n) slot = k; if (relief[k] == n) coming = k; }
            if (slot >= 0) act = slot < 2 ? "gate" : "patrol"; else if (coming >= 0) act = "relief"; else if (g.state.minutes < off.getOrDefault(n.id, 0d) && !act.equals("mess")) act = "barracks";
            float[] at;
            switch (act) {
                case "gate" -> at = post(base, slot);
                case "relief" -> { float[] p = coming < 2 ? post(base, coming) : base.point("patrol" + way(coming, patrolPoints)); at = coming < 2 ? new float[]{p[0] + 1.6f, p[1], p[2]} : p; }
                case "patrol", "rounds" -> {
                    int w = waypoint.getOrDefault(n.id, (i*3) % patrolPoints);
                    float[] p = base.point("patrol"+w);
                    if (Math.hypot(n.x-p[0], n.z-p[2]) < 1.8) { w = (w+1) % patrolPoints; waypoint.put(n.id, w); p = base.point("patrol"+w); }
                    else waypoint.putIfAbsent(n.id, w);
                    at = p;
                }
                case "barracks", "mess" -> at = base.point("bunk"+i%52);   // Alex: his own. Dinner used to be at the bunk of the man seven along, who was stood in it
                case "yard" -> at = base.point("yard"+(i/4%12));   // every fourth man's out here at once: i%12 put eleven of them on three spots
                default -> at = new float[]{n.routine.postX, n.routine.postY, n.routine.postZ};
            }
            String was = activity.put(n.id, act);
            if (at[0]!=n.postX || at[2]!=n.postZ) {
                n.postX = n.dutyX = at[0]; n.postZ = n.dutyZ = at[2]; n.postY = at[1];
                if (!act.equals(was)) n.nextThink = 0;
            }
        }
    }
    /** What soldier i is doing at this hour (off-shift hours leave them to the ordinary routine: the bunk, a meal). */
    static String activityFor(int i, double hour) {
        if (i<3) return "post";
        if (hour>=7.5 && hour<8.5 || hour>=13 && hour<13.5) return "post";
        if (hour>=12 && hour<13 || hour>=18 && hour<19) return "mess";
        if (hour<6.5 || hour>=22) return "barracks";
        int block = (int) Math.floor(hour * 60 / 40);
        String r = ROTATION[Math.floorMod(i + block, ROTATION.length)];
        return r.equals("drill") ? "post" : r;
    }

    public Map<String,Object> save() {
        List<Object> pairs=new ArrayList<>();
        assignments.forEach((unit,id)->pairs.add(List.of(unit,id)));
        List<Object> trips=new ArrayList<>();
        returning.forEach((unit,id)->trips.add(List.of(unit,id)));
        Map<String,Object> kits=new LinkedHashMap<>();
        issued.forEach((unit,list)->kits.put(String.valueOf(unit),new ArrayList<>(list)));
        Map<String,Object> m=new LinkedHashMap<>(Map.of("incidents",new ArrayList<>(authorizations),"units",pairs,
                "returning",new ArrayList<>(returning.keySet()),"trips",trips,"recalling",new ArrayList<>(recalling)));
        m.put("armory",new LinkedHashMap<>(armory));
        m.put("issued",kits);
        m.put("losses",losses);
        return m;
    }
    public void load(Map<String,Object> m) {
        authorizations.clear(); assignments.clear(); loaded = true;
        if (m.get("incidents") instanceof List<?> ids) for (Object id:ids) authorizations.add(((Number)id).longValue());
        nextCheck=0;
        returning.clear();
        recalling.clear();
        if (m.get("recalling") instanceof List<?> pending) for (Object id:pending) recalling.add(((Number)id).longValue());
        Set<Long> roster=new LinkedHashSet<>();
        for (Npc n : posts) {
            roster.add(n.id);
            city.money.openResident(n.id,n.name);
            if (n.duty!=null && (n.duty.kind==Duty.Kind.CORDON || n.duty.kind==Duty.Kind.PURSUE)) n.duty=null;
        }
        if (m.get("units") instanceof List<?> rows) for (Object row:rows) {
            var pair=(List<?>)row;
            long unit=((Number)pair.get(0)).longValue();
            long incident=((Number)pair.get(1)).longValue();
            if (roster.contains(unit) && authorizations.contains(incident)) assignments.put(unit,incident);
        }
        if (m.get("trips") instanceof List<?> trips) {
            for (Object row:trips) {
                var pair=(List<?>)row;
                long unit=((Number)pair.get(0)).longValue();
                if (roster.contains(unit)) returning.put(unit,((Number)pair.get(1)).longValue());
            }
        } else if (m.get("returning") instanceof List<?> ids) {
            for (Object id:ids) if (roster.contains(((Number)id).longValue())) returning.put(((Number)id).longValue(),0L);
        }
        assignments.keySet().removeAll(returning.keySet());
        if (m.get("armory") instanceof Map<?,?> stock) { armory.clear(); stock.forEach((k,v)->armory.put(String.valueOf(k),((Number)v).intValue())); }
        issued.clear();
        if (m.get("issued") instanceof Map<?,?> kits) kits.forEach((k,v)->{
            long unit=Long.parseLong(String.valueOf(k));
            if (!roster.contains(unit) || !(v instanceof List<?> l)) return;
            List<String> got=new ArrayList<>(); for (Object o:l) got.add(String.valueOf(o));
            issued.put(unit,got);
            if (g.actor(unit) instanceof Npc n) { var on=duty(false); if (got.contains(HELMET)) on.put("hat",HELMET); if (got.contains(VEST)) on.put("outer",VEST); city.wardrobe.dress(n,on); n.fitBody(); }
        });
        if (m.get("losses") instanceof Number lost) losses=lost.longValue();
        for (Npc n:posts) if (n.duty!=null && n.duty.kind==Duty.Kind.RETURN_POST
                && !Objects.equals(returning.get(n.id),n.duty.incident)) n.duty=null;
    }
}
