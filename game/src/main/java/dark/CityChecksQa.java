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
                collection.stream().allMatch(s->s.price>=25 && s.price<=65));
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

    static void leisureQa() {
        t.section("QA: outdoor leisure observed in live routines");
        CityChecks.daytime();
        g.weatherSystem.force("Sunny",g.player.x,g.player.z,3);
        var seen=java.util.EnumSet.noneOf(Npc.Leisure.class);
        var beach=DevCity.placeOrNull("beach");
        if(!t.need("dry shoreline has sunbathing points",beach!=null && beach.has("sun0"))) return;
        for(String site:new String[]{"beach","plaza","park_1_6","park_6_1","park_6_6","court"}) {
            var place=DevCity.place(site);
            var at=place.point("gather");
            g.teleport(g.player,at[0]+6,at[1],at[2]+3);
            for(int i=0;i<90;i++) {
                t.frames(12);
                for(Npc n:g.npcs) {
                    if(!n.loaded || n.leisureBlend<.9f || n.leisure==Npc.Leisure.NONE || n.distTo(g.player)>23 ||
                            n.leisure==Npc.Leisure.SELFIE && n.phoneUp<.85f || !seen.add(n.leisure)) continue;
                    float dx=(float)Math.sin(n.yaw), dz=(float)Math.cos(n.yaw);
                    boolean sun=n.leisure==Npc.Leisure.SUNBATHE;
                    g.reviewCam=new float[]{n.x-2.4f*dx+1.6f*dz,n.y+(sun?2.3f:1.65f),n.z-2.4f*dz-1.6f*dx,n.x,n.y+(sun?.25f:1.12f),n.z};
                    t.shot("leisure-"+n.leisure);
                    g.reviewCam=null;
                }
            }
            if(seen.size()==Npc.Leisure.values().length-1) break;
        }
        t.need("residents independently performed "+seen,seen.size()==Npc.Leisure.values().length-1);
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
        float[] spot = CityChecks005.clearSpot(p.x, p.z, 4, 20);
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
        Npc walker = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0] + 2, spot[1] + 9, 0);
        for (Npc n : new Npc[]{cop, walker}) {
            if (n == null) continue;
            n.duty = null; n.hunt = null; g.ai.calm(n);
            g.teleport(n, spot[0] + (n == cop ? -1.5f : 1.5f), DevCity.FLOOR, spot[1] + 9);
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, spot[0] + (n == cop ? -1.5f : 1.5f), spot[1] - 6, 0, false, g.time + 30, "walking past");
            n.nextThink = 0;
        }
        g.reviewCam = new float[]{spot[0] + 6, DevCity.FLOOR + 2.2f, spot[1] + 2, spot[0], DevCity.FLOOR + 1, spot[1] + 1};
        var tc = cop == null ? null : t.motion.track("walk officer", cop, new MotionQa.Limits().life(0.12f));
        var tw = walker == null ? null : t.motion.track("walk passer-by", walker, new MotionQa.Limits().life(0.12f));
        t.frames(60 * 6);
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
