package rpg.objects;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.interact.Work;
import rpg.interact.WorldObject;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.item.Inventory;
import rpg.skill.Skill;
import rpg.skill.XpTable;

/** The test map's labelled test fixtures that are not containers, nodes or stations. */
public final class Fixtures {
    private Fixtures() {}

    /** Discoverable course marker; traversal itself probes the same geometry anywhere in the world. */
    public static final class Climb extends WorldObject {
        public Climb(long id, String name, float x, float y, float z) { super(id, "climb", name, x, y, z); }
        @Override public List<Option> options(Rpg g, Actor a) { return List.of(); }
        @Override public Result perform(Rpg g, Actor a, String action, long req) {
            return Result.no("Face a ledge and hold Sprint to climb it (Agility 5); jump at a fence or a low wall to vault it (Agility 2).");
        }
    }

    /** The equipment cabinet: every tier's gear for equipment-requirement tests (test supply - it mints what it hands out). */
    public static final class Cabinet extends WorldObject {
        public Cabinet(long id, float x, float y, float z) { super(id, "cabinet", "Equipment cabinet", x, y, z); }
        @Override public float focusRadius() { return 1f; }
        @Override public List<Option> options(Rpg g, Actor a) { return List.of(Option.on("open", "Browse gear", 10, g.cfg.interactRange), Option.on("kit", "Take combat test kit", 5, g.cfg.interactRange)); }
        @Override public Result perform(Rpg g, Actor a, String action, long req) {
            String why = reach(g, a, g.cfg.interactRange);
            if (why != null) return Result.no(why);
            if (action.equals("open")) { if (a == g.player) g.ui.openCabinet(this); return Result.ok(); }
            if (action.equals("kit")) {
                List<ItemStack> kit = List.of(new ItemStack(dark.item.CityItems.PISTOL, 1), new ItemStack(dark.item.CityItems.GUNS.get("pistol").ammo(), 60),
                        new ItemStack(dark.item.CityItems.KNIFE, 1), new ItemStack(dark.item.CityItems.BAT, 1), new ItemStack(dark.item.CityItems.BANDAGE, 4));
                return give(g, a, kit, req);
            }
            if (action.startsWith("take:")) {
                ItemDef d = Items.find(action.substring(5));
                if (d == null) return Result.no("No such item.");
                return give(g, a, List.of(new ItemStack(d, d.stackable ? 100 : 1)), req);
            }
            return Result.no("You can't do that.");
        }
        private Result give(Rpg g, Actor a, List<ItemStack> l, long req) {
            if (!a.canStoreAll(l)) return Result.no("You don't have enough inventory space.");
            for (ItemStack s : l) g.grant(a, s);
            g.state.commit(req, "TestSupplyTaken", a.id, id, jurisdiction(), 0, l.toString());
            return Result.ok();
        }
    }

    /** The debug terminal: opens the developer console. */
    public static final class Terminal extends WorldObject {
        public Terminal(long id, float x, float y, float z) { super(id, "terminal", "Debug terminal", x, y, z); }
        @Override public float focusRadius() { return 1f; }
        @Override public List<Option> options(Rpg g, Actor a) {
            List<Option> o = new ArrayList<>();
            o.add(Option.on("use", "Use terminal", 10, g.cfg.interactRange));
            return o;
        }
        @Override public Result perform(Rpg g, Actor a, String action, long req) {
            String why = reach(g, a, g.cfg.interactRange);
            if (why != null) return Result.no(why);
            if (action.equals("use")) { if (a == g.player) { if (!g.ui.console.isOpen()) g.ui.console.toggle(); g.ui.console.print("The debug terminal: the developer console (` anywhere). Try give, goto, spawn ... ('commands' lists them all)", 0xFFE6E6E0); } return Result.ok(); }
            return Result.no("You can't do that.");
        }
    }

    /** Whether someone carries or wears a thing. */
    private static boolean owns(Actor a, rpg.item.ItemDef d) {
        if (a.has(d, 1)) return true;
        for (rpg.item.ItemDef.Slot s : rpg.item.ItemDef.Slot.values()) if (a.eq.def(s) == d) return true;
        return false;
    }

    /** A market stall: its goods belong to the merchant; stealing from it is Thieving, and a crime if seen. Restocks over time. */
    public static final class Stall extends WorldObject {
        public final Inventory goods = new Inventory(10, 1);   // a counter of five loaves
        /** The Thieving level stealing from a stall asks. */
        public static final int LEVEL = 5;
        public final int level = LEVEL;
        public double restockAt;
        public Stall(long id, float x, float y, float z, long owner) { super(id, "stall", "Market stall", x, y, z); this.owner = owner; }
        @Override public float focusRadius() { return 1.1f; }
        @Override public List<Option> options(Rpg g, Actor a) {
            boolean lvl = a.skills.level(Skill.THIEVING) >= level, any = !goods.isEmpty(), room = goods.isEmpty() || a.canStore(goods.stacks().get(0).copy(1));
            return List.of(Option.when(lvl && any && room, "steal", "Steal from", 10, !lvl ? "You need Thieving level " + level + "." : !any ? "The stall is empty." : "Your inventory is too full.", g.cfg.interactRange));
        }
        @Override public Result perform(Rpg g, Actor a, String action, long req) {
            String why = reach(g, a, g.cfg.interactRange);
            if (why != null) return Result.no(why);
            if (!action.equals("steal")) return Result.no("You can't do that.");
            if (a.skills.level(Skill.THIEVING) < level) return Result.no("You need Thieving level " + level + " to steal from this stall.");
            g.interact.begin(new Work(a, this, "steal", "Stealing", 1.2f, false, g.time, () -> {
                long r2 = g.state.newRequestId();
                String w2 = reach(g, a, g.cfg.interactRange);
                if (w2 != null) return Result.no(w2);
                int slot = -1;
                for (int i = 0; i < goods.size(); i++) if (goods.get(i) != null) { slot = i; break; }
                if (slot < 0) return Result.no("The stall is empty.");
                ItemStack s = goods.get(slot).copy(1);
                s.owner = owner; s.markStolen(owner);
                if (!a.canStore(s)) return Result.no("Your inventory is too full.");
                goods.take(slot, 1);
                a.store(s);
                var ev = g.state.commit(r2, "ItemTaken", a.id, id, jurisdiction(), 0, s + " from the stall");
                g.law.theft(a, owner, s, this, ev.id());

                if (a == g.player) g.chat.say("You steal " + s.def.name.toLowerCase() + " from the stall.");
                return Result.ok();
            }));
            return Result.started();
        }
        public void update(Rpg g) {
            if (g.state.minutes >= restockAt) {
                restockAt = g.state.minutes + 20;
                if (goods.count(Items.BREAD) < 5 && goods.add(new ItemStack(Items.BREAD, 1, owner, false, id))) g.state.mint(Items.BREAD, 1);
            }
        }
        @Override public String inspect(Rpg g) { return super.inspect(g) + "\n  goods=" + goods.stacks(); }
        @Override public Map<String, Object> save() { Map<String, Object> m = super.save(); m.put("goods", rpg.item.ItemIO.inventory(goods)); m.put("restockAt", restockAt); return m; }
        @Override public void load(Rpg g, Map<String, Object> m) { super.load(g, m); rpg.item.ItemIO.inventory(goods, astratto.util.Json.list(m, "goods")); restockAt = astratto.util.Json.num(m, "restockAt", 0); }
    }

    /** The quest-state kiosk: the debug quest panel (flags, the test quest's state machine, the removable NPC). */
    public static final class Kiosk extends WorldObject {
        public Kiosk(long id, float x, float y, float z) { super(id, "kiosk", "Quest-state kiosk", x, y, z); }
        @Override public float focusRadius() { return 1f; }
        @Override public List<Option> options(Rpg g, Actor a) { return List.of(Option.on("use", "Use quest panel", 10, g.cfg.interactRange)); }
        @Override public Result perform(Rpg g, Actor a, String action, long req) {
            String why = reach(g, a, g.cfg.interactRange);
            if (why != null) return Result.no(why);
            if (a == g.player) g.ui.openKiosk();
            return Result.ok();
        }
    }
}
