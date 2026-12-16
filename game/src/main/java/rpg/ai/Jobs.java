package rpg.ai;

import astratto.ai.Behavior;
import astratto.ai.TaskNetwork;
import java.util.List;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.objects.Node;
import rpg.world.Places;
import static astratto.ai.Behavior.Status.*;

/**
 * Occupational opportunity queries and small committed task networks (astratto.ai.TaskNetwork): a calling is a list of
 * steps, each with the condition that makes it worth doing and the behaviour that does it; the first whose condition
 * holds is worked until it ends, and a step that keeps failing is rested while the rest of the day goes on. Needs and
 * threats remain the utility brain's job.
 */
final class Jobs {
    private final Rpg g;
    private final Brain brain;
    Jobs(Rpg g, Brain brain) { this.g=g; this.brain=brain; }

    void tick(Npc n, float dt) {
        if(g.interact.of(n)!=null || n.cs.busy()) { g.ai.desire(n,AiSystem.A_HOLD); return; }
        if(n.profession==Profession.CARPENTER && brain.mend(n)) return;
        if(unload(n))return;
        if(n.profession==Profession.LAKE_NET_FISHERMAN){net(n);return;}
        if(n.job==null)n.job=network(n.profession);
        if(n.job.tick(n)==FAILURE) {
            n.jobFailAt=g.time;
            // (0.4.2, gamefixes: fishers still did not fish) a fisher with no water to work just now (the tide out, a
            // storm, the spot taken) tends their gear on the bank of the nearest water their gear fits, facing it
            if(n.profession.family==Npc.Role.FISHERMAN && byTheWater(n))return;
            tendWorkplace(n);
        }
        else n.lastOutcome=n.profession.title+": "+n.job.active();
    }

    /** (0.4.6) How long (s) after a step of the trade fails the worker stays where they are before going about the workplace. */
    static final double TEND_SETTLE = rpg.Tuning.f("ai.tendHold", 3f);

    /** Keeping a workplace while there is no work: at their post, making ready, until there is work again. */
    private void tendWorkplace(Npc n) {
        // (0.4.6, gamefixes: AI spun in circles) a step of the trade that has just failed is tried again from where the
        // worker stands: walking off toward the workplace and back each time sent them round on the spot
        if (g.time - n.jobFailAt < TEND_SETTLE) { g.ai.desire(n, AiSystem.A_HOLD); n.lastOutcome = n.profession.title + ": making ready while there is no work"; return; }
        if (brain.goTo(n, n.postX, n.postZ, false, 1.3f)) g.ai.desire(n, AiSystem.A_IDLE);
        n.lastOutcome = n.profession.title + ": keeping the workplace while there is no work";
    }

    // ------------------------------------------------------------------ the lake net
    private void net(Npc n) {
        var out=netOf(n);
        if(out!=null) {
            if(!(g.objects.get(out.source) instanceof Node site)){haul(n,out);return;}
            boolean late=lateForNets();
            // (0.4.2, gamefixes: the fisher stood at her post staring at the player while her net soaked) she keeps watch on
            // the net from the bank beside it, facing it
            if(!late && !out.due(g)){float[] watch=g.ai.standSpot(n,site);if(brain.goTo(n,watch[0],watch[1],false,1.2f))n.wantYaw=(float)Math.atan2(-(out.x-n.x),-(out.z-n.z));
                n.lastOutcome="watching the net from the bank; "+out.contents.count(site.product)+" in it so far";return;}
            // the net is out on the water: hauled in from the bank, within arm's and rope's reach - catch, net and all
            float[] bank=g.ai.standSpot(n,site);
            if(brain.goTo(n,bank[0],bank[1],false,0.8f) && Math.hypot(n.x-out.x,n.z-out.z)<3.5f) haul(n,out);
            else n.lastOutcome=late?"hauling the net in before dark":"going to haul in a full net";
            return;
        }
        if(lateForNets()){brain.goTo(n,n.postX,n.postZ,false,1);n.lastOutcome="no net out after dark";return;}
        Node site=site(n);
        if(site==null){g.ai.desire(n,AiSystem.A_HOLD);n.lastOutcome="no eligible lake and net";return;}
        float[] bank=g.ai.standSpot(n,site);
        if(brain.goTo(n,bank[0],bank[1],false,0.8f)) {
            List<ItemStack> tools=n.has(Items.FISHING_NET,1)?n.takeItems(Items.FISHING_NET,1):List.of();
            if(tools.isEmpty() && n.main()==Items.FISHING_NET){tools=List.of(n.eq.get(ItemDef.Slot.MAIN));n.eq.set(ItemDef.Slot.MAIN,null);}
            if(tools.isEmpty())return;
            var net=new rpg.objects.FishingNet(g.state.newEntityId(),n.id,site.id,site.x,rpg.world.Ground.at(site.x, site.z)-0.1f,site.z,g.state.minutes+4);
            net.laidAt=g.state.minutes;
            for(var tool:tools)net.contents.add(tool);g.objects.add(net);n.dutyTarget=net.id;
        }
    }

    /** The lake net this fisher has out on the water, if any. */
    rpg.objects.FishingNet netOf(Npc n) {
        for(var object:g.objects.all())if(object instanceof rpg.objects.FishingNet net && net.owner==n.id && !net.removed)return net;
        return null;
    }

    /** Evening and night: nets come in and none go out (they were left soaking in the spot for good). */
    boolean lateForNets() {
        double hour=g.state.hourOfDay();
        return hour>=20 || hour<6;
    }

    /** Takes in a net: what was caught and the net itself go to the fisher's pack (what will not fit lands at their feet). */
    private void haul(Npc n,rpg.objects.FishingNet net) {
        for(var item:net.contents.stacks()){if(n.canStore(item))n.store(item);else g.objects.drop(item,n.x,n.y+0.4f,n.z);}
        net.contents.clear();net.removed=true;
        if(n.dutyTarget==net.id)n.dutyTarget=0;
        n.lootStarted=g.time;n.lootUntil=g.time+0.9;n.reachX=net.x;n.reachY=net.y;n.reachZ=net.z;
        n.lastOutcome="hauled the lake net in";
        g.state.commit("NetHauled",n.id,0,Places.jurisdiction(n.x,n.z),0,n.name+" hauls in the lake net");
    }

    /**
     * (0.2.2, gamefixes: the fisherman stopped working with a full pack) a worker whose pack is full - or as good as - takes
     * the day's take home and puts it away before anything else, and works again once there is room. Tools of the trade
     * and what they wear never leave them.
     */
    private boolean unload(Npc n) {
        int free=n.inv.freeSlots();
        if(!n.unloading && free>1)return false;
        ItemDef goods=null; int most=0;
        for(ItemStack item:n.inv.stacks())if(cargo(item) && n.count(item.def)>g.repairs.reserved(n,item.def) && n.count(item.def)>most){most=n.count(item.def);goods=item.def;}
        if(goods==null || n.unloading && free>=6){n.unloading=false;return false;}
        if(!n.unloading)g.state.commit("PackFull",n.id,0,Places.jurisdiction(n.x,n.z),0,n.name+" ("+free+" free) takes "+goods.name+" home");
        n.unloading=true;
        if(!brain.goTo(n,n.homeX,Brain.homeLevel(n),n.homeZ,false,1.2f)){n.lastOutcome=n.profession.title+": pack full, taking "+goods.name.toLowerCase()+" home";return true;}
        int stored=Math.max(0,n.count(goods)-g.repairs.reserved(n,goods));
        for(ItemStack s:n.takeItems(goods,stored))g.state.burn(s.def,s.amount);
        g.state.commit("PutAway",n.id,0,Places.jurisdiction(n.x,n.z),0,stored+" "+goods.name+" put away at home");
        n.lastOutcome=n.profession.title+": put "+stored+" "+goods.name.toLowerCase()+" away at home";
        return true;
    }
    /** What a worker can part with to make room: neither a tool, nor anything it could wear or wield. */
    private static boolean cargo(ItemStack item) {
        return item.def.toolSkill==null && !item.def.equippable() && item.def!=Items.FISHING_NET;
    }

    // ------------------------------------------------------------------ the task network
    /**
     * (0.4.6, gamefixes: AI still spun in circles) how long (s) a calling's step that failed is set aside before it is
     * tried again: a worker whose step failed turned for it again the next moment, and so round and round on the spot;
     * now the failed step rests and the rest of the day goes on.
     */
    static final double METHOD_REST = rpg.Tuning.f("ai.jobMethodRest", 45f);
    /** (0.4.6) How many failures in a row of a calling's step set it aside. */
    static final int METHOD_FAILS = rpg.Tuning.i("ai.jobMethodFails", 3);

    /** A calling's step that rests after it fails (see {@link #METHOD_REST}). */
    private TaskNetwork.Method<Npc> step(String name, java.util.function.Predicate<Npc> when, java.util.function.Function<Npc, Behavior.Node<Npc>> how) {
        return new TaskNetwork.Method<>(name, n -> n.methodRest.getOrDefault(name, -1.0) <= g.time && when.test(n), n -> {
            Behavior.Node<Npc> inner = how.apply(n);
            return new Behavior.Node<>() {
                @Override public Behavior.Status tick(Npc p) {
                    Behavior.Status st = inner.tick(p);
                    // a step that fails again and again (not once - a swing refused mid-blow is tried again at once) rests
                    // (failures counted at most one a half second: a refusal repeated over a few frames is one failure)
                    if (st == FAILURE && g.time - p.methodFailAt.getOrDefault(name, -9.0) >= 0.5) {
                        p.methodFailAt.put(name, g.time);
                        if (p.methodFails.merge(name, 1, Integer::sum) >= METHOD_FAILS) { p.methodRest.put(name, g.time + METHOD_REST); p.methodFails.remove(name); }
                    }
                    else if (st == SUCCESS) p.methodFails.remove(name);
                    return st;
                }
                @Override public void reset() { inner.reset(); }
            };
        });
    }

    private TaskNetwork<Npc> network(Profession occupation) {
        return new TaskNetwork<>(List.of(
            step("harvest or sow a plot", n->n.profession==occupation && occupation.family==Npc.Role.FARMER && plot(n)!=null, n->tend(n,plot(n))),
            step("shear a sheep", n->n.profession==occupation && occupation==Profession.SHEPHERD && sheep(n)!=null, n->shear(n,sheep(n))),
            step("fish a suitable water", n->n.profession==occupation && site(n)!=null, n->gather(n,site(n)))
        ));
    }

    // ------------------------------------------------------------------ the land and the flock
    /** A plot of the farmer's own that wants them: ripe to pick, or bare with seed in hand to sow. */
    private rpg.world.Farming.Plot plot(Npc n) {
        if(g.farming==null)return null;
        var ripe=g.farming.ripeFor(n.id,n.x,n.z);
        if(ripe!=null && n.inv.freeSlots()>1)return ripe;
        return g.farming.emptyFor(n.id,n.x,n.z);
    }
    private Behavior.Node<Npc> tend(Npc n,rpg.world.Farming.Plot plot) {
        return Behavior.sequence(List.of(approach(plot.x,plot.z,1.0f),person->{
            person.wantYaw=(float)Math.atan2(-(plot.x-person.x),-(plot.z-person.z));
            return g.interact.request(person,plot,plot.crop!=null?"harvest":"sow").rejected()?FAILURE:SUCCESS;}));
    }
    /** (0.3.5) The nearest grown sheep with its fleece on (shears in hand). */
    private rpg.animal.Animal sheep(Npc n) {
        if(g.animals==null || !n.has(Items.SHEARS,1) && n.main()!=Items.SHEARS)return null;
        rpg.animal.Animal best=null;float bd=80;
        for(var a:g.animals.all())if(a.alive && a.loaded && a.species==rpg.animal.Species.SHEEP && !a.baby && g.state.minutes-a.lastShorn>rpg.animal.Animals.FLEECE_REGROW){float d=n.distTo(a);if(d<bd){bd=d;best=a;}}
        return best;
    }
    private Behavior.Node<Npc> shear(Npc n,rpg.animal.Animal a) {
        return Behavior.sequence(List.of(person->brain.goTo(person,a.x,a.z,false,1.2f)?SUCCESS:RUNNING,person->{
            if(person.main()!=Items.SHEARS)g.items.equipFirst(person,Items.SHEARS,ItemDef.Slot.MAIN,g.state.newRequestId());
            person.wantYaw=(float)Math.atan2(-(a.x-person.x),-(a.z-person.z));
            return g.interact.request(person,a,"shear").rejected()?FAILURE:SUCCESS;}));
    }
    private Behavior.Node<Npc> approach(float x,float z,float range) { return n->brain.goTo(n,x,z,false,range)?SUCCESS:RUNNING; }

    // ------------------------------------------------------------------ the water
    private Behavior.Node<Npc> gather(Npc n,Node node) {
        ItemDef tool=node.needs;
        if(tool!=null && n.main()!=tool)g.items.equipFirst(n,tool,ItemDef.Slot.MAIN,g.state.newRequestId());
        float[] spot=g.ai.standSpot(n,node);
        return Behavior.sequence(List.of(
            Behavior.condition(person->!node.removed && !node.depleted()),
            person->!safe(node,person)?FAILURE:brain.goTo(person,spot[0],spot[1],false,0.7f)?SUCCESS:RUNNING,   // (0.5.0) given up once no way is found to it
            person->{if(!safe(node,person) || node.refusal(person)!=null)return FAILURE;
                person.wantYaw=(float)Math.atan2(-(node.x-person.x),-(node.z-person.z));
                return g.interact.request(person,node,"gather").rejected()?FAILURE:SUCCESS;}
        ));
    }
    private boolean safe(Node node,Npc n) {
        if (n.unreachable.getOrDefault(node.id,-1.0) > g.time) return false;
        if(node.owner!=0 && node.owner!=n.id || node.depleted())return false;
        return (g.chemistry.objectState(node.id)&astratto.bridge.AstrattoNative.CHEM_BURNING)==0;
    }
    /** The nearest fishing water this fisher may work now, with the fewest others on it. */
    private Node site(Npc n) {
        if(n.profession.family!=Npc.Role.FISHERMAN)return null;
        Node best=null;float score=Float.MAX_VALUE;
        for(Node node:g.objects.nodes) {
            if(node.kind!=Node.Kind.FISH || !fishing(n,node) || n.skills.level(node.skill)<node.level || !safe(node,n))continue;
            if(!ZonePolicy.withinReach(n,node.x,node.z))continue;
            // (0.2.9) others already at a spot send this worker to the next one, or another side of it;
            // (0.4.2) a river's spot is one angler's; a lake's shore, a quay or a beach holds two side by side
            int others=g.ai.workersOn(node,n);
            if(others>=(node.waters==Node.Waters.RIVER?1:2))continue;
            float distance=n.distTo(node.x,node.z)+others*6;
            if(distance<score){score=distance;best=node;}
        }
        return best;
    }

    /**
     * (0.4.2) A fisher's own water if there is one in reach (a river fisher's river), else any water their gear fits
     * (a river fisher posted by the harbour rod-fishes from the quay rather than standing idle). Never the open sea's
     * deep water without the deep-water fisher's calling.
     */
    private boolean fishing(Npc n,Node node) {
        if(speciality(n,node))return true;
        if(node.kind!=Node.Kind.FISH || node.needs==null || !n.has(node.needs,1) && n.main()!=node.needs || node.waters==Node.Waters.OFFSHORE)return false;
        return !ownWaterInReach(n);
    }
    /**
     * Whether any water of the fisher's own calling lies within their reach (the waters looked over once a minute).
     * (0.5.0) water the fisher has just found no way to is not theirs to wait on.
     */
    private boolean ownWaterInReach(Npc n) {
        Double until=ownWaterUntil.get(n.id);
        java.util.List<Node> own=ownWater.get(n.id);
        if(until==null || until<=g.time || own==null) {
            own=new java.util.ArrayList<>();
            for(Node node:g.objects.nodes)if(node.kind==Node.Kind.FISH && speciality(n,node) && ZonePolicy.withinReach(n,node.x,node.z))own.add(node);
            ownWater.put(n.id,own);ownWaterUntil.put(n.id,g.time+60);
        }
        for(Node node:own)if(n.unreachable.getOrDefault(node.id,-1.0)<=g.time)return true;
        return false;
    }
    private final java.util.Map<Long,java.util.List<Node>> ownWater=new java.util.HashMap<>();
    private final java.util.Map<Long,Double> ownWaterUntil=new java.util.HashMap<>();
    /** Gear on the bank: the stand spot of the nearest fishing water in reach their gear fits, facing the water. */
    private boolean byTheWater(Npc n) {
        Node best=null;float bd=Float.MAX_VALUE;
        for(Node node:g.objects.nodes) {
            if(node.kind!=Node.Kind.FISH || node.needs==null || !n.has(node.needs,1) && n.main()!=node.needs || !ZonePolicy.withinReach(n,node.x,node.z))continue;
            float d=n.distTo(node.x,node.z);if(d<bd){bd=d;best=node;}
        }
        if(best==null)return false;
        float[] bank=g.ai.standSpot(n,best);
        if(brain.goTo(n,bank[0],bank[1],false,1.2f)) {
            n.wantYaw=(float)Math.atan2(-(best.x-n.x),-(best.z-n.z));
            g.ai.desire(n,AiSystem.A_HOLD);
        }
        float tide=(float)Math.sin(g.state.minutes/180*Math.PI);
        n.lastOutcome=n.profession.title+": mending gear on the bank of "+water(best.name)
                +(g.timeSystem.weather.rain>0.75f?" (too rough to fish)":tide<-0.2f && n.profession==Profession.COASTAL_FISHERMAN?" (the tide is out)":"");
        return true;
    }
    /** "the river" from "Fishing spot (rod, the river)"; the name itself otherwise. */
    private static String water(String spot) {
        int comma=spot.indexOf(", "),close=spot.lastIndexOf(')');
        return comma>0 && close>comma ? spot.substring(comma+2,close) : spot;
    }
    private boolean speciality(Npc n,Node node) {
        if(node.kind!=Node.Kind.FISH || node.needs==null || !n.has(node.needs,1) && n.main()!=node.needs)return false;
        float tide=(float)Math.sin(g.state.minutes/180*Math.PI);
        boolean severe=g.timeSystem.weather.rain>0.75f;
        return switch(n.profession) {
            case RIVER_FISHERMAN -> node.waters==Node.Waters.RIVER;
            case COASTAL_FISHERMAN -> node.waters==Node.Waters.COAST && tide>-0.2f && !severe;
            case DEEP_WATER_FISHERMAN -> node.waters==Node.Waters.OFFSHORE && !severe;
            case SHELLFISH_GATHERER -> node.waters==Node.Waters.SHORE && tide<0.2f && node.product==Items.RAW_CRAB;
            case LAKE_NET_FISHERMAN -> node.waters==Node.Waters.LAKE && node.needs==Items.FISHING_NET;
            default -> false;
        };
    }
}
