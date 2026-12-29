package rpg.interact;

import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.item.Equipment;
import rpg.item.ItemDef;
import rpg.item.ItemDef.Family;
import rpg.item.ItemDef.Slot;
import rpg.item.ItemStack;
import rpg.item.Inventory;
import rpg.item.Items;
import rpg.objects.Fire;
import rpg.skill.Skill;
import rpg.world.Blocks;
import rpg.world.Places;

/**
 * What can be done with a carried item (gear changes are manual, through the inventory, with no instant
 * loadouts): eat, bury, wield or wear (into the main or off hand), light, rub, drop, examine - and remove from the
 * equipment. Each is validated and applied whole: a swap that would not fit changes nothing.
 */
public final class ItemActions {
    private final Rpg g;
    public ItemActions(Rpg g) { this.g = g; }

    /** Whether there is open water within a step or two of the actor. */
    private boolean nearWater(Actor a) {
        int bx = (int) Math.floor(a.x), bz = (int) Math.floor(a.z);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = rpg.world.Ground.cell(bx + dx, bz + dz) - 3; y <= rpg.world.Ground.cell(bx + dx, bz + dz); y++)
            if (g.vox.block(bx + dx, y, bz + dz) == rpg.world.Blocks.WATER) return true;
        return false;
    }

    public List<Option> options(Actor a, int slot) { return options(a, a.inv, slot); }

    /** What can be done with the item at a place in one of the actor's grids (the base grid or a worn bag's). */
    public List<Option> options(Actor a, Inventory grid, int slot) {
        List<Option> o = new ArrayList<>();
        ItemStack s = grid.get(slot);
        if (s == null) return o;
        ItemDef d = s.def;
        if (d.heal > 0 || dark.item.CityItems.NUTRITION.containsKey(d.id)) o.add(Option.on("eat", dark.item.CityItems.drink(d) ? "Drink" : "Eat", 10, 0));
        if (d.strengthBoost > 0) o.add(Option.on("drink", "Drink", 10, 0));
        if (d == Items.GLASS_BOTTLE) o.add(Option.when(nearWater(a), "fill_bottle", "Fill", 9, "You need to be at the water's edge.", 0));
        if (d == Items.WATER_BOTTLE) o.add(Option.on("empty_bottle", "Empty", 5, 0));
        if (dark.item.CityItems.PACKS.contains(d))
            o.add(Option.when(s.charges>0 && a.smoking==null,"smoke","Smoke ("+s.charges+"/12)",12,
                    s.charges<=0?"Empty pack":"Already smoking",0));
        else if (d.maxCharges > 0) o.add(Option.when(a.has(Items.COAL, 1) && s.charges < d.maxCharges, "recharge", "Recharge", 6, s.charges >= d.maxCharges ? "It is fully charged." : "You need coal.", 0));
        if (d == Items.BUCKET) o.add(Option.when(nearWater(a), "fill", "Fill", 9, "You need to be at the water's edge.", 0));
        if (d == Items.BUCKET_OF_WATER) o.add(Option.on("empty", "Empty", 9, 0));
        if ((d == Items.RAW_SHRIMP || d == Items.RAW_TROUT || d.id.equals("raw_crab")) && !s.stolen)
            o.add(Option.when(nearWater(a), "release", "Release", 4, "You need to be at the water's edge.", 0));
        if (Items.WOODS.containsKey(d)) {
            int lvl = fireLevel(d);
            boolean ok = a.skills.level(Skill.FIREMAKING) >= lvl && a.has(Items.TINDERBOX, 1);
            o.add(Option.when(ok, "light", "Light", 9, a.has(Items.TINDERBOX, 1) ? "You need Firemaking level " + lvl + "." : "You need a tinderbox.", 0));
        }
        if (d.equippable()) {
            String why = Equipment.refusal(d, a.skills);
            o.add(Option.when(why == null, "wield", d.slot == Slot.MAIN || d.slot == Slot.OFF ? "Wield" : "Wear", 8, why, 0));
            if (offHandable(d)) o.add(Option.when(why == null, "offhand", "Off hand", 7, why, 0));
        }
        o.add(Option.on("drop", "Drop", 2, 0));
        if (dark.econ.Drug.of(d)!=null) o.add(Option.on("use_drug",switch(dark.econ.Drug.of(d)) {
            case WEED -> "Roll and smoke";
            case PILLS, ECSTASY -> "Take one";
            case ACID -> "Take tab";
            default -> "Use";
        },7,0));
        if (dark.econ.Drug.of(d)!=null) o.add(Option.on("wrap",dark.econ.Drug.loose(s)?"Package":"Unpack",6,0));
        o.add(Option.on("examine", "Examine", 1, 0));
        return o;
    }

    /** Seconds for one lent level of Strength to ebb away (five from a bottle of ale: a little under four minutes). */
    public static final float ALE_EBB_SECONDS = 45;

    /**
     * (0.3.4, gamefixes: ale) A bottle of ale drunk: five levels of Strength lent to the drinker, ebbing away a level at a
     * time; the empty bottle is theirs to keep, fill or throw. The same for anyone who drinks one (a patron at the diner too).
     */
    public void drinkAle(Actor a, ItemDef d, long req) {
        int before = a.skills.level(Skill.STRENGTH);
        a.skills.boost(Skill.STRENGTH, d.strengthBoost);
        g.grant(a, new ItemStack(Items.GLASS_BOTTLE, 1));
        g.state.commit(req, "Drank", a.id, 0, null, 0, d.name + " strength " + before + " -> " + a.skills.level(Skill.STRENGTH));
        if (a == g.player) { g.chat.say("You drink the " + d.name.toLowerCase() + ". You feel stronger for it (+" + d.strengthBoost + " Strength for a while)."); if (g.sfx != null) g.sfx.ui("eat", 0.5f); }
    }

    public static boolean offHandable(ItemDef d) {
        return d.slot == Slot.MAIN && !d.twoHanded() && (d.family == Family.SWORD || d.family == Family.AXE || d.family == Family.MACE || d.family == Family.DAGGER);
    }

    private static int fireLevel(ItemDef logs) { int[] w = Items.WOODS.get(logs); return w == null ? 1 : w[0]; }

    public Result perform(Actor a, int slot, String action) { return perform(a, a.inv, slot, action); }

    public Result perform(Actor a, Inventory grid, int slot, String action) {
        long req = g.state.newRequestId();
        ItemStack s = grid.get(slot);
        if (s == null) return Result.no("Nothing there");
        ItemDef d = s.def;
        Result r = switch (action) {
            case "smoke" -> dark.life.Smoking.start(g,a,grid,slot);
            case "eat" -> eat(a, grid, slot, req);
            case "drink" -> {
                // (0.3.5, gamefixes: nothing done instantly) the drink is raised and drunk down over a moment; moving
                // off or being struck stops it with the drink still in hand
                g.interact.begin(new Work(a, selfTarget(a), "drink", "Drinking", 1.5f, false, g.time, () -> {
                    if (!a.has(d, 1)) return Result.no("Gone");
                    a.takeItems(d, 1);
                    g.state.burn(d, 1);
                    drinkAle(a, d, req);
                    return Result.ok();
                }));
                yield Result.started();
            }
            case "recharge" -> {
                if(dark.item.CityItems.PACKS.contains(d)) yield Result.no("This pack cannot be refilled.");
                var coal = a.takeItems(Items.COAL, 1);
                if (coal.isEmpty()) yield Result.no("You need coal to recharge it.");
                g.state.burn(Items.COAL, 1);
                s.charges = Math.min(d.maxCharges, s.charges + 10);
                g.state.commit(req, "Recharged", a.id, 0, null, 0, d.name + " -> " + s.charges + " charges");
                if (a == g.player) g.chat.say("The staff drinks in the coal's heat: " + s.charges + " charges.");
                yield Result.ok();
            }
            case "release" -> {
                if (!nearWater(a)) yield Result.no("You need to be at the water's edge.");
                grid.take(slot, 1);
                g.state.burn(d, 1);
                g.state.commit(req, "FishReleased", a.id, 0, null, 0, d.name);
                if (a == g.player) { g.chat.say("You slip the " + d.name.toLowerCase().replace("raw ", "") + " back into the water. It darts away."); }
                if (g.fx != null) g.chemistry.splash(a.x - (float) Math.sin(a.yaw) * 0.8f, rpg.world.Ground.at(a.x - (float) Math.sin(a.yaw) * 0.8f, a.z - (float) Math.cos(a.yaw) * 0.8f) - 0.2f, a.z - (float) Math.cos(a.yaw) * 0.8f);
                yield Result.ok();
            }
            case "fill" -> {
                if (!nearWater(a)) yield Result.no("You need to be at the water's edge.");
                // stooped to the water, the bucket dipped and held under while it fills
                g.interact.begin(new Work(a, selfTarget(a), "fill", "Filling the bucket", 1.4f, false, g.time, () -> {
                    if (!nearWater(a)) return Result.no("You need to be at the water's edge.");
                    if (!a.has(d, 1)) return Result.no("The bucket is gone.");
                    a.takeItems(d, 1);
                    g.state.burn(d, 1);
                    g.grant(a, new ItemStack(Items.BUCKET_OF_WATER, 1));
                    g.state.commit(req, "BucketFilled", a.id, 0, null, 0, "water");
                    if (a == g.player) g.chat.say("You fill the bucket with water.");
                    if (g.fx != null) g.chemistry.splash(a.x - (float) Math.sin(a.yaw) * 0.8f, rpg.world.Ground.at(a.x - (float) Math.sin(a.yaw) * 0.8f, a.z - (float) Math.cos(a.yaw) * 0.8f) - 0.2f, a.z - (float) Math.cos(a.yaw) * 0.8f);
                    return Result.ok();
                }));
                yield Result.started();
            }
            case "empty" -> empty(a, grid, slot, req);
            case "fill_bottle" -> {
                if (!nearWater(a)) yield Result.no("You need to be at the water's edge.");
                g.interact.begin(new Work(a, selfTarget(a), "fill", "Filling the bottle", 1.2f, false, g.time, () -> {
                    if (!nearWater(a)) return Result.no("You need to be at the water's edge.");
                    if (!a.has(d, 1)) return Result.no("The bottle is gone.");
                    a.takeItems(d, 1); g.state.burn(d, 1);
                    g.grant(a, new ItemStack(Items.WATER_BOTTLE, 1));
                    g.state.commit(req, "BottleFilled", a.id, 0, null, 0, "water");
                    if (a == g.player) g.chat.say("You fill the bottle with water.");
                    return Result.ok();
                }));
                yield Result.started();
            }
            case "empty_bottle" -> {
                grid.take(slot, 1); g.state.burn(d, 1);
                g.grant(a, new ItemStack(Items.GLASS_BOTTLE, 1));
                g.state.commit(req, "BottleEmptied", a.id, 0, null, 0, "water");
                if (a == g.player) g.chat.say("You pour the water out.");
                yield Result.ok();
            }
            case "light" -> light(a, grid, slot, d);
            case "wield" -> equip(a, grid, slot, d.slot == null ? Slot.MAIN : d.slot, req);
            case "offhand" -> offHandable(d) ? equip(a, grid, slot, Slot.OFF, req) : Result.no("Wrong hand");
            case "drop" -> {
                ItemStack moving = grid.take(slot, s.amount);
                float fx = (float) -Math.sin(a.yaw) * 0.7f, fz = (float) -Math.cos(a.yaw) * 0.7f;
                g.objects.drop(moving, a.x + fx, g.vox.groundY(a.x + fx, a.y + 1, a.z + fz) + 0.05f, a.z + fz);
                g.state.commit(req, "ItemDropped", a.id, 0, Places.jurisdiction(a.x, a.z), 0, moving.toString());
                yield Result.ok();
            }
            case "wrap", "use_drug" -> dark.life.DrugAction.start(g,a,grid,slot,action.equals("use_drug"));
            case "examine" -> { if (a == g.player) g.chat.say((dark.econ.Drug.of(d)==null?d.examine:d.name+" / "+dark.econ.Drug.of(d).describe(s)) + (s.stolen ? " (Stolen from " + g.victims(s) + ".)" : s.owner != 0 && s.owner != a.id ? " (Belongs to " + g.nameOf(s.owner) + ".)" : "")); yield Result.ok(); }
            default -> Result.no("Can't do that");
        };
        if (r.rejected() && a == g.player && r.reason() != null) g.chat.warn(r.reason());
        return r;
    }

    private Result eat(Actor a, Inventory grid, int slot, long req) {
        ItemStack s = grid.get(slot);
        if (a.cs.castCooldown > 0) return Result.no(null);
        ItemDef food = s.def;
        // (0.3.5, gamefixes: nothing done instantly) eaten bite by bite (Rig: the hand to the mouth): the health comes
        // with the last bite; moving off or being struck stops the meal with the food still in hand
        g.interact.begin(new Work(a, selfTarget(a), "eat", "Eating", 1.4f, false, g.time, () -> {
            if (!a.has(food, 1)) return Result.no("Gone");
            a.takeItems(food, 1);
            g.state.burn(food, 1);
            float before = a.hp;
            a.hp = Math.min(a.maxHp(), a.hp + a.maxHp() * dark.item.CityItems.meal(food).hp() / 100 * (a == g.player ? g.city.needs.help('h') : 1));
            a.cs.castCooldown = 0.4f;
            g.state.commit(req, "Ate", a.id, 0, null, 0, food.name + String.format(" hp %.0f -> %.0f", before, a.hp));
            // (DarkProject) in DevCity what is eaten feeds the hunger meter (dark.life.Needs)
            if (a instanceof rpg.ai.Npc n && food == dark.item.CityItems.DONUT) {
                n.hunger = Math.max(0,n.hunger-dark.item.CityItems.NUTRITION.get(food.id));
                if (n.routine != null) { n.routine.lastSnack = g.time; g.city.trade.snack(n); }
            }
            if (dark.item.CityItems.cocktail(food)) { g.city.alcohol.sip(a, dark.item.CityItems.COCKTAILS.get(food.id)); var bar = g.city.smart.counters.bars.stream().filter(b -> a.distTo(b.f.x, b.f.z) < 14).findFirst().orElse(null); if (bar != null) bar.leave(a, food.id); }   // Simon: the glass stays there, you don't walk out with it
            if (a == g.player) { g.city.needs.ate(food); if (g.sfx != null) g.sfx.ui("eat", 0.6f); return Result.ok(); }
            return Result.ok();
        }));
        return Result.started();
    }

    private Result light(Actor a, Inventory grid, int slot, ItemDef logs) {
        int lvl = fireLevel(logs);
        if (a.skills.level(Skill.FIREMAKING) < lvl) return Result.no("You need a Firemaking level of " + lvl + " to light " + logs.name.toLowerCase() + ".");
        if (!a.has(Items.TINDERBOX, 1)) return Result.no("You need a tinderbox to light a fire.");
        String why = fireSpot(a);
        if (why != null) return Result.no(why);
        if (a == g.player) g.chat.say("You attempt to light the logs.");
        g.interact.begin(new Work(a, selfTarget(a), "light", "Lighting a fire", 1.6f, false, g.time, () -> {
            String w2 = fireSpot(a);
            if (w2 != null) return Result.no(w2);
            if (grid.get(slot) == null || grid.get(slot).def != logs) return Result.no("The logs are gone.");
            if (!a.has(Items.TINDERBOX, 1)) return Result.no("You need a tinderbox.");
            grid.take(slot, 1);
            g.state.burn(logs, 1);
            float fx = a.x - (float) Math.sin(a.yaw) * 0.9f, fz = a.z - (float) Math.cos(a.yaw) * 0.9f;
            int fl = a.skills.level(Skill.FIREMAKING);
            Fire f = g.objects.add(new Fire(g.state.newEntityId(), fx, g.vox.groundY(fx, a.y + 0.5f, fz), fz, g.state.minutes + 60 + 3 * fl + 30 * (lvl / 15), a.id));
            var ev = g.state.commit("FireLit", a.id, f.id, Places.jurisdiction(fx, fz), 0, logs.name);

            if (a == g.player) g.chat.say("The fire catches and the logs begin to burn.");
            g.sfx.play("crackle", fx, f.y, fz, 0.6f);
            return Result.ok();
        }));
        return Result.started();
    }

    /**
     * A bucket of water poured out in front: it wets what is there (the chemistry's water), and a fire it lands on goes
     * out. The bucket is kept.
     */
    private Result empty(Actor a, Inventory grid, int slot, long req) {
        float fx = a.x - (float) Math.sin(a.yaw) * 1.0f, fz = a.z - (float) Math.cos(a.yaw) * 1.0f, fy = g.vox.groundY(fx, a.y + 0.5f, fz);
        grid.take(slot, 1);
        g.state.burn(Items.BUCKET_OF_WATER, 1);
        g.grant(a, new ItemStack(Items.BUCKET, 1));
        g.chemistry.emit(a, astratto.bridge.AstrattoNative.CHEM_WATER, fx, fy + 0.3f, fz, 1.2f, 3, 0.6f);
        if (g.fx != null) g.chemistry.splash(fx, fy + 0.1f, fz);
        Fire doused = null;
        for (var o : g.objects.all()) if (o instanceof Fire f && !f.removed && Math.hypot(f.x - fx, f.z - fz) < 1.5) { doused = f; f.outAt = g.state.minutes; }
        g.state.commit(req, "BucketEmptied", a.id, doused == null ? 0 : doused.id, Places.jurisdiction(fx, fz), 0, doused == null ? "on the ground" : "on a fire");
        if (a == g.player) g.chat.say(doused == null ? "You empty the bucket." : "You empty the bucket over the fire. It hisses out.");
        if (doused != null && g.sfx != null) g.sfx.play("splash", fx, fy, fz, 0.6f);
        return Result.ok();
    }

    /** Fires go on open ground: not indoors, not in water, not on top of another fire. */
    private String fireSpot(Actor a) {
        float fx = a.x - (float) Math.sin(a.yaw) * 0.9f, fz = a.z - (float) Math.cos(a.yaw) * 0.9f;
        int bx = (int) Math.floor(fx), bz = (int) Math.floor(fz), by = (int) Math.floor(a.y + 0.1f);
        int ground = g.vox.block(bx, by - 1, bz);
        if (g.vox.solid(bx, by, bz) || ground == Blocks.WATER || g.vox.block(bx, by, bz) == Blocks.WATER) return "You can't light a fire there.";
        if (ground == Blocks.PLANKS || ground == Blocks.DEBUG_FLOOR) return "You can't light a fire here.";
        for (var o : g.objects.all()) if (o instanceof Fire f && Math.hypot(f.x - fx, f.z - fz) < 1.2) return "There's already a fire here.";
        return null;
    }

    /** Equips from an inventory slot into an equipment slot, swapping out whatever was there (and a two-hander's other hand). */
    /** Equips the first of a definition the actor carries, from whichever grid holds it. */
    public Result equipFirst(Actor a, rpg.item.ItemDef d, Slot where, long req) {
        for (Inventory grid : a.grids()) { int i = grid.first(d); if (i >= 0) return equip(a, grid, i, where, req); }
        return Result.no("Nothing there");
    }

    public Result equip(Actor a, int slot, Slot where, long req) { return equip(a, a.inv, slot, where, req); }

    public Result equip(Actor a, Inventory grid, int slot, Slot where, long req) {
        ItemStack s = grid.get(slot);
        if (s == null) return Result.no("Nothing there");
        ItemDef d = s.def;
        String why = Equipment.refusal(d, a.skills);
        if (why != null) return Result.no(why);
        if (a.cs.busy()) return Result.no("Not mid-swing");
        List<Slot> clear = new ArrayList<>();
        clear.add(where);
        if (where == Slot.MAIN && d.twoHanded() && a.eq.get(Slot.OFF) != null) clear.add(Slot.OFF);
        if (where == Slot.OFF && a.main() != null && a.main().twoHanded()) clear.add(Slot.MAIN);
        // ammunition of the same kind joins the worn stack
        ItemStack worn = a.eq.get(where);
        if (where == Slot.AMMO && worn != null && worn.sameKind(s)) {
            worn.absorb(grid.take(slot, s.amount));   // Chris: my bug from the shelf, but with bullets. take() empties s, so this was topping you up with none and eating the box
            g.state.commit(req, "Equipped", a.id, 0, null, 0, d.name + " -> " + where);
            return Result.ok();
        }
        // what comes off must fit, counting the slot the new item frees
        Inventory probe = grid.copy();
        probe.take(slot, s.amount);
        for (Slot c : clear) if (a.eq.get(c) != null && !probe.add(a.eq.get(c))) return Result.no("No room");
        ItemStack moving = grid.take(slot, s.amount);
        for (Slot c : clear) { ItemStack off = a.eq.get(c); if (off != null) { a.eq.set(c, null); if (!a.store(off)) g.objects.drop(off, a.x, a.y + 0.05f, a.z); } }
        a.eq.set(where, moving);
        g.state.commit(req, "Equipped", a.id, 0, null, 0, d.name + " -> " + where);
        // a blade drawn rings from its scabbard; anything else is fitted with the usual click
        boolean blade = d.family == ItemDef.Family.SWORD || d.family == ItemDef.Family.LONGSWORD || d.family == ItemDef.Family.SCIMITAR || d.family == ItemDef.Family.DAGGER;
        if (g.sfx != null) { if (blade) g.sfx.play("draw", a.x, a.eyeY(), a.z, 0.45f, 1, 12); else if (a == g.player) g.sfx.ui("click", 0.4f); }
        return Result.ok();
    }

    public Result unequip(Actor a, Slot where) {
        ItemStack s = a.eq.get(where);
        if (s == null) return Result.no("Nothing there");
        if (a.cs.busy()) return Result.no("Not mid-swing");
        if (!a.canStore(s)) return Result.no("No room");
        a.eq.set(where, null);
        a.store(s);
        g.state.commit("Unequipped", a.id, 0, null, 0, s.def.name);
        // a blade put away slides home into its scabbard
        boolean blade = s.def.family == ItemDef.Family.SWORD || s.def.family == ItemDef.Family.LONGSWORD || s.def.family == ItemDef.Family.SCIMITAR || s.def.family == ItemDef.Family.DAGGER;
        if (blade && g.sfx != null) g.sfx.play("sheath", a.x, a.eyeY(), a.z, 0.4f, 1, 10);
        return Result.ok();
    }

    /** Drops the original equipped stack, including any contents, without requiring free pack space. */
    public Result dropEquipped(Actor a, Slot where) {
        ItemStack item = a.eq.get(where);
        if (item == null) return Result.no("Nothing there");
        if (a.cs.busy()) return Result.no("Not mid-swing");
        a.eq.set(where, null);
        float x = a.x - (float)Math.sin(a.yaw) * 0.7f, z = a.z - (float)Math.cos(a.yaw) * 0.7f;
        g.objects.drop(item, x, g.vox.groundY(x, a.y + 1, z) + 0.05f, z);
        g.state.commit("ItemDropped", a.id, 0, Places.jurisdiction(a.x, a.z), 0, item.toString());
        return Result.ok();
    }

    /** Work needs a target that exists for as long as the actor does. */
    public static Interactable selfTarget(Actor a) {
        return new Interactable() {
            public long id() { return a.id; }
            public String label() { return a.name; }
            public float ax() { return a.x; }
            public float ay() { return a.y; }
            public float az() { return a.z; }
            public boolean exists() { return a.alive; }
            public List<Option> options(Rpg g, Actor x) { return List.of(); }
            public Result perform(Rpg g, Actor x, String id, long r) { return Result.no(null); }
        };
    }
}
