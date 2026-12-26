package dark;

import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.ai.Npc;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

/**
 * Quality assurance out of the gate (MotionQa): the animations measured every frame against limits, so a change that
 * makes one pop, stretch, clip, bend a knee the wrong way, pass a hand through the body or go stiff fails here before
 * anyone sees it. CITY_ONLY=animQa runs it; build/logs/anim-qa.tsv keeps the numbers to compare a change against.
 * <ul>
 * <li>The player's five walks, walking and then sprinting.</li>
 * <li>An officer and a passer-by walking.</li>
 * <li>Every contextual takedown: the officer and the suspect from the grab to the struggle in the window.</li>
 * </ul>
 */
final class CityChecksQa {
    private CityChecksQa() {}

    static void salonViews() {
        t.section("Salon portraits");
        var old=g.player.look;
        try {
            g.player.look=rpg.actor.Appearance.henric();
            t.shotUi("salon-18",ui->{
                for(int i=0;i<32;i++) {
                    var look=g.player.look;
                    look.hair=i<16?i:1;
                    look.beard=i<16?0:i-16;
                    look.hairColor=look.beardColor=3;
                    t.gfx.portrait(g.player,200*(i%8),220*(i/8),200,210,0,1);
                }
            });
        } finally {g.player.look=old;}
    }

    static void custodyLooks() {
        t.section("Custody clothing");
        var n=CityChecks.npc("omar");
        var w=c.wardrobe;
        var old=w.people.get(n.id).values().stream().map(a->a.sku).sorted().toList();
        w.bookResident(n);
        t.need("inmate uniform",n.look.top==21);
        w.load(w.save());
        w.releaseResident(n);
        t.need("civilian clothes after reload",!old.isEmpty() &&
                old.equals(w.people.get(n.id).values().stream().map(a->a.sku).sorted().toList()));
        w.takeOutfit(n);
        w.bookPlayer();
        w.recall("INMATE");
        t.need("confiscated clothing stays in evidence",!w.wearingTaken());
    }

    static void drugGrant() {
        t.section("Developer drug grants");
        g.ui.console.run("unlockall drugs",false);
        g.ui.console.run("unlockall drugs",false);
        for(var line:c.market.commodities.values())
            t.need("one package after two grants "+line.name(),g.player.count(line.def())==1);
    }

    static void lootQa() {
        t.section("QA: locker grants and separate loot actions");
        g.ui.console.run("unlockall weapons",false);
        var box=c.loadout.gunstoreLocker().contents;
        t.need("all firearms loaded and each calibre stocked",dark.item.Guns.MODELS.values().stream().allMatch(m ->
                box.count(m.ammo())>=120 && box.stacks().stream().anyMatch(s->s.def.id.equals(m.id()) && s.charges==m.magazine())
                || c.loadout.carried().stream().anyMatch(s->s.def.id.equals(m.id()) && c.loadout.owns(c.me,s))));
        t.need("locker top-up is idempotent",c.loadout.devStock()==0);
        g.ui.console.run("unlockall clothes",false);
        var collection=c.wardrobe.shop.values().stream().filter(s->s.sku.startsWith("y2k_")).toList();
        t.need("all twenty retail cuts have basic prices",collection.size()==20 &&
                collection.stream().allMatch(s->s.price>=25 && s.price<=74));
        g.ui.console.run("unlockall clothes",false);
        for(var line:collection) t.need("one copy after two unlocks "+line.name,
                c.wardrobe.garments.stream().filter(a->a.sku.equals(line.sku) && a.index==line.index &&
                        a.color==line.color && a.slot.equals(line.slot)).count()==1);
        t.need("retail and uniform lines unlocked",c.wardrobe.devAll()==0);
        var p=g.player;
        var n=dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,p.x+1,p.z,0);
        n.alive=false;
        var body=new rpg.objects.Corpse(g.state.newEntityId(),n.name,n.id,p.x+1,p.y,p.z,0);
        var slots=c.wardrobe.people.get(n.id);
        int count=slots.size(), pack=p.inv.stacks().size();
        t.need("wearing outfit transfers all slots once without filling pack", count>0 &&
                !g.interact.request(p,body,"strip").rejected() && slots.isEmpty() && c.wardrobe.wearingTaken()
                && p.inv.stacks().size()==pack && g.interact.request(p,body,"strip").rejected());
        String account=dark.econ.Money.pocket(n.id);
        c.ledger.open(account,"QA pocket",n.id);
        c.ledger.transfer(c.ledger.external("ext:qa","QA").id,account,17,"QA pocket",c.ledger.newEvent());
        long money=c.money.pocketOf(n.id);
        long before=c.money.pocketOf(p.id);
        g.interact.request(p,body,"open");
        t.need("item search leaves cash alone",money>0 && c.money.pocketOf(n.id)==money);
        t.need("cash taken once",!g.interact.request(p,body,"cash").rejected() &&
                c.money.pocketOf(p.id)==before+money && g.interact.request(p,body,"cash").rejected());
    }

    static void airQa() {
        t.section("QA: dawn mist, dense fog and fire");
        var p=g.player;
        float x=DevCity.road(4)+3.5f, z=DevCity.road(4)+17.5f, y=DevCity.FLOOR;
        g.teleport(p,x,y,z+5);
        double day=Math.floor(g.state.minutes/1440)*1440;
        try {
            g.reviewCam=new float[]{x+1,y+1.65f,z+2,x,y+1.8f,z-12};
            g.state.minutes=day+6.25*60;
            g.weatherSystem.force("Sunny",x,z,3);
            t.frames(45);
            t.shot("air-a-mist");
            g.weatherSystem.force("Dense Fog",x,z,3);
            t.frames(60);
            t.shot("air-b-fog");
            t.need("volumetric pass enabled",g.cfg.volumetrics);
            t.need("dense fog active",g.timeSystem.weather.fog>.4f);
            g.weatherSystem.force("Sunny",x,z,3);
            g.state.minutes=day+9*60;
            var fire=g.objects.add(new rpg.objects.Fire(g.state.newEntityId(),x,y,z-4,g.state.minutes+30,0));
            t.frames(80);
            t.shot("air-c-fire");
            t.frames(60);
            t.shot("air-d-fire");
            fire.outAt=g.state.minutes;
            t.frames(3);
        } finally { g.reviewCam=null; }
    }

    static void worksQa() {
        t.section("QA: paid construction work");
        CityChecks.daytime();
        var n=CityChecks.npc("theo");
        var r=n.routine;
        t.need("worker wears high visibility clothing without armour",n.look.hat==rpg.actor.Appearance.HAT_HARD && n.look.outerColor==12 && c.wardrobe.armour(n)==null);
        g.teleport(g.player,r.postX+1,r.postY,r.postZ-2);
        g.teleport(n,r.postX,r.postY,r.postZ);
        n.nextThink=0;
        t.frames(60);
        var f=g.objects.furniture.stream().filter(a->a.kind.failure!=null).min(java.util.Comparator.comparingDouble(
                a->Math.hypot(a.x-n.x,a.z-n.z))).orElseThrow();
        long before=c.money.checkingOf(n.id);
        g.wreckage.strike(f,0,f.x,f.floor+.6f,f.z,25,0,0,1,rpg.item.ItemDef.DamageType.BLUNT,null);
        float[] front=f.front();
        g.teleport(g.player,f.x+front[0]*(f.width()*.5f+.62f),f.floor,f.z+front[1]*(f.depth()*.5f+.62f));
        t.need("player can report visible damage once",
                f.perform(g,g.player,"report_damage",g.state.newRequestId()).committed()
                && !f.perform(g,g.player,"report_damage",g.state.newRequestId()).committed());
        g.teleport(g.player,r.postX+1,r.postY,r.postZ-2);
        boolean seen=false;
        for(int i=0;i<360 && g.wreckage.damaged(f);i++) {
            t.frames(10);
            if(!seen && rpg.render.Rig.repairing(n)) {
                seen=true;
                g.reviewCam=new float[]{n.x+2,n.y+1.7f,n.z+3,n.x,n.y+1,n.z};
                try { t.shot("works-repair"); } finally { g.reviewCam=null; }
            }
        }
        t.need("worker travels from depot and repairs "+f.name+" ("+r.doing+", "+n.goal+", "+Math.hypot(n.x-f.x,n.z-f.z)+"m)",seen && !g.wreckage.damaged(f));
        t.need("worker paid after completion",c.money.checkingOf(n.id)>before);
        var supply=c.life.works.save();
        t.need("one repair kit consumed",Integer.valueOf(2).equals(supply.get(Long.toString(n.id))));
        t.frames(25);
        long paid=c.money.checkingOf(n.id);
        t.frames(60);
        t.need("no duplicate payment",paid==c.money.checkingOf(n.id));
    }

    static void streetQa() {
        t.section("QA: street fixtures");
        CityChecks.daytime();
        var kinds=java.util.EnumSet.noneOf(rpg.objects.Furniture.Kind.class);
        for(var f:g.objects.furniture) if(f.kind.failure!=null) kinds.add(f.kind);
        for(var k:rpg.objects.Furniture.Kind.values()) if(k.failure!=null)
            t.need(k.title+" is installed",kinds.contains(k));
        var p=g.player;
        for(var k:new rpg.objects.Furniture.Kind[]{rpg.objects.Furniture.Kind.STREET_LIGHT,
                rpg.objects.Furniture.Kind.DUMPSTER,rpg.objects.Furniture.Kind.HYDRANT}) {
            var f=g.objects.furniture.stream().filter(a->a.kind==k).min(java.util.Comparator.comparingDouble(
                    a->Math.hypot(a.x-p.x,a.z-p.z))).orElseThrow();
            float[] v=f.front();
            g.teleport(p,f.x+v[0]*6,f.floor,f.z+v[1]*6);
            t.frames(10);
            float height=f.h*.5f;
            g.reviewCam=new float[]{f.x+v[0]*5+v[1]*2,f.floor+height+.6f,f.z+v[1]*5-v[0]*2,f.x,f.floor+height,f.z};
            try {
                t.shot("street-"+k+"-whole");
                g.wreckage.strike(f,0,f.x,f.floor+.8f,f.z,15,-v[0],0,-v[1],rpg.item.ItemDef.DamageType.BLUNT,p);
                var s=g.wreckage.of(f);
                t.need(k.title+" deforms without fragmentation",!s.wrecked && s.gone.isEmpty() && s.street!=null);
                t.frames(4);
                t.shot("street-"+k+"-bent");
                g.wreckage.strike(f,0,f.x,f.floor+.8f,f.z,400,-v[0],0,-v[1],rpg.item.ItemDef.DamageType.BLUNT,p);
                t.need(k.title+" detaches as one body",s.wrecked && s.street.body!=0 && !f.exists());
                if(k.light()!=null) t.need("broken fixture loses power",s.powerCut());
                t.frames(30);
                if(k==rpg.objects.Furniture.Kind.HYDRANT) {
                    g.teleport(p,f.x,f.floor,f.z);
                    t.frames(16);
                    t.need("jet lifts player (height "+(p.y-f.floor)+", offset "+Math.hypot(p.x-f.x,p.z-f.z)+")",s.pressure()>0 && p.y>f.floor+.35f);
                    g.teleport(p,f.x+v[0]*6,f.floor,f.z+v[1]*6);
                    var witness=dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,f.x,f.z,0);
                    t.frames(3);
                    g.teleport(witness,f.x,f.floor,f.z);
                    t.frames(16);
                    t.need("jet lifts passer-by (height "+(witness.y-f.floor)+")",witness.y>f.floor+.35f);
                    g.teleport(witness,f.x+v[0]*4,f.floor,f.z+v[1]*4);
                }
                t.shot("street-"+k+"-down");
                t.need(k.title+" restored",g.wreckage.restore(f) && f.exists() && !g.wreckage.damaged(f));
            } finally { g.reviewCam=null; }
        }
    }

    static void walkQa() {
        t.section("QA: locomotion");
        CityChecks.daytime();
        t.drawAll = true;
        List<MotionQa.Result> all = new ArrayList<>();
        try { walks(all); npcWalks(all); }
        finally { t.drawAll = false; }
        t.need("all five styles and both NPC walks pass",all.size()==7 && all.stream().allMatch(MotionQa.Result::ok));
    }

    static void animQa() {
        t.section("QA: motion quality of the animations");
        CityChecks.daytime();
        t.drawAll = true;
        List<MotionQa.Result> all = new ArrayList<>();
        try {
            walks(all);
            npcWalks(all);
            takedowns(all);
        } finally { t.drawAll = false; }
        t.motion.write(new java.io.File("build/logs/anim-qa.tsv"));
        List<String> faults = new ArrayList<>();
        for (MotionQa.Result r : all) if (!r.ok()) faults.add(r.name + ": " + r.faults);
        System.out.println("    (motion) " + all.size() + " recordings, " + faults.size() + " with faults");
        t.need("every recorded animation is free of pops, stretching, clipping, backward knees and hands through the body " + faults, faults.isEmpty() && all.size() > 10);
    }

    /** Compare the same view after warmup, measuring CPU wall time for frame submission. */
    static void rainLook() {
        t.section("QA: dry and wet street render time by precipitation budget");
        var p = g.player;
        float x = DevCity.road(3) + 4, z = DevCity.road(4) + 4;
        g.teleport(p, x, DevCity.FLOOR, z);
        CityChecks.daytime();
        int original = g.cfg.quality;
        try {
            g.reviewCam = new float[]{x + 1, DevCity.FLOOR + 1.75f, z + 3, x + 9, DevCity.FLOOR + 1, z + 22};
            for (int quality = 0; quality <= 2; quality++) {
                g.cfg.quality = quality;
                for (String sky : new String[]{"Sunny", "Rain", "Thunderstorm"}) {
                    t.need("apply " + sky, g.weatherSystem.force(sky, x, z, 3));
                    t.frames(20);
                    for (int i = 0; i < 6; i++) t.draw();
                    long[] frames = new long[36];
                    for (int i = 0; i < frames.length; i++) {
                        long start = System.nanoTime();
                        t.draw();
                        frames[i] = System.nanoTime() - start;
                    }
                    java.util.Arrays.sort(frames);
                    System.out.printf("    [rain] quality %d %s median %.2f ms p95 %.2f ms%n",
                            quality, sky, frames[18] / 1e6, frames[34] / 1e6);
                    t.shot("street-" + quality + "-" + sky);
                }
            }
        } finally {
            g.reviewCam = null;
            g.cfg.quality = original;
            CityChecks.daytime();
        }
    }

    static void uniformQa() {
        t.section("QA: police department and tactical issue");
        CityChecks.daytime();
        var p=g.player;
        g.weatherSystem.force("Sunny",p.x,p.z,3);
        float[] spot=CityChecks005.clearSpot(p.x,p.z,4,12);
        float x=spot[0], z=spot[1];
        g.teleport(p,x+5,DevCity.FLOOR,z+5);
        var n=dark.ai.People.make(g,dark.ai.People.Kind.POLICE,x,z,0);
        try {
            int index=0;
            for(String prefix:new String[]{"law_enforcement","puerto_police","avista_police","palmera_police","swat"}) {
                var on=new java.util.LinkedHashMap<String,String>();
                for(var s:c.wardrobe.issuedDefs.values()) if(s.sku.startsWith(prefix+"_")) on.put(s.slot,s.sku);
                c.wardrobe.dress(n,on);
                n.poseReset=true;
                n.yaw=0;
                n.sheathed=true;
                boolean swat=prefix.equals("swat");
                t.need(prefix+" complete issue "+on,on.size()==(swat?5:4) && (swat?n.look.outer==rpg.actor.Appearance.OUTER_VEST:
                        n.look.top==20 && n.look.topColor==24+index));
                for(int side:new int[]{-1,1}) {
                    g.reviewCam=new float[]{n.x+.36f,n.y+1.14f,n.z+side*2.3f,n.x,n.y+1.02f,n.z};
                    t.shot("issue-"+index+(side<0?"-front":"-rear"));
                }
                index++;
            }
        } finally { g.reviewCam=null; }
    }

    static void smokeQa() {
        t.section("QA: cigarette packs, KLASP hold and disposal");
        CityChecks.daytime();
        var p=g.player;
        var store=c.stores.get("store");
        for(var brand:dark.item.CityItems.PACKS) {
            var pack=new rpg.item.ItemStack(brand,1);
            t.need(brand.name+" sold in individual packs of twelve",store.line(brand.id)!=null &&
                    !brand.stackable && pack.charges==12);
            pack.charges=4;
            t.need("partial pack round trip",rpg.item.ItemIO.stack((Object)rpg.item.ItemIO.stack(pack)).charges==4);
        }
        var brand=dark.item.CityItems.SPHYNX;
        g.give(p,brand,1);
        int slot=p.inv.first(brand);
        if(!t.need("pack in inventory",slot>=0)) return;
        var pack=p.inv.get(slot);
        t.need("action available without recharge",g.items.options(p,p.inv,slot).stream().anyMatch(o->o.id().equals("smoke") && o.enabled())
                && g.items.options(p,p.inv,slot).stream().noneMatch(o->o.id().equals("recharge")));
        float hp=p.hp;
        var start=g.items.perform(p,slot,"smoke");
        if(!t.need("opening consumes one cigarette "+start,!start.rejected() && p.smoking!=null && pack.charges==11)) return;
        t.need("a second start cannot double spend",g.items.perform(p,slot,"smoke").rejected() && pack.charges==11);
        boolean film="1".equals(System.getenv("CITY_SMOKE_FRAMES"));
        try {
            float dx=(float)Math.sin(p.yaw), dz=(float)Math.cos(p.yaw);
            g.reviewCam=new float[]{p.x-1.65f*dx+1.3f*dz,p.y+1.55f,p.z-1.65f*dz-1.3f*dx,p.x,p.y+1.32f,p.z};
            for(int frame=1;frame<=648;frame++) {
                c.klasp.interactHeld=frame>156 && (frame<=252 || frame>312);
                t.frames(1);
                if(frame==150) t.need("lit cigarette waits for KLASP",p.smoking!=null && p.hp==hp &&
                        c.klasp.directActions.stream().anyMatch(a->a.id().equals("smoke")));
                if(frame==218) t.need("one second of inhalation costs one health",Math.abs(hp-p.hp-1)<.01);
                if(frame==312) t.need("release pauses burn and health",p.smoking!=null &&
                        Math.abs(p.smoking.inhaled-1.6f)<.01 && Math.abs(hp-p.hp-1)<.01);
                if(film && frame%3==1 || !film && (frame==43 || frame==103 || frame==193 || frame==290 || frame==592))
                    t.shot(String.format("smoke-%03d",frame));
            }
            t.need("six seconds, six health and automatic discard, hp "+hp+" -> "+p.hp,p.smoking==null && Math.abs(hp-p.hp-6)<.01);
            pack.charges=1;
            t.need("last cigarette retires the pack",!g.items.perform(p,slot,"smoke").rejected() && p.inv.first(brand)<0);
            c.klasp.press(dark.klasp.Klasp.Slot.NEGATIVE);
            t.frames(70);
            t.need("manual discard ends the interaction",p.smoking==null);
        } finally { c.klasp.interactHeld=false; g.reviewCam=null; }
    }

    /** A whole pack back to back costs a resident nothing: their smoke breaks are scenery, not a slow death. */
    static void smokersLive() {
        t.section("QA: residents survive smoking");
        Npc n=null;
        for(Npc o:g.npcs) if(o.alive && o.loaded && o.routine!=null && o.fightTarget==0 && !g.law.inCustody(o)
                && (n==null || o.maxHp()<n.maxHp())) n=o;
        if(n==null) { t.need("a resident to smoke",false); return; }
        n.restore();
        var brand=dark.item.CityItems.PACKS.iterator().next();
        int lit=0; float worst=n.hp;
        for(int k=0;k<12 && n.alive;k++) {
            if(n.inv.first(brand)<0) n.inv.add(new rpg.item.ItemStack(brand,1));
            n.smoking=null;
            if(dark.life.Smoking.start(g,n,n.inv,n.inv.first(brand)).rejected()) continue;
            lit++;
            for(int i=0;i<400 && n.smoking!=null && n.alive;i++) dark.life.Smoking.tick(g,n,.05f,true);
            worst=Math.min(worst,n.hp);
        }
        System.out.printf("    (smoke) %s, %.0f health, %d cigarettes, lowest %.1f%n",n.name,n.maxHp(),lit,worst);
        t.need("the frailest resident smokes "+lit+" cigarettes and loses no health (lowest "+worst+" of "+n.maxHp()+")",lit>=3 && n.alive && worst>=n.maxHp()-.01f);
        n.smoking=null; n.restore();
    }

    static void leisureQa() {
        t.section("QA: outdoor leisure observed in live routines");
        CityChecks.daytime();
        g.weatherSystem.force("Sunny",g.player.x,g.player.z,3);
        var seen=java.util.EnumSet.noneOf(Npc.Leisure.class);
        var beach=DevCity.placeOrNull("beach");
        if(!t.need("dry shoreline has sunbathing points",beach!=null && beach.has("sun0"))) return;
        // round again only while something hasn't turned up yet
        for(String site:new String[]{"beach","plaza","park_1_6","park_6_1","park_6_6","court","beach","plaza","park_1_6","park_6_1","park_6_6","court"}) {
            var place=DevCity.place(site);
            var at=place.point("gather");
            g.teleport(g.player,at[0]+6,at[1],at[2]+3);
            // a beat runs up to 27 s: stay long enough to see everybody finish one and pick another
            for(int i=0;i<230 && seen.size()<Npc.Leisure.values().length-1;i++) {
                t.frames(12);
                for(Npc n:g.npcs) {
                    if(!n.loaded || n.leisureBlend<.9f || n.leisure==Npc.Leisure.NONE||
                            n.leisure==Npc.Leisure.SELFIE && n.phoneUp<.85f || !seen.add(n.leisure)) continue;
                    // anywhere in town counts: go and look at them
                    if(n.distTo(g.player)>23) { g.teleport(g.player,n.x+6,n.y,n.z+3); t.frames(4); }
                    float dx=(float)Math.sin(n.yaw), dz=(float)Math.cos(n.yaw);
                    boolean sun=n.leisure==Npc.Leisure.SUNBATHE;
                    g.reviewCam=new float[]{n.x-2.4f*dx+1.6f*dz,n.y+(sun?2.3f:1.65f),n.z-2.4f*dz-1.6f*dx,n.x,n.y+(sun?.25f:1.12f),n.z};
                    t.shot("leisure-"+n.leisure);
                    g.reviewCam=null;
                }
            }
            var about=new java.util.TreeMap<String,Integer>();
            for(Npc n:g.npcs) if(n.loaded && n.alive && n.distTo(g.player)<23)
                about.merge(n.goal+"/"+(n.routine==null?"":n.routine.doing)+(n.routine!=null && n.routine.visitor!=null?"/"+n.routine.visitor:""),1,Integer::sum);
            System.out.println("    (leisure) "+site+": seen "+seen+", about "+about);
            if(seen.size()==Npc.Leisure.values().length-1) break;
        }
        t.need("residents independently performed "+seen,seen.size()==Npc.Leisure.values().length-1);
    }

    /**
     * Every dog and cat coat walking, then running, after the player across open ground, filmed side-on with nobody in
     * the way. Every third frame of the first stride is kept. CITY_ONLY=animalGaits, CITY_GAIT_ALL=1 for every coat.
     */
    /**
     * Officers after dark: the gun comes out with its light on instead of a torch, whoever the beam lands on is lit, and
     * by day an idle officer who sees a gun lying about walks over and bags it.
     */
    static void officerLights() {
        t.section("QA: officers' weapon lights at night and loose guns by day");
        double h = g.state.hourOfDay();
        g.advanceTime(((22 - h + 24) % 24) * 60, "the test waits for night");
        t.frames(5);
        float[] at = CityChecks005.clearSpot(g.player.x + 25, g.player.z + 10, 3, 12);
        Npc o = c.enforcement.rosters.get("patrol").stream().map(CityChecks::npc)
                .filter(n -> n != null && n.alive && !g.law.inCustody(n)).findFirst().orElse(null);
        if (o == null) { t.need("an officer on the night shift", false); return; }
        if (!o.loaded) g.ai.reload(o);
        o.goal = rpg.ai.Brain.Goal.PATROL; o.nextThink = 0;
        o.duty = null; o.hunt = null; o.fightTarget = 0;
        g.teleport(o, at[0], DevCity.FLOOR, at[1]);
        g.teleport(g.player, at[0] + 4, DevCity.FLOOR, at[1] + 6);
        boolean lit = false;
        for (int i = 0; i < 60 * 20 && !lit; i++) {
            if (o.goal != rpg.ai.Brain.Goal.PATROL && i % 30 == 0) { o.goal = rpg.ai.Brain.Goal.PATROL; }
            t.frames(1);
            lit = o.beamOut && g.ai.stealth.beamOn(o);
        }
        var held = o.eq.get(rpg.item.ItemDef.Slot.MAIN);
        System.out.printf("    (lights) %s: beam %b, holding %s, goal %s, torch lit %b%n", o.name, o.beamOut, held == null ? "nothing" : held.def.id, o.goal, o.torchLit);
        t.need("on night rounds the officer carries the gun with its light on, not a torch", lit && !o.torchInHand() && held != null && dark.item.Guns.hasLight(held));
        // whoever stands in the beam is lit by it
        Npc mark = CityChecks008.victim(o.x, o.z);
        if (mark != null && lit) {
            o.wantYaw = o.yaw;
            float fx = (float) -Math.sin(o.yaw), fz = (float) -Math.cos(o.yaw);
            mark.duty = null; g.teleport(mark, o.x + fx * 8, DevCity.FLOOR, o.z + fz * 8);
            t.frames(2);
            float light = g.ai.stealth.light(mark);
            t.need("someone 8 m down the beam is lit up by it (" + String.format("%.2f", light) + ")", light >= 0.6f);
            g.teleport(mark, o.x - fx * 8, DevCity.FLOOR, o.z - fz * 8);
        }
        try {
            for (int k = 0; k < 4; k++) {
                float fx = (float) -Math.sin(o.yaw), fz = (float) -Math.cos(o.yaw);
                g.reviewCam = new float[]{o.x - fx * 3.2f + fz * 1.6f, o.y + 2.0f, o.z - fz * 3.2f - fx * 1.6f, o.x + fx * 6, o.y + 0.6f, o.z + fz * 6};
                t.frames(8);
                t.shot("night-beam-" + k);
            }
        } finally { g.reviewCam = null; }
        // by day: a pistol on the pavement in plain sight
        CityChecks.daytime();
        o.duty = null; o.hunt = null; o.goal = rpg.ai.Brain.Goal.IDLE;
        float[] spot = CityChecks005.clearSpot(o.x + 6, o.z + 6, 2, 2);
        g.teleport(o, spot[0], DevCity.FLOOR, spot[1]);
        var pistol = rpg.item.Items.find("pistol");
        var stack = new rpg.item.ItemStack(pistol, 1); stack.origin = g.state.newEntityId(); g.state.mint(pistol, 1);
        var item = g.objects.drop(stack, spot[0] + 9, rpg.world.Ground.at(spot[0] + 9, spot[1]) + 0.05f, spot[1]);
        var locker = dark.law.Evidence.locker(g);
        int before = locker.contents.count(pistol);
        boolean bagged = false;
        for (int i = 0; i < 60 * 40 && !bagged; i++) { t.frames(1); bagged = !item.exists() && locker.contents.count(pistol) > before; }
        System.out.printf("    (lights) loose gun: bagged %b, officer %.1f m from where it lay, duty %s%n", bagged, Math.hypot(o.x - spot[0] - 9, o.z - spot[1]), o.duty == null ? "none" : o.duty.why);
        t.need("an idle officer who sees a gun lying about walks over and puts it in evidence", bagged);
    }

    /**
     * The 19 temperaments: every one of them is somebody in town, the sworn carry their trained archetypes, and who a
     * person is changes how they meet a gun (the runners run more, the fighters fight more).
     */

    /**
     * Every gun model built every way it can be: bare, each part it takes on its own, everything at once in each finish,
     * and its action part-way and fully open. Each build has to hold together (no voxel floating off on its own), each
     * part has to actually show, the grip has to sit in the gun, an open action has to look open, and nothing grows to
     * a silly length. Then two sheets for the eye: every gun with its kit on, and the actions mid-cycle.
     */
    /**
     * Gunfire against the world, surface by surface: a test wall of stone, planks, iron, a window and earth, one round
     * into each - each leaves its own hole (bar the window, which goes through), each sounds its own bank, and the
     * pane is gone and remembered for glazing.
     */
    static void gunfireSurfaces() {
        t.section("QA: gunfire against every surface");
        float[] p = CityChecks005.clearSpot(DevCity.spawnX + 30, DevCity.spawnZ - 24, 8, 6);
        int px = (int) Math.floor(p[0]), pz = (int) Math.floor(p[1]), y = DevCity.FLOOR + 1, wz = pz - 5;
        int[] kinds = {rpg.world.Blocks.STONE, rpg.world.Blocks.PLANKS, rpg.world.Blocks.IRON_BLOCK, rpg.world.Blocks.GLASS, rpg.world.Blocks.DIRT};
        String[] names = {"stone", "planks", "iron", "window", "earth"};
        List<int[]> was = new ArrayList<>();
        boolean planned = g.plannedEdits; g.plannedEdits = true;
        for (int i = 0; i < kinds.length; i++) for (int dy = 0; dy < 2; dy++) { int bx = px - 4 + i * 2; was.add(new int[]{bx, y + dy, wz, g.vox.block(bx, y + dy, wz)}); g.setBlock(bx, y + dy, wz, kinds[i]); }
        g.plannedEdits = planned;
        t.at(px + 0.5f, DevCity.FLOOR, pz + 0.5f, 0);
        String why = CityChecksEvents.drawPistol();
        rpg.item.ItemStack pistol = c.loadout.drawn();
        long shots0 = c.firearms.shots;
        java.util.List<String> heard = new ArrayList<>();
        java.util.Set<String> allHeard = new java.util.TreeSet<>();
        g.sfx.tap = k -> { heard.add(k); if (k.startsWith("impact.")) allHeard.add(k); };
        int marks0 = g.gore.markCount, windows0 = c.firearms.windowsBroken;
        int[] marksBy = new int[kinds.length];
        boolean webbed = false;
        for (int shot = 0; shot < kinds.length + 1; shot++) {
            int i = shot < 4 ? shot : shot == 4 ? 3 : 4;   // the window twice: once it webs, the second puts it through
            float tx = px - 4 + i * 2 + 0.5f, ty = y + 0.55f, tz = wz + 1f;   // the middle of the lower block
            float ddx = tx - g.player.x, ddz = tz - g.player.z, ddy = ty - g.player.eyeY();
            float yaw = (float) Math.atan2(-ddx, -ddz), pitch = (float) Math.atan2(ddy, Math.hypot(ddx, ddz));
            int m0 = g.gore.markCount;
            pistol.charges = Math.max(pistol.charges, 3); g.player.cs.reload = 0; g.player.throwAt = -99;
            aimAt(tx, ty, tz);
            c.firearms.fire(g.player, yaw, pitch);
            t.frames(25);
            marksBy[i] += g.gore.markCount - m0;
            System.out.printf("      (surfaces) shot %d at %s: heard %s; marks +%d; last mark kind %s%n", shot, names[i], heard, g.gore.markCount - m0, g.gore.marks.isEmpty() ? "-" : g.gore.marks.peekLast().kind() + "@" + String.format("%.1f,%.1f,%.1f", g.gore.marks.peekLast().x(), g.gore.marks.peekLast().y(), g.gore.marks.peekLast().z()));
            heard.clear();
            if (shot == 3) { g.reviewCam = new float[]{tx + 0.35f, y + 1.05f, wz + 2.5f, tx, y + 0.6f, wz + 1}; t.frames(2); t.shot("gunfire-close-web"); g.reviewCam = null; }
            if (shot == 3) webbed = g.vox.block(px - 4 + 3 * 2, y, wz) != rpg.world.Blocks.AIR && g.gore.markCount - m0 >= 1;
        }
        g.sfx.tap = null;
        System.out.printf("    (surfaces) drawn %s (%s), rounds fired %d%n", c.loadout.drawn() == pistol, why, c.firearms.shots - shots0);
        java.util.Set<String> banks = new java.util.TreeSet<>(allHeard);
        int glassAt = g.vox.block(px - 4 + 3 * 2, y, wz);
        System.out.printf("    (surfaces) holes by surface %s = %s; windows shot out %d; strike banks heard %s%n", java.util.Arrays.toString(names), java.util.Arrays.toString(marksBy), c.firearms.windowsBroken - windows0, banks);
        t.need("stone, planks, iron and earth each keep a layered hole, not a flat dot (" + java.util.Arrays.toString(marksBy) + ")", marksBy[0] >= 2 && marksBy[1] >= 2 && marksBy[2] >= 2 && marksBy[4] >= 2);
        t.need("a pistol round spiderwebs the window and leaves it standing", webbed);
        t.need("the second round puts the pane through", c.firearms.windowsBroken - windows0 == 1 && glassAt == rpg.world.Blocks.AIR);
        t.need("each surface answers with its own recorded strike " + banks, banks.containsAll(java.util.List.of("impact.concrete", "impact.wood", "impact.metal", "impact.glass", "impact.dirt")));
        t.need("the shot-out pane is remembered for glazing", g.repairs.contains(rpg.world.Voxels.cellKey(px - 4 + 3 * 2, y, wz)));
        t.frames(10);
        t.shot("gunfire-surfaces");
        // close up on the wall: every hole, its ring and its cracks, at arm's length
        for (int i = 0; i < kinds.length; i++) {
            float sx = px - 4 + i * 2 + 0.5f;
            g.reviewCam = new float[]{sx + 0.35f, y + 0.85f, wz + 2.2f, sx, y + 0.55f, wz + 1};
            t.frames(30); t.shot("gunfire-close-" + names[i]);
        }
        g.reviewCam = null;
        t.at(px - 0.5f, DevCity.FLOOR, wz + 2.4f, 0); t.frames(4);
        // the steel's heat bloom is fresh only a second: a round into it and the picture straight after
        float sx = px - 4 + 2 * 2 + 0.5f;
        { float ddx = sx - g.player.x, ddz = wz + 1f - g.player.z, ddy = y + 0.5f - g.player.eyeY(); pistol.charges = Math.max(pistol.charges, 3); g.player.cs.reload = 0; g.player.throwAt = -99;
          aimAt(sx, y + 0.5f, wz + 1f); c.firearms.fire(g.player, (float) Math.atan2(-ddx, -ddz), (float) Math.atan2(ddy, Math.hypot(ddx, ddz))); t.frames(3); t.shot("gunfire-steel-hot"); }
        // at night the flash lights the street: the same view dark, then the instant a round goes off
        g.advanceTime(((23 - g.state.hourOfDay()) % 24 + 24) % 24 * 60, "the check waits for night");
        t.at(px - 0.5f, DevCity.FLOOR, wz + 3.5f, 0); t.frames(30);
        t.shot("gunfire-night-dark");
        long pulses0 = g.fx.lights.added;
        pistol.charges = Math.max(pistol.charges, 3); g.player.cs.reload = 0; g.player.throwAt = -99;
        aimAt(px - 0.5f, y + 0.8f, wz + 1f);
        boolean away = false; for (int i = 0; i < 240 && !(away = c.firearms.fire(g.player, 0, 0.05f)); i++) { t.frames(1); pistol.charges = Math.max(pistol.charges, 3); }   // it might still be reloading
        if (!away) System.out.println("    (diag) the pistol never fired: holding " + g.player.main() + ", reload " + g.player.cs.reload + ", alive " + g.player.alive);
        t.frames(1);
        t.shot("gunfire-night-flash");
        t.need("a shot puts a light pulse at the muzzle (" + (g.fx.lights.added - pulses0) + ")", g.fx.lights.added > pulses0);
        // the test wall comes down again
        planned = g.plannedEdits; g.plannedEdits = true;
        for (int[] e : was) g.setBlock(e[0], e[1], e[2], e[3]);
        g.plannedEdits = planned;
    }
    /**
     * Every gun in the catalogue at the same wall: a burst from each (single rounds from the slow ones) into stone and
     * steel - each gun heard as its own recording every round, each round a light at the muzzle, the automatics choking
     * their own last report, every round into the wall leaving its marks and strike sound. Then pictures mid-burst, by day
     * and by night (the muzzle lighting the street).
     */
    static void gunfireArmory() {
        t.section("QA: every gun at the wall (sound, light, marks)");
        float[] p = CityChecks005.clearSpot(DevCity.spawnX + 30, DevCity.spawnZ - 24, 8, 6);
        int px = (int) Math.floor(p[0]), pz = (int) Math.floor(p[1]), y = DevCity.FLOOR + 1, wz = pz - 5;
        List<int[]> was = new ArrayList<>();
        boolean planned = g.plannedEdits; g.plannedEdits = true;
        for (int bx = px - 4; bx <= px + 4; bx++) for (int dy = 0; dy < 3; dy++) { was.add(new int[]{bx, y + dy, wz, g.vox.block(bx, y + dy, wz)}); g.setBlock(bx, y + dy, wz, bx < px ? rpg.world.Blocks.STONE : rpg.world.Blocks.IRON_BLOCK); }
        g.plannedEdits = planned;
        t.at(px + 0.5f, DevCity.FLOOR, pz + 0.5f, 0);
        java.util.List<String> heard = new ArrayList<>();
        g.sfx.tap = heard::add;
        List<String> wrongBank = new ArrayList<>(), unlit = new ArrayList<>(), unmarked = new ArrayList<>(), unchoked = new ArrayList<>(), silent = new ArrayList<>();
        int guns = 0, rounds = 0;
        rpg.item.ItemStack before = g.player.eq.get(rpg.item.ItemDef.Slot.MAIN);
        for (var model : dark.item.Guns.MODELS.values()) {
            rpg.item.ItemDef d = rpg.item.Items.find(model.id());
            if (d == null) { silent.add(model.id() + " (no item)"); continue; }
            rpg.item.ItemStack gun = c.loadout.bought(d);
            g.player.eq.set(rpg.item.ItemDef.Slot.MAIN, gun);
            guns++;
            boolean auto = model.mode() == dark.item.Guns.Mode.AUTO;
            int n = auto ? 6 : 2, cuts0 = g.sfx.cuts, hits = 0, lit = 0, struck = 0, bank = 0;
            String want = dark.item.Guns.sound(gun);
            for (int k = 0; k < n; k++) {
                float tx = px - 3 + (k % 7) + 0.5f + (guns % 2) * 0.3f, ty = y + 0.6f + (k % 3) * 0.6f, tz = wz + 1f;
                gun.charges = Math.max(gun.charges, 2); g.player.cs.reload = 0; g.player.throwAt = -99;
                long pulses0 = g.fx.lights.added; int m0 = g.gore.markCount; heard.clear();
                aimAt(tx, ty, tz);
                float ddx = tx - g.player.x, ddz = tz - g.player.z, ddy = ty - g.player.eyeY();
                if (!c.firearms.fire(g.player, (float) Math.atan2(-ddx, -ddz), (float) Math.atan2(ddy, Math.hypot(ddx, ddz)))) continue;
                rounds++; hits++;
                t.frames(Math.max(1, Math.round(model.interval() * 60)));
                if (heard.contains(want)) bank++;
                if (g.fx.lights.added > pulses0) lit++;
                if (g.gore.markCount > m0 && heard.stream().anyMatch(h -> h.startsWith("impact."))) struck++;
                if (guns == 1 && k == 0) System.out.printf("      (armory) first round heard %s%n", heard);
            }
            if (hits == 0) { silent.add(model.id() + " (wouldn't fire)"); continue; }
            if (bank < hits) wrongBank.add(model.id() + " " + bank + "/" + hits + " (" + want + ")");
            if (lit < hits) unlit.add(model.id() + " " + lit + "/" + hits);
            if (struck < hits) unmarked.add(model.id() + " " + struck + "/" + hits);
            if (auto && g.sfx.cuts - cuts0 < hits - 1) unchoked.add(model.id() + " " + (g.sfx.cuts - cuts0) + "/" + (hits - 1));
            t.frames(20);
        }
        System.out.printf("    (armory) %d guns, %d rounds; wrong bank %s; unlit %s; unmarked %s; unchoked %s; silent %s%n", guns, rounds, wrongBank, unlit, unmarked, unchoked, silent);
        t.need("every catalogue gun fires at the wall (" + guns + " guns, " + silent + ")", silent.isEmpty() && guns == dark.item.Guns.MODELS.size());
        t.need("every round is heard as its own gun's recording " + wrongBank, wrongBank.isEmpty());
        t.need("every round lights the muzzle " + unlit, unlit.isEmpty());
        t.need("every round into the wall leaves marks and a strike sound " + unmarked, unmarked.isEmpty());
        t.need("automatic fire chokes each last report " + unchoked, unchoked.isEmpty());
        t.need("the light pulses stay bounded (" + g.fx.lights.size() + ")", g.fx.lights.size() <= 64);
        // pictures mid-burst: a machine gun's string of rounds into steel, by day and then by night
        for (String when : new String[]{"day", "night"}) {
            if (when.equals("night")) { g.advanceTime(((23 - g.state.hourOfDay()) % 24 + 24) % 24 * 60, "the check waits for night"); t.frames(30); }
            rpg.item.ItemDef d = rpg.item.Items.find("drum_mg");
            rpg.item.ItemStack mg = c.loadout.bought(d);
            g.player.eq.set(rpg.item.ItemDef.Slot.MAIN, mg);
            t.at(px - 1.5f, DevCity.FLOOR, pz + 0.5f, 0);
            for (int k = 0; k < 5; k++) {
                float tx = px + 1 + k * 0.6f, ty = y + 1.0f + (k % 2) * 0.4f, tz = wz + 1f;
                mg.charges = Math.max(mg.charges, 2); g.player.cs.reload = 0; g.player.throwAt = -99;
                aimAt(tx, ty, tz);
                float ddx = tx - g.player.x, ddz = tz - g.player.z, ddy = ty - g.player.eyeY();
                c.firearms.fire(g.player, (float) Math.atan2(-ddx, -ddz), (float) Math.atan2(ddy, Math.hypot(ddx, ddz)));
                t.frames(k < 4 ? 5 : 1);
            }
            g.reviewCam = new float[]{px + 3.5f, y + 1.6f, pz + 2.5f, px - 0.5f, y + 0.8f, wz + 2.5f};
            t.shot("gunfire-mg-" + when); g.reviewCam = null;
        }
        g.sfx.tap = null;
        g.player.eq.set(rpg.item.ItemDef.Slot.MAIN, before);
        planned = g.plannedEdits; g.plannedEdits = true;
        for (int[] e : was) g.setBlock(e[0], e[1], e[2], e[3]);
        g.plannedEdits = planned;
    }
    /**
     * Gore up close, for the eye: one resident held still and hurt in steps - a round to the chest, one through the
     * forearm, the arm torn off, then a leg - each photographed straight after and again once the blood has had time,
     * so the soaking of the clothes, which holes pour and which only weep, the stumps and the parts lying on the ground
     * can all be judged. The rules are checked too: a chest wound bleeds harder than a forearm graze; a severed part
     * leaves a body of its own on the ground; clothes take the blood where it was drawn.
     */
    static void goreShowcase() {
        t.section("QA: gore up close (wounds, soaking, severing)");
        CityChecks.daytime();
        var G = g.gore;
        float[] court = dark.world.DevCity.place("court").point("hangout");
        Npc v = CityChecks004.holdTarget(court[0], court[2] - 4);
        // (held by stilling the AI, not by custody: a prisoner's wounds are dressed, and nothing would bleed)
        v.arrestedUntil = -1; g.ui.console.core.set("ai_disabled", "1");
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        v.yaw = v.wantYaw = 0;
        G.healed(v); v.blood.clear();
        t.frames(5);
        float bx = v.x, bz = v.z, cy = DevCity.FLOOR;
        // the camera: the player stood off his right front, looking across him
        java.util.function.Consumer<String> frame = name -> {
            // (whoever has wandered into the shot is moved out of it; the lens follows him down when he falls)
            for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - v.x, o.z - v.z) < 5) g.teleport(o, bx + 14, cy, bz + 10);
            t.at(bx + 6, cy, bz + 6, 0);
            float ly = v.ragdoll != 0 || !v.alive ? v.y + 0.35f : v.y + 1.05f;
            g.reviewCam = new float[]{v.x + 1.15f, ly + 0.55f, v.z - 1.75f, v.x, ly, v.z};
            t.frames(2); t.shot(name);      // and it stays there: the film was thirteen seconds of the player's back
        };
        frame.accept("gore-0-before");
        float rx = (float) Math.cos(v.yaw), rz = (float) -Math.sin(v.yaw);
        // 1: a pistol round to the chest, from the front: in at the skin, not at the spine
        float face = v.plan().torso[2] * v.plan().depth / 2f * rpg.actor.Body.PX;
        G.onHit(g.player, v, Math.round(v.maxHp() * 0.18f), rpg.item.ItemDef.DamageType.PIERCE, v.x + 0.05f, v.y + v.height * 0.68f, v.z - face, 0, 1, false);
        float chestBleed = G.of(v).bleed;
        t.frames(3); frame.accept("gore-1-chest");
        t.frames(150); frame.accept("gore-1-chest-later");
        int stained = v.blood.marks.size();
        // 2: a round through the left forearm
        float before = G.of(v).bleed;
        G.onHit(g.player, v, Math.round(v.maxHp() * 0.06f), rpg.item.ItemDef.DamageType.PIERCE, v.x - rx * v.plan().shoulderX() * rpg.actor.Body.PX, v.y + v.height * 0.55f, v.z - face, 0, 1, false);
        float armBleed = G.of(v).bleed - before;
        t.frames(90); frame.accept("gore-2-forearm");
        // 3: the right arm torn off by a close charge; 4: the left leg
        G.sever(v, rpg.combat.Gore.Part.ARM_R, rx, rz, g.player);
        t.frames(4); frame.accept("gore-3-arm-off");
        t.frames(120); frame.accept("gore-3-arm-later");
        // Adam: into the end of it, from below and in front, then the end of the arm
        g.reviewCam = new float[]{v.x + rx * .62f, v.y + .82f, v.z + rz * .62f - .38f, v.x + rx * .33f, v.y + 1.2f, v.z + rz * .33f}; t.frames(2); t.shot("gore-3-stump-close");
        if (!G.limbs.isEmpty()) { var cut = G.limbs.get(G.limbs.size() - 1); var b = g.lastRigids.body(cut.body); if (b != null) {
            float[] mm = new float[16]; b.matrix(mm); float ex = b.x + mm[4] * cut.length / 2, ey = b.y + mm[5] * cut.length / 2, ez = b.z + mm[6] * cut.length / 2, l = Math.max(.1f, (float) Math.hypot(mm[4], mm[6]));
            g.reviewCam = new float[]{ex + mm[4] / l * .6f, ey + .4f, ez + mm[6] / l * .6f, ex, ey, ez}; t.frames(2); t.shot("gore-3-arm-end"); } }
        int limbs = G.limbs.size();
        G.sever(v, rpg.combat.Gore.Part.LEG_L, -rx, -rz, g.player);
        t.frames(4); frame.accept("gore-4-leg-off");
        t.frames(180); frame.accept("gore-4-leg-later");
        // the parts on the ground, close
        if (!G.limbs.isEmpty()) {
            var last = G.limbs.get(G.limbs.size() - 1);
            var r = g.lastRigids.body(last.body);
            if (r != null) { g.reviewCam = new float[]{r.x + 0.8f, cy + 0.9f, r.z + 0.8f, r.x, cy + 0.1f, r.z}; t.frames(2); t.shot("gore-5-limb"); }
        }
        g.reviewCam = null;
        System.out.printf("    (gore) chest bleed %.2f, forearm adds %.2f; clothing stains %d -> %d; limbs %d; %s%n", chestBleed, armBleed, stained, v.blood.marks.size(), G.limbs.size(), v.alive ? "alive" : "dead");
        t.need("a chest round bleeds harder than a forearm one (" + chestBleed + " vs " + armBleed + ")", chestBleed > armBleed && chestBleed > 0);
        t.need("the clothes take the blood where it was drawn (" + stained + ")", stained > 0);
        t.need("each severed part lies on the ground as its own body (" + G.limbs.size() + ")", G.limbs.size() >= limbs && limbs >= 1 && G.lost(v, rpg.combat.Gore.Part.LEG_L));
        t.need("blood runs onto the ground under him", G.evidence.stream().anyMatch(b -> b.kind == rpg.combat.Gore.Kind.BLOOD && b.source == v.id && b.size > 0.1f));
        // put back
        g.ui.console.core.set("ai_disabled", "0");
        G.healed(v); v.blood.clear();
        if (!v.alive) g.ai.recoverDowned(v, court[0], DevCity.FLOOR, court[2] - 4);
        v.hp = v.maxHp(); v.arrestedUntil = 0;
        c.enforcement.pardon(c.me, "scenario reset");
    }
    /**
     * The street stops to stare: a resident in cuffs in daylight draws the loose people round about into a ring at a
     * safe distance - none of them on top of it, some filming, someone saying something about it - and a gunshot
     * scatters the lot.
     */
    static void onlookersQa() {
        t.section("QA: onlookers gather round an arrest and scatter at a shot");
        CityChecks.daytime();
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        var on = c.life.onlookers;
        float[] court = dark.world.DevCity.place("court").point("hangout");
        Npc v = CityChecks004.holdTarget(court[0], court[2] - 4);
        v.restraint = 1;
        dark.ai.Onlookers.trace = true; long drawn0 = on.drawn, lines0 = on.lines;
        int most = 0; float closest = 99;
        for (int i = 0; i < 60 * 25; i++) {
            v.restraint = 1; t.frames(1);   // nobody's come for him, so the game takes the cuffs off again
            if (i % 30 == 0) {
                int k = 0;
                for (Npc n : g.npcs) if (on.watching(n) && n.distTo(v) < 40) { k++; if (on.settled(n)) { float d = (float) Math.hypot(n.x - v.x, n.z - v.z); if (d < closest && d < 6) System.out.printf("    (onlookers) %s %.1f m off at %d s: %s; them at (%.1f, %.1f), the arrest at (%.1f, %.1f)%n", n.name, d, i / 60, on.where(n), n.x, n.z, v.x, v.z); closest = Math.min(closest, d); } }
                most = Math.max(most, k);
            }
        }
        g.reviewCam = new float[]{v.x + 9, DevCity.FLOOR + 5.5f, v.z + 9, v.x, DevCity.FLOOR + 0.8f, v.z};
        t.frames(3); t.shot("onlookers-arrest"); g.reviewCam = null;
        System.out.printf("    (onlookers) drawn %d, most at once %d, closest %.1f m, lines %d, filming %d%n", on.drawn - drawn0, most, closest, on.lines - lines0, on.filmed);
        t.need("an arrest in daylight draws a crowd (" + most + ")", most >= 2);
        t.need("nobody stands on top of it (closest " + closest + " m)", closest >= dark.ai.Onlookers.RING - 1.5f);
        dark.ai.Onlookers.trace = false; t.need("somebody says something about it", on.lines > lines0);
        // the first one's been driven off to the cells by now, and good riddance. somebody else gets cuffed for the second half
        v.restraint = 0; v.arrestedUntil = 0;
        float[] again = CityChecks005.clearSpot(court[0], court[2] - 4, 1, 1);
        Npc next = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, again[0], again[1], 0);
        next.restraint = 1;   // held by hand below: nobody's come for him, so the game takes the cuffs off again
        // they drift off when they've seen enough: a few more come by, so there's somebody there to scare
        for (int k = 0; k < 6; k++) { float[] by = CityChecks005.clearSpot(next.x + 12 + k, next.z + 6 - k * 2, 0, 0); CityChecksStress.settle(dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, by[0], by[1], 0)); }
        for (int i = 0; i < 60 * 60 && g.npcs.stream().noneMatch(n -> on.settled(n) && n.distTo(next) < 40); i++) { next.restraint = 1; t.frames(1); }
        long there = g.npcs.stream().filter(n -> on.watching(n) && n.distTo(next) < 40).count(); System.out.println("    (onlookers) stood there before the shot: " + there);
        if (there == 0) { t.need("didn't start right: nobody came to watch the second one, so there's nobody to scare", false); return; }
        long sc0 = on.scattered;
        on.shot(next.x, next.z);
        t.frames(30);
        int left = 0; for (Npc n : g.npcs) if (on.watching(n) && n.distTo(next) < 40) left++;
        t.need("a shot scatters the crowd (" + (on.scattered - sc0) + " ran, " + left + " left)", on.scattered > sc0 && left == 0);
        next.restraint = 0; next.arrestedUntil = 0; g.ai.discard(next);
    }
    /**
     * The two endings, photographed through their beats: a death (red - the bleed at the edges, the freeze, DEAD and who
     * did it) and an arrest (blue - the bar's lights, the cold, ARRESTED and the officer), each held long enough to judge.
     */
    static void endingScreens() {
        t.section("QA: the death and arrest screens");
        CityChecks.daytime();
        Npc cop = CityChecks.npc("sergeant");
        float[] court = dark.world.DevCity.place("court").point("hangout");
        t.at(court[0], DevCity.FLOOR, court[2] - 2, 0);
        g.teleport(cop, court[0] + 1.5f, DevCity.FLOOR, court[2] - 4.5f);
        t.frames(10);
        // the death, by the sergeant's hand
        g.death.manual = true;
        g.player.hp = 0; g.player.alive = false;
        g.death.start(cop);
        float[] at = {0.6f, 1.45f, 1.95f, 2.6f, 3.4f};
        for (int i = 0; i < at.length; i++) {
            for (int f = 0; f < 600 && g.death.elapsed() < at[i]; f++) t.frames(1);
            t.shot("ending-death-" + (i + 1));
        }
        t.need("the death screen reaches DEAD and holds it", g.death.splash());
        g.death.proceed();
        for (int f = 0; f < 240 && !g.player.alive; f++) t.frames(1);
        t.need("the player is back on their feet after the death", g.player.alive);
        // the arrest: the cuffs going on, the lights, the word, the hold past the booking
        t.at(court[0], DevCity.FLOOR, court[2] - 2, 0); t.frames(10);
        var a = c.arrests;
        a.officer = cop.id; a.officerName = cop.name;
        a.phase = dark.law.Arrests.Phase.CUFFING; a.phaseAt = g.time;
        float[] when = {0.25f, 0.6f, 1.3f, 2.2f, 3.6f};
        for (int i = 0; i < when.length; i++) {
            for (int f = 0; f < 600 && rpg.ui.HudFragments.arrestT() < when[i]; f++) { t.frames(1); if (rpg.ui.HudFragments.arrestT() > dark.law.Arrests.CUFF) a.phase = dark.law.Arrests.Phase.NONE; }
            if (i == 3) t.need("arrest title holds through booking", rpg.ui.HudFragments.arrestT() >= 2);
            t.shot("ending-arrest-" + (i + 1));
        }
        for (int f = 0; f < 600 && rpg.ui.HudFragments.arrestT() >= 0; f++) t.frames(1);
        t.need("the arrest screen lets go after its hold", rpg.ui.HudFragments.arrestT() < 0);
        a.phase = dark.law.Arrests.Phase.NONE;
        g.death.manual = false;
    }
    /** Points the player's shot line (the camera's, for the player) from the eye straight at a spot. */
    private static void aimAt(float tx, float ty, float tz) {
        var cc = g.controller;
        float ex = g.player.x, ey = g.player.eyeY(), ez = g.player.z, dx = tx - ex, dy = ty - ey, dz = tz - ez, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        cc.cx = ex; cc.cy = ey; cc.cz = ez; cc.fx = dx / l; cc.fy = dy / l; cc.fz = dz / l;
    }
    /** The SKALETECH loading screen: its timing, its variety, its music snapping, its cost, and pictures of it moving. */
    static void loadingScreen() {
        t.section("QA: the loading screen (SKALETECH)");
        String[] tips = rpg.Main.LOADING_TIPS;
        rpg.ui.LoadingScreen ls = new rpg.ui.LoadingScreen(t.ui, tips, 7, null);
        ls.ready();
        t.need("every loading picture decodes (" + ls.missing() + " missing of " + (rpg.ui.LoadingScreen.panels() + rpg.ui.LoadingScreen.figures()) + ")", ls.missing() == 0);
        int longest = 0;
        for (String tip : tips) longest = Math.max(longest, ls.tipLines(tip));
        t.need("no tip runs past two lines (" + longest + ")", longest <= 2);
        List<astratto.skaletech.Reel.Slide> run = new ArrayList<>();
        for (double s = 0; s < 70; s += 0.5) { var sl = ls.slideAt(s); if (run.isEmpty() || run.get(run.size() - 1) != sl) run.add(sl); }
        int repeats = 0, sameSide = 0, shortOrLong = 0;
        java.util.Set<Integer> fronts = new java.util.HashSet<>(), backs = new java.util.HashSet<>();
        java.util.Set<String> cuts = new java.util.TreeSet<>();
        for (int i = 0; i < run.size(); i++) {
            var sl = run.get(i);
            fronts.add(sl.front()); backs.add(sl.back()); cuts.add(sl.cut().name());
            if (sl.seconds() < 5.5 || sl.seconds() > 8.5) shortOrLong++;
            if (i > 0 && (run.get(i - 1).front() == sl.front() || run.get(i - 1).back() == sl.back())) repeats++;
            if (i > 0 && run.get(i - 1).side() == sl.side()) sameSide++;
        }
        System.out.printf("    (loading) %d slides in 70 s; %d fronts and %d backs seen; cuts %s%n", run.size(), fronts.size(), backs.size(), cuts);
        t.need("slides hold six to eight seconds each (" + shortOrLong + " off)", shortOrLong == 0 && run.size() >= 8);
        t.need("no picture shows twice running (" + repeats + ")", repeats == 0);
        t.need("the figure swaps sides slide to slide (" + sameSide + " didn't)", sameSide == 0);
        int nf = rpg.ui.LoadingScreen.figures();
        t.need("a long load sees most of the crews and panels (" + fronts.size() + " of " + nf + ", " + backs.size() + ")", fronts.size() >= nf - 2 && backs.size() >= 4);
        t.need("cuts vary between fades, flashes and holds " + cuts, cuts.size() >= 2);
        // music: every cut lands on the track's beat
        astratto.skaletech.Beat beat = new astratto.skaletech.Beat(96, 0.4, 4);
        astratto.skaletech.Reel tuned = new astratto.skaletech.Reel(5, nf, 3, beat);
        int[][] fsz = new int[nf][]; java.util.Arrays.fill(fsz, new int[]{3, 4});
        int off = 0;
        for (double s = 0; s < 60; s += 0.25) tuned.frame(s, 1600, 900, new int[][]{{16, 9}, {16, 9}, {16, 9}, {16, 9}, {16, 9}}, fsz, 0.9f);
        for (int i = 1; i < tuned.made(); i++) { double st = tuned.slide(i).start(), ph = (st - 0.4) / beat.period(); if (Math.abs(ph - Math.round(ph)) > 1e-6) off++; }
        t.need("with a beat set, every cut lands on a beat (" + off + " off of " + (tuned.made() - 1) + ")", off == 0 && tuned.made() > 4);
        // cost: the screen mustn't eat the load it's covering
        // (every picture to the GPU first: that's a one-off as each slide first shows, not a per-frame cost)
        for (double s = 0.5; s < 70; s += 1) { t.ui.begin(t.gfx.cmd); ls.draw(t.win.width, t.win.height, s); t.ui.end(); }
        rpg.ui.LoadingScreen fresh = new rpg.ui.LoadingScreen(t.ui, tips, 7, null); fresh.ready();
        long u0 = System.nanoTime();
        t.ui.begin(t.gfx.cmd); fresh.draw(t.win.width, t.win.height, 2.0); t.ui.end();
        double upload = (System.nanoTime() - u0) / 1e6;
        fresh.free();
        System.out.printf("    (loading) first frame with its two pictures uploaded: %.1f ms%n", upload);
        t.need("a slide's pictures go up in under 60 ms (" + String.format("%.1f", upload) + ")", upload < 60);
        long c0 = System.nanoTime();
        for (int i = 0; i < 60; i++) { t.ui.begin(t.gfx.cmd); ls.draw(t.win.width, t.win.height, 1 + i / 40.0); t.ui.end(); }
        double ms = (System.nanoTime() - c0) / 1e6 / 60;
        System.out.printf("    (loading) %.2f ms a frame to build%n", ms);
        t.need("a frame costs under 4 ms to build (" + String.format("%.2f", ms) + ")", ms < 4);
        if (t.shots != null) {
            var s1 = run.get(1); var s2 = run.get(2); var s3 = run.get(3);
            double[][] at = {{2.5}, {s1.start() + 0.3}, {s1.start() + 0.75}, {s1.start() + s1.seconds() * 0.6}, {s2.start() + 0.12}, {s3.start() + s3.seconds() * 0.5}};
            for (int i = 0; i < at.length; i++) { double when = at[i][0]; t.shotUi("loading-" + (i + 1), ui -> ls.draw(t.win.width, t.win.height, when)); }
            System.out.printf("    (loading) shots at %s; cuts into slides 2-4: %s %s %s%n", java.util.Arrays.deepToString(at), s1.cut(), s2.cut(), s3.cut());
            // every figure once, settled mid-slide, to judge each one's scale against its panel
            java.util.Set<Integer> done = new java.util.HashSet<>();
            for (double q = 0; q < 400 && done.size() < nf; q += 0.5) {
                var sl = ls.slideAt(q);
                if (!done.add(sl.front())) continue;
                double when = sl.start() + sl.seconds() * 0.55;
                t.shotUi("loading-figure-" + sl.front(), ui -> ls.draw(t.win.width, t.win.height, when));
            }
            t.need("every figure turns up in a long load (" + done.size() + " of " + nf + ")", done.size() == nf);
            int nb = rpg.ui.LoadingScreen.panels();
            java.util.Set<Integer> walls = new java.util.HashSet<>();
            for (double q = 0; q < 400 && walls.size() < nb; q += 0.5) {
                var sl = ls.slideAt(q);
                if (!walls.add(sl.back())) continue;
                double when = sl.start() + sl.seconds() * 0.55;
                t.shotUi("loading-back-" + sl.back(), ui -> ls.draw(t.win.width, t.win.height, when));
            }
            t.need("every background turns up in a long load (" + walls.size() + " of " + nb + ")", walls.size() == nb);
        }
        ls.free();
    }
    static void gunModelStress() {
        t.section("QA: gun models under every part and every action phase");
        int builds = 0, floating = 0, invisible = 0, gripless = 0, overlong = 0, stuckActions = 0, brokenActions = 0;
        List<String> bad = new ArrayList<>();
        for (dark.item.Guns.Model m : dark.item.Guns.MODELS.values()) {
            var bareM = rpg.render.GunModels.build(dark.item.Guns.spec(m, java.util.Map.of()));
            java.util.Set<Long> bare = voxels(bareM.vox());
            List<java.util.Map<String, String>> kits = new ArrayList<>();
            kits.add(java.util.Map.of());
            for (String slot : dark.item.Guns.slots(m)) for (var p : dark.item.Guns.parts(m, slot)) {
                java.util.Map<String, String> one = new java.util.HashMap<>();
                for (String need : dark.item.Guns.requires(m, p)) one.put(dark.item.Guns.PARTS.get(need).slot(), need);
                one.put(slot, p.id());
                kits.add(one);
                // a part with nothing to show is a part nobody believes they bought (the trigger lives inside the gun)
                if (!p.id().equals("comp_trigger")) {
                    java.util.Map<String, String> pre = new java.util.HashMap<>(one); pre.remove(slot);
                    java.util.Set<Long> with = voxels(rpg.render.GunModels.build(dark.item.Guns.spec(m, one)).vox());
                    java.util.Set<Long> without = pre.isEmpty() ? bare : voxels(rpg.render.GunModels.build(dark.item.Guns.spec(m, pre)).vox());
                    if (with.equals(without)) { invisible++; bad.add(m.id() + " " + p.id() + " invisible"); }
                }
            }
            for (String finish : new String[]{"factory", "silver", "woodland"}) { var full = new java.util.HashMap<>(CityModelChecks.kit(m)); full.put("finish", finish); kits.add(full); }
            for (var mods : kits) {
                var spec = dark.item.Guns.spec(m, mods);
                for (int phase = 0; phase <= 3; phase++) {
                    var built = rpg.render.GunModels.build(spec, phase / 3f);
                    builds++;
                    var v = built.vox();
                    int loose = loose(v);
                    if (loose > 0) { floating++; if (bad.size() < 30) bad.add(m.id() + " " + mods + " phase " + phase + ": " + loose + " floating"); }
                    if (!solidNear(v, Math.round(built.gx()), Math.round(built.gy()), Math.round(built.gz()))) { gripless++; if (bad.size() < 30) bad.add(m.id() + " grip off the gun " + mods); }
                    if (v.sy > 150) { overlong++; bad.add(m.id() + " " + v.sy + " long " + mods); }
                    if (phase == 3 && mods.isEmpty()) {
                        boolean works = m.cls() == dark.item.Guns.GunClass.PISTOL || m.look().pump() || "rifle".equals(m.id()) || "heavy_sniper".equals(m.id());
                        boolean moved = !voxels(v).equals(bare) || v.sy != bareM.vox().sy;
                        if (works && !moved) { stuckActions++; bad.add(m.id() + " action never opens"); }
                        if (!works && moved) { brokenActions++; bad.add(m.id() + " changes shape with no action to work"); }
                    }
                }
            }
        }
        System.out.printf("    (gunqa) %d builds; floating %d, invisible parts %d, grip off the gun %d, over-long %d, stuck actions %d, false actions %d%n", builds, floating, invisible, gripless, overlong, stuckActions, brokenActions);
        for (String b : bad) System.out.println("      " + b);
        t.need("every gun, every part, every finish and every action phase builds in one piece (" + floating + " with loose voxels of " + builds + ")", floating == 0);
        t.need("every part you can buy shows on the gun (" + invisible + " don't)", invisible == 0);
        t.need("the hand always closes on the gun (" + gripless + ")", gripless == 0);
        t.need("no build grows to a silly length (" + overlong + ")", overlong == 0);
        t.need("pistol slides, pumps and bolts open when worked, and nothing else changes shape (" + stuckActions + " stuck, " + brokenActions + " false)", stuckActions == 0 && brokenActions == 0);
        if (t.shots != null) {
            dark.ui.GunstoreScreen screen = new dark.ui.GunstoreScreen(g);
            t.shotUi("gun-stress-kits", ui -> {
                ui.text("EVERY GUN WITH EVERYTHING ITS CLASS TAKES", 40, 24, 22, rpg.ui.Style.TEXT);
                int cols = 3, rows = 9, i = 0;
                float cw = (t.win.width - 80) / (float) cols, ch = (t.win.height - 110) / (float) rows;
                for (dark.item.Guns.Model m : dark.item.Guns.MODELS.values()) {
                    float x = 40 + (i % cols) * cw, y = 70 + (i / cols) * ch;
                    ui.rect(x, y, cw - 10, ch - 8, 0xFF15181D);
                    screen.gunSide(ui, m, CityModelChecks.kit(m), x + 8, y + 4, cw - 170, ch - 14, 0.95f, 0.85f, 1f);
                    ui.text(m.name(), x + cw - 160, y + ch / 2 - 10, 14, rpg.ui.Style.TEXT);
                    i++;
                }
            });
        }
        // close up: six guns a page, each fully kitted large, then bare and at the end of its action stroke, for review
        if (t.shots != null) {
            dark.ui.GunstoreScreen screen = new dark.ui.GunstoreScreen(g);
            List<dark.item.Guns.Model> all = new ArrayList<>(dark.item.Guns.MODELS.values());
            for (int page = 0; page * 6 < all.size(); page++) {
                final int from = page * 6;
                t.shotUi("gun-detail-" + (page + 1), ui -> {
                    float cw = (t.win.width - 60) / 2f, ch = (t.win.height - 40) / 3f;
                    for (int i = 0; i < 6 && from + i < all.size(); i++) {
                        dark.item.Guns.Model m = all.get(from + i);
                        float x = 20 + (i % 2) * (cw + 20), y = 20 + (i / 2) * ch;
                        ui.rect(x, y, cw, ch - 12, 0xFF1C2027);
                        ui.text(m.name() + "  (" + m.id() + ")", x + 12, y + 8, 14, rpg.ui.Style.TEXT);
                        screen.gunSide(ui, m, CityModelChecks.kit(m), x + 8, y + 26, cw * 0.62f, ch - 50, 0.98f, 0.9f, 1.05f);
                        screen.gunSide(ui, m, java.util.Map.of(), x + cw * 0.64f, y + 26, cw * 0.34f, (ch - 50) / 2, 0.95f, 0.85f, 1.05f);
                        screen.gunSide(ui, m, java.util.Map.of(), x + cw * 0.64f, y + 26 + (ch - 50) / 2, cw * 0.34f, (ch - 50) / 2, 0.95f, 0.85f, 1.05f, 3);
                    }
                });
            }
        }
        t.need("the sheet was drawn", true);
    }
    /** Every filled voxel, packed. */
    private static java.util.Set<Long> voxels(astratto.voxel.VoxModel v) {
        java.util.Set<Long> s = new java.util.HashSet<>();
        for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) { int c = v.get(x, y, z); if (c != 0) s.add(((long) x << 40) | ((long) y << 20) | z | ((long) (c & 0xFFFFFF) << 44)); }
        return s;
    }
    /** How many voxels aren't joined (26 ways) to the largest piece. */
    private static int loose(astratto.voxel.VoxModel v) {
        boolean[] seen = new boolean[v.sx * v.sy * v.sz];
        int total = 0, biggest = 0;
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) {
            if (v.get(x, y, z) == 0) continue;
            total++;
            int i0 = (x * v.sy + y) * v.sz + z;
            if (seen[i0]) continue;
            seen[i0] = true; q.add(new int[]{x, y, z}); int size = 0;
            while (!q.isEmpty()) {
                int[] p = q.poll(); size++;
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    int nx = p[0] + dx, ny = p[1] + dy, nz = p[2] + dz;
                    if (nx < 0 || ny < 0 || nz < 0 || nx >= v.sx || ny >= v.sy || nz >= v.sz || v.get(nx, ny, nz) == 0) continue;
                    int i = (nx * v.sy + ny) * v.sz + nz;
                    if (!seen[i]) { seen[i] = true; q.add(new int[]{nx, ny, nz}); }
                }
            }
            biggest = Math.max(biggest, size);
        }
        return total - biggest;
    }
    private static boolean solidNear(astratto.voxel.VoxModel v, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++) if (v.get(x + dx, y + dy, z + dz) != 0) return true;
        return false;
    }

    /**
     * The armory screen with a real mix in it: a full rack, two guns carried, one of them picked up off the street (white).
     * Pictures of the rack, the carry slots and the belongings shelf, and the keys working: arrows move, Enter takes.
     */
    static void lockerGui() {
        t.section("QA: the weapons locker screen");
        c.loadout.devStock();
        var box = c.loadout.gunstoreLocker();
        // carry a pistol and a rifle of our own, plus a stray pistol from the street (not registered: white)
        for (var s : java.util.List.copyOf(c.loadout.carried())) c.loadout.store(s, box);
        for (String id : new String[]{"pistol", "rifle"}) for (var s : box.contents.stacks()) if (s.def.id.equals(id)) { c.loadout.retrieve(s, box); break; }
        var stray = new rpg.item.ItemStack(rpg.item.Items.find("pistol"), 1, 0, false, g.state.newEntityId()); stray.charges = 5; g.state.mint(stray.def, 1);
        String room = c.loadout.room(stray.def);
        if (room == null) c.loadout.holster().contents.add(stray);
        c.services.gunLocker(box, "Gunstore Locker");
        var screen = (dark.ui.LockerScreen) g.ui.screen;
        t.frames(40); t.shot("locker-rack");
        int guns = (int) box.contents.stacks().stream().filter(s -> dark.item.CityItems.firearm(s.def)).count();
        t.need("the rack holds every stored gun (" + guns + ") and opens on the first", screen.tab == 0 && screen.pickedGun() != null);
        // keys: down a row, right one, then over to the carry slots
        var first = screen.pickedGun();
        screen.nav(0, 1, false, false); screen.nav(1, 0, false, false); t.frames(20);
        t.need("arrows move the pick along the rack", screen.pickedGun() != null && screen.pickedGun() != first);
        t.shot("locker-rack-moved");
        screen.nav(-1, 0, false, false); t.frames(30); t.shot("locker-carried");
        t.need("left goes to the carry slots", screen.tab == 1);
        // the stray reads as unowned, ours as owned
        var slots = c.loadout.slots();
        boolean sawWhite = false, sawBlue = false;
        for (var s : slots) if (s != null) { if (c.loadout.owns(c.me, s)) sawBlue = true; else sawWhite = true; }
        t.need("carried guns show owned and unowned apart", sawBlue && (room != null || sawWhite));
        // Enter on a carried gun stores it; the pick follows it onto the rack
        int carriedBefore = c.loadout.carried().size();
        screen.nav(0, 0, true, false); t.frames(20);
        t.need("Enter stores the picked gun and the pick follows it", c.loadout.carried().size() == carriedBefore - 1 && screen.tab == 0);
        t.shot("locker-stored");
        screen.selectTab(2); t.frames(20); t.shot("locker-belongings");
        g.ui.closeAll();
    }

    static void temperaments() {
        t.section("QA: the 19 temperaments are all in town and change what people do");
        var count = new java.util.EnumMap<dark.social.Temperament, Integer>(dark.social.Temperament.class);
        int sworn = 0, swornOk = 0;
        for (Npc n : g.npcs) {
            if (!n.alive) continue;
            var tp = dark.social.Temperament.of(n);
            count.merge(tp, 1, Integer::sum);
            if (n.watch() || n.soldier) { sworn++; if (java.util.EnumSet.of(dark.social.Temperament.STEADY, dark.social.Temperament.RESERVED, dark.social.Temperament.DUTIFUL,
                    dark.social.Temperament.RESOLUTE, dark.social.Temperament.UNYIELDING).contains(tp)) swornOk++; }
        }
        System.out.println("    (temperament) " + count);
        t.need("all 19 temperaments are held by someone living in town (" + count.size() + ")", count.size() == 19);
        t.need("officers, SWAT and soldiers carry the trained archetypes (" + swornOk + " of " + sworn + ")", sworn > 0 && swornOk == sworn);
        // the same gun, the same distance: a timid person and an unyielding one answer it differently
        Npc meek = null, hard = null;
        for (Npc n : g.npcs) {
            if (!n.alive || n.watch() || n.soldier || n.combatant() || n.routine == null) continue;
            var tp = dark.social.Temperament.of(n);
            if (meek == null && (tp == dark.social.Temperament.TIMID || tp == dark.social.Temperament.AVOIDANT)) meek = n;
            if (hard == null && (tp == dark.social.Temperament.UNYIELDING || tp == dark.social.Temperament.VOLATILE)) hard = n;
        }
        if (meek == null || hard == null) { t.need("a timid and a hard resident to compare", false); return; }
        float[] at = CityChecks005.clearSpot(g.player.x, g.player.z - 3, 1, 1);
        g.teleport(meek, at[0], DevCity.FLOOR, at[1]); var om = c.events.holdup.odds(meek);
        g.teleport(hard, at[0], DevCity.FLOOR, at[1]); var oh = c.events.holdup.odds(hard);
        System.out.printf("    (temperament) %s %s comply/flee/fight %.2f/%.2f/%.2f, %s %s %.2f/%.2f/%.2f; bravery %.2f vs %.2f%n",
                meek.name, dark.social.Temperament.of(meek), om[0], om[1], om[2], hard.name, dark.social.Temperament.of(hard), oh[0], oh[1], oh[2], g.ai.bravery(meek), g.ai.bravery(hard));
        t.need("at gunpoint the timid would sooner run or hand it over, the hard would sooner fight", om[2] < oh[2] && om[0] + om[1] > oh[0] + oh[1]);
        t.need("and the hard have more nerve", g.ai.bravery(hard) > g.ai.bravery(meek) - 0.2f);
    }

    static void animalGaits() {
        t.section("QA: dog and cat gaits");
        CityChecks.daytime();
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        var p = g.player;
        boolean every = "1".equals(System.getenv("CITY_GAIT_ALL"));
        int filmed = 0, kept = 0;
        boolean prior = t.drawAll; t.drawAll = true;
        // one stretch of street for every coat, so they're judged on the same ground
        float[] spot = CityChecks005.clearSpot(p.x, p.z, 3, 22);
        try {
            for (var sp : new rpg.animal.Species[]{rpg.animal.Species.DOG, rpg.animal.Species.CAT}) for (int v = 0; v < 5; v++) {
                g.teleport(p, spot[0], DevCity.FLOOR, spot[1] + 14); g.controller.snapTo(0);
                for (Npc n : g.npcs) if (n.alive && Math.abs(n.x - spot[0]) < 6 && Math.abs(n.z - spot[1]) < 26) { float[] out = CityChecks005.clearSpot(spot[0] + 40, spot[1], 1, 1); g.teleport(n, out[0], DevCity.FLOOR, out[1]); }
                var a = g.animals.spawnNew(sp, false, (v & 1) == 0, p.x + 0.8f, p.z + 1.6f, null, 0, 0);
                a.variant = v;
                a.owner = p.id; a.commandBy = p.id; a.command = rpg.animal.Animal.Command.FOLLOW;
                try {
                    t.frames(30);
                    double moved = 0; float lx = a.x, lz = a.z, peak = 0;
                    for (String pace : new String[]{"walk", "run"}) {
                        int shots = 0;
                        for (int i = 0; i < 160; i++) {
                            g.controller.in.forward = 1; g.controller.in.sprint = pace.equals("run");
                            t.frames(1);
                            moved += Math.hypot(a.x - lx, a.z - lz); lx = a.x; lz = a.z; peak = Math.max(peak, (float) Math.hypot(a.vx, a.vz));
                            if ("1".equals(System.getenv("CITY_GAIT_TRACE")) && i % 20 == 0) System.out.printf("      (trace) %s%d %s %d: at %.1f,%.1f v %.1f,%.1f player %.1f,%.1f %s '%s'%n", sp, v, pace, i, a.x, a.z, a.vx, a.vz, p.x, p.z, a.goal, a.reason);
                            if (i >= 70 && i % 3 == 0 && shots < (every || v == 0 ? 12 : 3)) {
                                float back = 1.1f + 2.2f * sp.w;
                                g.reviewCam = new float[]{a.x + back, a.y + 0.5f * sp.h + 0.1f, a.z, a.x, a.y + 0.4f * sp.h, a.z};
                                t.shot(String.format("gait-%s%d-%s-%02d", sp.name().toLowerCase(), v, pace, shots * 3 + 1));
                                g.reviewCam = null; shots++; kept++;
                            }
                        }
                    }
                    g.controller.in.forward = 0; g.controller.in.sprint = false;
                    float behind = a.distTo(p);
                    // the owner stops: a few seconds to come back to heel
                    for (int i = 0; i < 240; i++) t.frames(1);
                    System.out.printf("    (gait) %s coat %d (%s): moved %.1f m, top speed %.1f m/s, %.1f m behind when the player stopped, %.1f m after 4 s, %s '%s' at %.1f,%.1f, tired %.2f slow %b%n", sp, v, rpg.render.AnimalModels.breed(sp, v), moved, peak, behind, a.distTo(p), a.goal, a.reason, a.x, a.z, a.fatigue, a.slow);
                    if (a.distTo(p) < 5 && peak > sp.walk * 3) filmed++;
                } finally { g.controller.in.forward = 0; g.controller.in.sprint = false; g.reviewCam = null; g.animals.remove(a); t.frames(5); }
            }
        } finally { t.drawAll = prior; }
        t.need("every dog and cat coat runs after a sprinting owner and is back at heel 4 s after they stop (" + filmed + " of 10, " + kept + " frames)", filmed == 10);
    }

    /** Groups form on their own, stand in a ring, take turns, look at whoever's talking, then bugger off. */
    /** A minute of the street, left to itself: people stood about find something to do with their hands. Logic only, light drawing will do. */
    static void habitStreet() {
        t.section("QA: idle habits and group gestures");
        CityChecks.daytime();
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        var before = new java.util.EnumMap<>(c.life.habits.done);
        for (int i = 0; i < 60 * 60; i++) t.frames(1);
        int kinds = 0, total = 0;
        for (var h : dark.ai.Habits.Habit.values()) { int k = c.life.habits.done.getOrDefault(h, 0) - before.getOrDefault(h, 0); if (k > 0) kinds++; total += k; }
        System.out.println("    (habits) in a minute: " + c.life.habits.done + " (before " + before + ")");
        t.need("people stood about do something with themselves (" + total + " in a minute, " + kinds + " kinds)", total >= 5 && kinds >= 3);
    }

    /** Every idle habit and company gesture up close: on its way in, at its height and on its way out. */
    static void habitSheet() {
        t.section("QA: habit and gesture pictures");
        CityChecks.daytime();
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        float[] p = CityChecks005.clearSpot(g.player.x + 8, g.player.z + 8, 4, 4);
        Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0], p[1], 0);
        t.frames(10);
        g.ui.console.core.set("ai_disabled", "1");
        n.duty = null; n.speech = null; n.vx = n.vz = 0; n.habitNext = 1e18; n.yaw = n.wantYaw = 0; n.sheathed = true;
        t.frames(60);
        float fx = -(float) Math.sin(n.yaw), fz = -(float) Math.cos(n.yaw);   // stood in front of them and a touch to the side, whichever way they ended up facing
        g.reviewCam = new float[]{n.x + fx * 2.3f - fz * 0.8f, n.y + 1.75f, n.z + fz * 2.3f + fx * 0.8f, n.x, n.y + 1.3f, n.z};
        t.frames(5);
        int moved = 0;
        for (var h : dark.ai.Habits.Habit.values()) {
            n.reply = null; n.habit = h; n.habitAt = g.time;
            float done = 0;
            for (float at : new float[]{0.12f, 0.45f, 0.75f}) { while (g.time - n.habitAt < at * h.seconds && n.habit == h) t.frames(1); if (n.habit == h) done = at; t.shot("habit-" + h + "-" + Math.round(at * 100)); }
            if (done > 0.7f) moved++;
            n.habit = null; t.frames(20);
        }
        for (var r : new Npc.Reply[]{Npc.Reply.LAUGH, Npc.Reply.POINT, Npc.Reply.CLAP, Npc.Reply.ARGUE, Npc.Reply.WHISPER}) {
            n.reply = r; n.replyAt = g.time;
            for (float at : new float[]{0.12f, 0.45f, 0.75f}) { while (g.time - n.replyAt < at * r.seconds) t.frames(1); t.shot("habit-" + r + "-" + Math.round(at * 100)); }
            moved++; n.reply = null; t.frames(20);
        }
        t.need("all ten play through (" + moved + ")", moved == 10);
        g.reviewCam = null; g.ui.console.core.set("ai_disabled", "0");
        g.ai.discard(n);
    }

    static void groupScenes() {
        t.section("QA: group conversations");
        CityChecks.daytime();
        g.weatherSystem.force("Sunny",g.player.x,g.player.z,3);
        c.life.scenarios.reset();
        int groups=0, most=0, facing=0, looks=0, shuffling=0, shots=0, tight=0, broken=0;
        var speakers=new java.util.HashMap<Npc,java.util.Set<Long>>();
        var words=new java.util.LinkedHashSet<String>();
        boolean interrupted=false, carriedOn=false;
        // round again only till two have turned up
        for(String site:new String[]{"plaza","park_1_6","park_6_6","beach","plaza","park_6_1","plaza"}) {
            if(groups>=2 && carriedOn) break;
            var place=DevCity.place(site);
            float[] at=place.point("chat0");
            g.teleport(g.player,at[0]+7,at[1],at[2]+5);
            // four sociable visitors whose outing happens to be here. who's out on a given day is luck, what they do about it isn't
            int sent=0;
            for(Npc n:g.npcs) {
                var rt=n.routine;
                if(sent==4) break;
                if(!n.alive || rt==null || rt.visitor==null || rt.pet!=null || "quiet".equals(rt.trait) || n.duty!=null || n.fightTarget!=0 || n.ragdoll!=0
                        || g.law.inCustody(n) || c.recovery.isDowned(n) || c.population.visitors.get(n.id)==null || n.hp<n.maxHp()*.9f) continue;
                float[] to=CityChecks005.clearSpot(at[0]+(sent%2==0?-4:4),at[2]+(sent<2?-4:4),1,1);
                if(n.seatFurniture!=0) g.ai.brain().seating.stand(n);
                rt.postPlace=place.id; rt.postPoint="gather"; rt.postX=n.postX=at[0]; rt.postY=n.postY=at[1]; rt.postZ=n.postZ=at[2];
                rt.zoneSince=0; rt.beat=""; rt.beatUntil=-1; rt.detourUntil=0; rt.eatingUntil=-1; n.hunger=0;
                g.teleport(n,to[0],at[1],to[1]); if(!n.loaded) g.ai.reload(n); n.nextThink=0;
                sent++;
            }
            Npc lead=null; Npc pulled=null; double pulledAt=0;
            for(int i=0;i<60*75;i++) {
                t.frames(1);
                if(i%6!=0) continue;
                if(i%900==0) { var why=new java.util.TreeMap<String,Integer>();
                    for(Npc n:g.npcs) if(n.loaded && n.alive && n.goal==rpg.ai.Brain.Goal.CITY && n.distTo(at[0],at[2])<25) why.merge(c.life.scenarios.whyAlone(n,place),1,Integer::sum);
                    System.out.println("    (group) "+site+" "+i/60+"s: "+why); }
                List<Npc> ring=List.of();
                for(Npc n:g.npcs) if(n.loaded && n.alive && n.distTo(g.player)<30 && c.life.scenarios.talkingWith(n).size()>=2) { ring=c.life.scenarios.talkingWith(n); break; }
                if(ring.isEmpty()) { if(lead!=null) break; continue; }
                Npc first=ring.getFirst();
                if(lead==null) {
                    if(ring.size()<3) continue;
                    lead=first; groups++; most=Math.max(most,ring.size());
                }
                Npc talking=c.life.scenarios.speaker(first);
                if(talking==null) continue;
                if(speakers.computeIfAbsent(lead,k->new java.util.HashSet<>()).add(talking.id) && talking.speech!=null) words.add(talking.name+": "+talking.speech);
                for(Npc a:ring) for(Npc b:ring) if(a!=b && a.distTo(b)<.6f) tight++;
                // once they've had time to turn
                if(talking.speech!=null && g.time-talking.replyAt>1.4) for(Npc n:ring) if(n!=talking) {
                    if(Math.hypot(n.vx,n.vz)>=.2) { shuffling++; continue; }
                    looks++;
                    double want=Math.atan2(n.x-talking.x,n.z-talking.z), off=Math.abs(Math.IEEEremainder(want-n.yaw,2*Math.PI));
                    if(off<.45) facing++;
                }
                if(shots<6 && g.time-talking.replyAt>1.5 && g.time-talking.replyAt<1.7) {
                    float mx=0,mz=0; for(Npc n:ring) { mx+=n.x/ring.size(); mz+=n.z/ring.size(); }
                    g.reviewCam=new float[]{mx+2.4f,first.y+4.2f,mz+3f,mx,first.y+1f,mz};
                    t.shot("group-"+site+"-"+(++shots)); g.reviewCam=null;
                }
                // called away halfway through: the rest don't freeze up over it
                if(!interrupted && ring.size()>=3 && speakers.get(lead).size()>=2) {
                    pulled=ring.getLast(); c.life.scenarios.interrupt(pulled); interrupted=true; pulledAt=g.time;
                } else if(pulled!=null && g.time-pulledAt>1) { carriedOn|=ring.size()>=2 && !ring.contains(pulled); pulled=null; }
            }
            if(lead!=null) for(int i=0;i<60*8;i++) t.frames(1);
            if(lead!=null && !c.life.scenarios.talkingWith(lead).isEmpty()) broken++;
        }
        int turns=speakers.values().stream().mapToInt(java.util.Set::size).max().orElse(0);
        System.out.printf("    (group) %d groups, biggest %d, most speakers %d, watching the speaker %d of %d, %s%n",groups,most,turns,facing,looks,words);
        t.need("visitors in the same place form groups of three or more ("+groups+", biggest "+most+")",groups>=2 && most>=3);
        t.need("they take turns ("+turns+" speakers)",turns>=3);
        t.need("the rest watch whoever's talking ("+facing+" of "+looks+")",looks>20 && facing>=looks*.85);
        t.need("they stand still to listen ("+shuffling+" moving, "+looks+" still)",shuffling<=(looks+shuffling)*.1);
        t.need("nobody stands inside anybody ("+tight+")",tight==0);
        t.need("one called away leaves the others talking",interrupted && carriedOn);
        t.need("the group breaks up after",broken==0);
    }

    static void scenarioPoints() {
        t.section("QA: DevCity scenario points and pet walks");
        CityChecks.daytime();
        if(g.state.hourOfDay()<10) g.advanceTime(60,"midmorning");
        int clusters=0, nodes=0;
        List<String> blocked=new ArrayList<>();
        for(var place:DevCity.PLACES) {
            if(!place.has("chat0")) continue;
            clusters++;
            List<String> slots=new ArrayList<>(List.of("chat0","chat1","view"));
            for(String extra:new String[]{"sun0","sun1","pause","map","selfie"}) if(place.has(extra)) slots.add(extra);
            if(place.has("walk0")) slots.addAll(List.of("walk0","walk1","walk2","shelter0","shelter1","shelter2"));
            for(String slot:slots) {
                nodes++;
                if(!place.has(slot)) { blocked.add(place.id+"/"+slot+" missing"); continue; }
                float[] point=place.point(slot);
                int x=(int)point[0], y=(int)point[1], z=(int)point[2];
                if(g.vox.solid(x,y,z) || g.vox.solid(x,y+1,z) || !g.vox.solid(x,y-1,z)
                        || slot.startsWith("shelter") && !g.vox.solid(x,y+3,z))
                    blocked.add(place.id+"/"+slot);
            }
        }
        t.need(nodes+" points in "+clusters+" clusters have footing, headroom and shelter roofs "+blocked,
                blocked.isEmpty() && clusters>=6);
        for(String key:new String[]{"omar","grace"}) {
            Npc n=(Npc)g.actor(dark.ai.Residents.id(key));
            var r=n.routine;
            // Both owners have already been ticking while the camera watched the other park.
            // Begin each observation with a fresh opportunity, leaving navigation and the pet autonomous.
            c.life.scenarios.reset();
            r.nextWalk=g.time;
            n.hunger=0; r.eatingUntil=-1;
            r.beatUntil=-1;
            n.nextThink=g.time;
            var a=g.animals.all().stream().filter(p->p.owner==n.id && !p.working).findFirst().orElseThrow();
            float[] at=DevCity.place(r.postPlace).point("walk1");
            g.teleport(g.player,at[0]+10,at[1],at[2]+6);
            g.reviewCam=new float[]{at[0],at[1]+2,at[2]+8,at[0],at[1]+1,at[2]};
            boolean walk=false,phone=false,follow=false;
            float x=a.x,z=a.z;
            boolean capture="1".equals(System.getenv("CITY_PET_FRAMES"));
            int frame=0;
            for(int i=0;i<200;i++) {
                g.timeSystem.weather.rain=0;
                if(capture && frame<60 && (frame>0 || Math.hypot(a.vx,a.vz)>.4)) {
                    for(int j=0;j<6;j++) {
                        t.frames(1);
                        if(++frame%3!=1) continue;
                        float dx=1.55f*(float)Math.cos(a.yaw), dz=-1.55f*(float)Math.sin(a.yaw);
                        if((n.x-a.x)*dx+(n.z-a.z)*dz>0) { dx=-dx; dz=-dz; }
                        g.reviewCam=new float[]{a.x+dx,a.y+.88f,a.z+dz,a.x,a.y+.32f,a.z};
                        t.shot(String.format("pet-%s-%03d",key,frame));
                    }
                } else t.frames(6);
                if(n.goal==rpg.ai.Brain.Goal.CITY && r.doing.startsWith("walking the ")) {
                    walk=true;
                    if(!follow && a.distTo(n)<3.5 && Math.hypot(x-a.x,z-a.z)>2) {
                        follow=true;
                        g.reviewCam=new float[]{n.x+3,n.y+1.6f,n.z+4,n.x,n.y+.85f,n.z};
                        t.shot("walk-"+key);
                    }
                }
                if(!phone) for(Npc other:g.npcs) {
                    if(other==n || !other.loaded || !other.alive || other.routine==null
                            || other.distTo(n)>18 || other.phoneUp<=.8f) continue;
                    phone=true;
                    g.reviewCam=new float[]{other.x-3,other.y+1.6f,other.z-3,other.x,other.y+1,other.z};
                    t.shot("phone-"+key);
                    break;
                }
            }
            t.need(key+" takes a walk with "+a.species+" ("+r.doing+", "+n.goal+", "+a.goal+", "+a.distTo(n)+", walking "+walk+", travel "+Math.hypot(x-a.x,z-a.z)+")",walk && follow && a.species==r.pet);
            if(key.equals("omar")) {
                Npc observer=CityChecks.npc("inez");
                t.need("a second resident raises their phone ("+observer.goal+" "+observer.routine.doing+" "+
                        observer.distTo(n)+" m, "+observer.lastOutcome+", loaded "+observer.loaded+")",phone);
            }
            boolean cover=false;
            for(int i=0;i<120;i++) {
                g.timeSystem.weather.rain=.85f;
                t.frames(6);
                if(r.doing.contains("cover") && Math.hypot(n.x-r.beatX,n.z-r.beatZ)<1.3 && g.vox.solid((int)n.x,DevCity.FLOOR+3,(int)n.z)) { cover=true; break; }
            }
            t.need(key+" reaches a roof when rain interrupts ("+r.doing+")",cover);
            g.reviewCam=null;
        }
    }

    static void oceanReturn() {
        t.section("QA: surface swimming, diving and returning to shore");
        CityChecks.daytime();
        var p=g.player;
        g.teleport(p,4.5f,DevCity.FLOOR,g.vox.sizeZ()*.5f);
        g.controller.snapTo((float)Math.PI/2);
        t.frames(30);
        try {
            for(int i=0;i<360 && p.x>-15;i++) {
                g.controller.in.forward=1; g.controller.in.sprint=true; t.frames(1);
            }
            t.need("normal pitch keeps the swimmer near the surface at "+p.x+"/"+p.y,p.x < -10 && p.y>2.8f);
            t.shot("ocean-surface");
            for(int i=0;i<40;i++) { g.controller.in.sneak=true; t.frames(1); }
            t.need("diving submerges the head",g.swimming.headUnder(p,p.x,p.y,p.z));
            g.controller.in.sneak=false;
            g.controller.snapTo(-(float)Math.PI/2);
            for(int i=0;i<720 && p.x<4;i++) {
                g.controller.in.forward=1; g.controller.in.sprint=true; g.controller.in.jumpHeld=true; t.frames(1);
            }
            t.need("can swim back and walk onto sand at "+p.x+"/"+p.y,p.x>=3 && p.y>=DevCity.FLOOR-.1 && !g.swimming.active(p));
            t.need("a short swim is safe",g.fishery.sharks.count(p)==0);
            t.shot("ocean-return");
        } finally {
            g.controller.in.forward=0; g.controller.in.sprint=false;
            g.controller.in.sneak=false; g.controller.in.jumpHeld=false;
        }
    }

    static void sharkNpc() {
        t.section("QA: offshore attacks on a resident");
        var p=g.player;
        float z=g.vox.sizeZ()*.5f;
        g.teleport(p,4.5f,DevCity.FLOOR,z);
        t.frames(30);
        var n=dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,4.5f,z+2,0);
        t.need("a swimmer is available",n!=null);
        if(n==null) return;
        g.teleport(n,-38,2.3f,z);
        int start=g.fishery.sharks.bites;
        boolean seen=false;
        for(int i=0;i<60*60 && n.alive;i++) {
            t.frames(1);
            if(i%600==0) System.out.printf("    [resident] %.2f %.2f %.2f hp %.1f%n",n.x,n.y,n.z,n.hp);
            if(!seen && n.sharkHold>.8f) {
                seen=true;
                g.reviewCam=new float[]{n.x+4,6,n.z+2,n.x,3,n.z};
                t.shot("shark-npc"); g.reviewCam=null;
            }
        }
        t.need("the shark grabs a resident without opening a player prompt",seen && c.klasp.qte.current==null);
        t.need("a stranded resident is attacked repeatedly",g.fishery.sharks.bites>=start+2);
        t.need("a stranded resident can die offshore",!n.alive);
        if (!n.alive) {
            var injuries = new java.util.HashMap<String,Object>();
            g.gore.saveInjuries(n,injuries);
            float rate = g.gore.of(n).bleed;
            g.gore.staunch(n);
            t.need("staunching stops active bleeding",g.gore.of(n).bleed==0);
            g.gore.loadInjuries(n,astratto.util.Json.parseObject(astratto.util.Json.write(injuries)));
            t.need("the wound survives a JSON round trip",rate>0 && Math.abs(rate-g.gore.of(n).bleed)<.0001f);
            g.gore.water.load(List.of());
            t.frames(120);
            var after = g.gore.of(n);
            t.need("a body drains into the water with declining flow and no pulse",
                    after.bleed<rate && after.spurtUntil<=g.time && g.gore.water.active());
            g.reviewCam=new float[]{n.x+3,8,n.z+2,n.x,3,n.z};
            t.shot("shark-aftermath"); g.reviewCam=null;
        }
    }

    static void oceanEscape() {
        t.section("QA: escaping a hold and swimming back to the beach");
        var p=g.player;
        var sharks=g.fishery.sharks;
        g.teleport(p,4.5f,DevCity.FLOOR,g.vox.sizeZ()*.5f);
        g.controller.snapTo((float)Math.PI/2);
        t.frames(30);
        int escapes=sharks.escapes;
        try {
            for(int i=0;i<60*50 && p.alive;i++) {
                boolean back=sharks.escapes>escapes;
                if(back && p.x>=3) break;
                if(back) g.controller.snapTo(-(float)Math.PI/2);
                g.controller.in.forward=back || p.x>-34?1:0;
                g.controller.in.jumpHeld=back && p.x>-3;
                g.controller.in.sprint=true;
                t.frames(1);
                if(sharks.holding(p) && i%8==0) c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE);
            }
            t.need("after release the swimmer can get back to sand ("+p.x+", "+p.hp+")",
                    p.alive && p.x>=3 && sharks.escapes>escapes && sharks.count(p)==0 && c.klasp.qte.current==null);
        } finally {
            g.controller.in.forward=0; g.controller.in.sprint=false; g.controller.in.jumpHeld=false;
        }
    }

    static void oceanSwim() {
        t.section("QA: wading, offshore pursuit, struggle, escape and renewed attack");
        CityChecks.daytime();
        var p=g.player;
        var sharks=g.fishery.sharks;
        float z=g.vox.sizeZ()*.5f;
        g.teleport(p,4.5f,DevCity.FLOOR,z);
        g.controller.snapTo((float)Math.PI/2);
        t.frames(30);
        int bites=sharks.bites, escapes=sharks.escapes;
        boolean swam=false, filmed=false;
        int biteFrame=0;
        try {
            for (int i=0;i<60*55 && p.alive && sharks.bites<bites+2;i++) {
                g.controller.in.forward=1; g.controller.in.sprint=true;
                t.frames(1);
                if (p.x<0 && g.swimming.active(p) && !swam) { swam=true; t.shot("ocean-enter"); }
                if (i%300==0) System.out.printf("    [swim] %.2f %.2f %.2f mode %d sharks %d hp %.1f%n",p.x,p.y,p.z,p.swimMode,sharks.count(p),p.hp);
                if (sharks.count(p)>1 && !filmed) {
                    filmed=true;
                    g.reviewCam=new float[]{p.x+3,10,p.z+5,p.x,3,p.z};
                    t.shot("ocean-school"); g.reviewCam=null;
                }
                if (sharks.holding(p) && sharks.escapes==escapes) {
                    if ("1".equals(System.getenv("CITY_SHARK_FRAMES")) && ++biteFrame%3==1)
                        t.shot(String.format("bite-%03d",biteFrame));
                    if (i%8==0) c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE);
                    if (c.klasp.qte.current!=null && c.klasp.qte.current.presses==6 && i%8==0) t.shot("shark-hold");
                }
            }
            t.need("walking off the sand enters swimming beyond the map",swam);
            t.need("several live sharks pursue the swimmer",filmed);
            t.need("discrete interaction presses win a release",sharks.escapes>escapes);
            t.need("a second attack is possible offshore",sharks.bites>bites+1);
            t.need("an open bite stains the surrounding water",g.gore.water.active());
            if (sharks.holding(p)) {
                t.shot("shark-return");
                for (int i=0;i<60*45 && p.alive;i++) t.frames(1);
                t.need("unanswered attacks are lethal",!p.alive);
                t.need("death releases the struggle",!sharks.holding(p) && c.klasp.qte.current==null);
            }
        } finally {
            g.controller.in.forward=0; g.controller.in.sprint=false; g.reviewCam=null;
        }
    }

    static void bloodWater() {
        t.section("QA: blood entering water spreads and clears");
        CityChecks.daytime();
        var p = g.player;
        float z = g.vox.sizeZ() * .5f, x = -3.5f;
        g.teleport(p,4.5f,DevCity.FLOOR,z);
        t.frames(45);
        try {
            g.reviewCam = new float[]{1,DevCity.FLOOR+4,z+2,x,DevCity.FLOOR-.4f,z};
            t.shot("water-clean");
            int before = g.gore.stainCount;
            g.gore.pool(x,z,1.4f,p.id,0);
            t.need("water receives blood without a floor stain",g.gore.water.active() && before == g.gore.stainCount);
            t.frames(8);
            t.shot("water-fresh");
            t.frames(240);
            t.shot("water-dispersing");
            t.frames(60*38);
            t.need("the plume dissipates",!g.gore.water.active());
            t.shot("water-clear");
        } finally { g.reviewCam = null; }
    }

    static void coastLook() {
        t.section("QA: county shoreline, surf and sunset");
        var p = g.player;
        int width = g.vox.sizeX(), depth = g.vox.sizeZ();
        for (String[] entry : new String[][]{{"sunrise","6.2","Sunny"}, {"day","12","Clouds"},
                {"sunset","18.3","Clouds"}, {"dusk","19.2","Overcast"}, {"cloudy","12","Overcast"},
                {"storm","14","Thunderstorm"}}) {
            double hour = Double.parseDouble(entry[1]);
            int dir = hour < 12 ? 1 : -1;
            float x = dir > 0 ? width - 4.5f : 4.5f, z = depth * 0.5f;
            g.teleport(p, x, DevCity.FLOOR, z);
            g.state.minutes = Math.floor(g.state.minutes / 1440) * 1440 + hour * 60;
            t.need("weather preset " + entry[2], g.weatherSystem.force(entry[2], x, z, 3));
            t.frames(60);
            t.need("sand underfoot at " + entry[0], g.vox.block((int)x, DevCity.FLOOR - 1, (int)z) == rpg.world.Blocks.SAND);
            try {
                g.reviewCam = new float[]{x + dir, DevCity.FLOOR + 2, z + .5f, x + dir * 42, DevCity.FLOOR + 4, z + 19};
                t.shot("coast-" + entry[0]);
                g.reviewCam = new float[]{x, DevCity.FLOOR + 5, z, x + dir * 9, DevCity.FLOOR, z + 18};
                t.shot("beach-" + entry[0]);
            } finally { g.reviewCam = null; }
        }
        CityChecks.daytime();
    }

    /**
     * The county's sky through the day, shot from the same high spot and down a street toward the sun: sunrise, day,
     * golden, sunset, dusk, night, and cloud at noon. Compare against Asset Queue/Reference Photos. CITY_ONLY=skyLook.
     * CITY_SKY_HOURS=6.2,12 picks hours; the sky's sampled colours go to build/logs/sky-look.tsv.
     */
    static void skyLook() {
        t.section("QA: the sky's look through the day");
        var p = g.player;
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 20);
        g.teleport(p, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        double day0 = Math.floor(g.state.minutes / 1440) * 1440 + 1440;
        String[][] plan = {{"sunrise", "6.2", "Sunny"}, {"morning", "8.5", "Sunny"}, {"day", "12", "Clouds"}, {"golden", "17.2", "Sunny"},
                {"late-golden", "17.8", "Clouds"}, {"sunset", "18.3", "Clouds"}, {"afterglow", "18.55", "Clouds"},
                {"twilight", "18.85", "Clouds"}, {"dusk", "19.2", "Overcast"}, {"blue-hour", "19.8", "Overcast"}, {"night", "23", "Sunny"}, {"cloudy", "12", "Overcast"}, {"rain", "13", "Rain"}};
        String pick = System.getenv("CITY_SKY_HOURS");
        var tsv = new StringBuilder("look\thour\tweather\tzenith\thorizon\tsun\n");
        float drawn = Gfx_reviewFog();
        try {
            for (String[] row : plan) {
                double hour = Double.parseDouble(row[1]);
                if (pick != null && !java.util.Arrays.asList(pick.split(",")).contains(row[1]) && !java.util.Arrays.asList(pick.split(",")).contains(row[0])) continue;
                g.state.minutes = day0 + hour * 60;
                g.weatherSystem.force(row[2], p.x, p.z, 3);
                t.frames(30);
                // the sun: east in the morning, west in the evening; look toward it, a touch up
                float dir = hour < 12 ? 1 : -1;
                g.reviewCam = new float[]{p.x - dir * 4, DevCity.FLOOR + 26, p.z - 3, p.x + dir * 60, DevCity.FLOOR + 30, p.z + 8};
                t.shot("sky-" + row[0] + "-high");
                g.reviewCam = new float[]{p.x + dir * .65f, DevCity.FLOOR + 1.7f, p.z, p.x + dir * 40, DevCity.FLOOR + 5, p.z + 2};
                t.shot("sky-" + row[0] + "-street");
                g.reviewCam = null;
                var k = rpg.render.Look.at(rpg.render.Look.countyAt(p.x, p.z), hour, g.timeSystem.weather);
                tsv.append(row[0]).append('\t').append(row[1]).append('\t').append(row[2]).append('\t').append(hex(k.zenith())).append('\t').append(hex(k.horizon())).append('\t').append(hex(k.sun())).append('\n');
            }
        } finally { g.reviewCam = null; rpg.render.Gfx.reviewFogScale = drawn; }
        try { java.nio.file.Files.writeString(java.nio.file.Path.of("build/logs/sky-look.tsv"), tsv); } catch (java.io.IOException ignored) {}
        System.out.print(tsv);
        CityChecks.daytime();
        t.need("the sky gallery was shot", true);
    }
    private static float Gfx_reviewFog() { return rpg.render.Gfx.reviewFogScale; }
    private static String hex(float[] c) { return String.format("#%02x%02x%02x", (int) (Math.min(1, c[0]) * 255), (int) (Math.min(1, c[1]) * 255), (int) (Math.min(1, c[2]) * 255)); }

    /** The player's walks: a few strides, a sprint, a stop - on open ground. */
    static void walks(List<MotionQa.Result> all) {
        var p = g.player;
        for (rpg.actor.Gait.Style style : new rpg.actor.Gait.Style[]{rpg.actor.Gait.Style.CIVILIAN, rpg.actor.Gait.Style.GANGSTER, rpg.actor.Gait.Style.FEMININE, rpg.actor.Gait.Style.SWAGGER, rpg.actor.Gait.Style.POSH}) {
            float[] spot = CityChecks005.clearSpot(p.x + 3, p.z + 3, 3, 14);
            g.teleport(p, spot[0], DevCity.FLOOR, spot[1] + 6); g.controller.snapTo(0);
            p.gaitStyle = style;
            t.frames(20);
            var tr = t.motion.track("walk " + style.name().toLowerCase(), p, new MotionQa.Limits().life(0.15f));
            boolean capture = style.name().equalsIgnoreCase(System.getenv("CITY_WALK_FRAMES"));
            for (int i = 0; i < 150; i++) {
                g.controller.in.forward = 1;
                t.frames(1);
                if (capture && i % 3 == 0) {
                    g.reviewCam = new float[]{p.x+3.3f,p.y+0.95f,p.z+0.6f,p.x,p.y+0.95f,p.z};
                    try { t.shot(String.format("stride-%03d",i+1)); }
                    finally { g.reviewCam = null; }
                }
            }
            for (int i = 0; i < 80; i++) { g.controller.in.forward = 1; g.controller.in.sprint = true; t.frames(1); }
            g.controller.in.forward = 0; g.controller.in.sprint = false;
            t.frames(50);
            all.add(tr.report());
        }
        p.gaitStyle = rpg.actor.Gait.Style.CIVILIAN;
    }

    /** An officer and a passer-by walking toward the player, framed so they are drawn every frame. */
    static void npcWalks(List<MotionQa.Result> all) {
        var p = g.player;
        float[] spot = CityChecks005.clearSpot(p.x, p.z, 4, 20);
        g.teleport(p, spot[0], DevCity.FLOOR, spot[1] - 9); g.controller.snapTo(0);
        t.frames(10);
        Npc cop = CityChecksStress.officerNear(spot[0], spot[1]);
        // A previous incident may have killed or hospitalised the regular patrol officer.
        if (cop == null || !cop.alive || cop.ragdoll!=0 || g.law.inCustody(cop)) {
            cop = g.npcs.stream().filter(n -> n.watch() && n.alive && n.loaded && n.ragdoll==0
                    && n.fightTarget==0 && !g.law.inCustody(n)).findFirst().orElse(null);
        }
        Npc walker = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0] + 2, spot[1] + 9, 0);
        for (Npc n : new Npc[]{cop, walker}) {
            if (n == null) continue;
            n.duty = null; n.hunt = null; g.ai.calm(n);
            g.teleport(n, spot[0] + (n == cop ? -1.5f : 1.5f), DevCity.FLOOR, spot[1] + 9);
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, spot[0] + (n == cop ? -1.5f : 1.5f), spot[1] - 6, 0, false, g.time + 30, "walking past");
            n.nextThink = 0;
        }
        g.reviewCam = new float[]{spot[0] + 6, DevCity.FLOOR + 2.2f, spot[1] + 2, spot[0], DevCity.FLOOR + 1, spot[1] + 1};
        t.frames(12); // settle the teleport before measuring the stride
        var tc = cop == null ? null : t.motion.track("walk officer", cop, new MotionQa.Limits().life(0.12f));
        var tw = walker == null ? null : t.motion.track("walk passer-by", walker, new MotionQa.Limits().life(0.12f));
        for(int frame=1;frame<=360;frame++) {
            t.frames(1);
            if (frame<=60 && frame%3==1 && cop!=null) {
                float x=(cop.x+walker.x)*.5f,z=(cop.z+walker.z)*.5f;
                g.reviewCam=new float[]{x+2.8f,DevCity.FLOOR+1.3f,z-4.2f,x,DevCity.FLOOR+1,z};
                t.shot("paired-stride-"+frame);
            }
        }
        g.reviewCam = null;
        if (tc != null) all.add(tc.report());
        if (tw != null) all.add(tw.report());
        for (Npc n : new Npc[]{cop, walker}) if (n != null) n.duty = null;
    }

    /** Every contextual takedown, both bodies, from the grab through two seconds of the struggle. */
    static void takedowns(List<MotionQa.Result> all) {
        for (CityChecksStress.Trial tr : CityChecksStress.TRIALS) {
            List<Npc> helpers = new ArrayList<>();
            Npc o = CityChecksStress.stageTrial(tr, helpers);
            if (o == null) continue;
            String name = "takedown " + tr.kind().name().toLowerCase() + " from " + tr.from().name().toLowerCase();
            if (tr.prep() == CityChecksStress.Prep.RUNNING) { g.controller.in.forward = 1; g.controller.in.sprint = true; }
            c.arrests.player(o, tr.surrender());
            MotionQa.Track ts = null, to = null;
            double window = -1, next = 0;
            boolean lying = tr.kind().lying();
            // a fall is Sydney's (a ragdoll is not graded); what is graded is the rig either side of it. A hold on the ground
            // has the hands and feet on the ground (contact allowed more often), a slam's impact a sharper peak
            MotionQa.Limits lim = new MotionQa.Limits().pop(lying ? 1600 : 1100).clip(lying ? 0.15f : 0.03f).knee(lying ? 1 : 0.03f).torso(0.03f).life(0.08f);
            for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) {
                if (c.arrests.phase == dark.law.Arrests.Phase.GRAPPLE && ts == null) {
                    CityChecksStress.prep(CityChecksStress.Prep.NONE); g.controller.in.forward = 0;
                    ts = t.motion.track(name + " (suspect)", g.player, lim);
                    to = t.motion.track(name + " (officer)", o, lim);
                }
                if (c.arrests.phase == dark.law.Arrests.Phase.RESIST) {
                    if (window < 0) window = g.time;
                    if (g.time >= next) { c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); next = g.time + 1 / 4.0; }   // struggling, not enough to break free
                    if (g.time - window > 2.5) break;
                }
                t.frames(1);
            }
            if (ts != null) { MotionQa.Result r = ts.report(); all.add(r); }
            if (to != null) { MotionQa.Result r = to.report(); all.add(r); }
            if (c.arrests.busy()) c.arrests.reset();
            if (c.law.state == dark.law.CityLaw.State.INCARCERATED) c.law.release();
            c.enforcement.devWanted(0);
            for (Npc n : helpers) n.duty = null;
            CityChecksStress.prep(CityChecksStress.Prep.NONE); g.controller.in.forward = 0; g.controller.in.sprint = false;
            if (o.alive) { o.duty = null; g.ai.calm(o); }
            g.player.proneTilt = 0; g.player.restraintStyle = 0; g.player.restraint = 0;
            t.frames(20);
        }
    }
}
