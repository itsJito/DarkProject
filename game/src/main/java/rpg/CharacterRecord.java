package rpg;

import astratto.util.Json;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.item.ItemDef;
import rpg.item.ItemIO;
import rpg.item.ItemStack;
import rpg.skill.Skill;

/**
 * (0.4.1, gamefixes: every future version able to read a character's data) The character, apart from the world: who
 * they are and what is theirs - name and looks, every skill's experience (by the skill's name, never its place in a
 * list), what they carry and wear, the quests' progress and journal, and their quick slots. Written into every save ({@code "character"}) and beside it as {@code character.json}; read by any
 * later version when the rest of a save is not (another version's line, another world): the world starts fresh - the
 * physical things of the old one (where the player stood, the people, the dropped items, the doors) are not carried -
 * and the character steps into it at the map's spawn with everything that was theirs.
 * <p>
 * The format only ever grows: a newer field is ignored by an older reader, a missing one is left at the new game's own;
 * an item or a skill a later version no longer has is skipped with a note, never a failure. Items keep their owner,
 * their provenance and their stolen marks.
 */
public final class CharacterRecord {
    private CharacterRecord() {}

    /** The record's format (it only grows; a reader takes what it knows). */
    public static final int FORMAT = 1;

    /** The character as it stands now. */
    public static Map<String, Object> capture(Rpg g) {
        var p = g.player;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", FORMAT);
        m.put("savedBy", Main.VERSION);
        m.put("name", p.name);
        List<Object> look = new ArrayList<>(); for (int v : p.look.toArray()) look.add(v);
        m.put("look", look);
        Map<String, Object> skills = new LinkedHashMap<>();
        long[] xp = p.skills.raw();
        for (int i = 0; i < Skill.COUNT && i < xp.length; i++) skills.put(Skill.ALL[i].name(), xp[i]);
        m.put("skills", skills);
        m.put("inv", ItemIO.inventory(p.inv)); m.put("invW", p.inv.w); m.put("invH", p.inv.h);
        m.put("eq", equipmentByName(p));
        return m;
    }

    /** Worn things by slot name (the slots' order may change; their names do not). */
    private static Map<String, Object> equipmentByName(rpg.actor.Player p) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (ItemDef.Slot s : ItemDef.Slot.values()) { ItemStack st = p.eq.get(s); if (st != null) m.put(s.name(), ItemIO.stack(st)); }
        return m;
    }

    /**
     * A record built from a whole save that predates the record (0.4.0 and before): the same things, read from where those
     * saves kept them (the player's block and the quests).
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> fromSave(Map<String, Object> root) {
        Object direct = root.get("character");
        if (direct instanceof Map<?, ?> rec) return (Map<String, Object>) rec;
        Map<String, Object> pm = Json.obj(root, "player");
        if (pm.isEmpty()) return null;   // (Json.obj gives an empty map, never null)
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", FORMAT);
        m.put("savedBy", Json.str(root, "version", SaveSystem.UNSTAMPED));
        m.put("name", Json.str(pm, "name", "Adventurer"));
        m.put("look", Json.list(pm, "look"));
        // experience was a list in skill order: in those versions the order was Skill.ALL's own
        Map<String, Object> skills = new LinkedHashMap<>();
        List<Object> xp = Json.list(pm, "xp");
        if (xp != null) for (int i = 0; i < xp.size() && i < Skill.COUNT; i++) skills.put(Skill.ALL[i].name(), ((Number) xp.get(i)).longValue());
        m.put("skills", skills);
        m.put("inv", Json.list(pm, "inv")); m.put("invW", Json.integer(pm, "invW", 0));
        Map<String, Object> eq = new LinkedHashMap<>();
        List<Object> eqList = Json.list(pm, "eq");
        ItemDef.Slot[] slots = ItemDef.Slot.values();
        if (eqList != null) for (int i = 0; i < eqList.size() && i < slots.length; i++) if (eqList.get(i) != null) eq.put(slots[i].name(), eqList.get(i));
        m.put("eq", eq);
        return m;
    }

    /**
     * Puts a record's character into this game: the new world's starting things replaced by theirs (the ledger kept
     * straight - what the new game made for the start is unmade, what the record brings is made), and the quests'
     * progress restored. Returns notes on anything that could not be brought.
     */
    @SuppressWarnings("unchecked")
    public static List<String> apply(Rpg g, Map<String, Object> m) {
        List<String> notes = new ArrayList<>();
        var p = g.player;
        p.name = Json.str(m, "name", p.name);
        List<Object> look = Json.list(m, "look");
        if (look != null && !look.isEmpty()) {
            int[] v = new int[look.size()];
            for (int i = 0; i < v.length; i++) v[i] = ((Number) look.get(i)).intValue();
            p.look = rpg.actor.Appearance.fromArray(v); p.fitBody();
        }
        // skills by name: a skill this version no longer has is noted, one it has that the record lacks keeps its start
        Map<String, Object> skills = Json.obj(m, "skills");
        if (skills != null) for (var e : skills.entrySet()) {
            Skill s = null;
            for (Skill k : Skill.ALL) if (k.name().equals(e.getKey())) s = k;
            if (s == null) { notes.add("the skill " + e.getKey() + " is not in this version"); continue; }
            p.skills.setXp(s, ((Number) e.getValue()).longValue());
        }
        // what the new game gave at the start is unmade; what the record carries is made
        for (var grid : p.grids()) for (ItemStack s : grid.stacks()) g.state.burn(s.def, s.amount);
        for (ItemDef.Slot s : ItemDef.Slot.values()) { ItemStack st = p.eq.get(s); if (st != null) g.state.burn(st.def, st.amount); }
        p.inv.clear(); p.eq.clear();
        int invW = Json.integer(m, "invW", 0);
        if (invW > 0 && invW != p.inv.w) notes.add("the pack's shape changed (" + invW + " wide then, " + p.inv.w + " now): items were repacked");
        ItemIO.inventory(p.inv, invW > 0 && invW != p.inv.w ? stripPlaces(Json.list(m, "inv")) : Json.list(m, "inv"));
        Map<String, Object> eq = Json.obj(m, "eq");
        if (eq != null) for (var e : eq.entrySet()) {
            ItemDef.Slot slot = null;
            for (ItemDef.Slot s : ItemDef.Slot.values()) if (s.name().equals(e.getKey())) slot = s;
            ItemStack st = ItemIO.stack(e.getValue());
            if (slot == null || st == null) { notes.add("a worn " + e.getKey() + " could not be brought"); continue; }
            p.eq.set(slot, st);
        }
        for (var grid : p.grids()) for (ItemStack s : grid.stacks()) g.state.mint(s.def, s.amount);
        for (ItemDef.Slot s : ItemDef.Slot.values()) { ItemStack st = p.eq.get(s); if (st != null) g.state.mint(st.def, st.amount); }
        int lost = countMissing(Json.list(m, "inv"));
        if (lost > 0) notes.add(lost + " carried item kind(s) are not in this version");
        // the record's experience is this world's starting point for the XP accounting, as a loaded save's is
        p.restore();
        return notes;
    }
    @SuppressWarnings("unchecked")
    private static List<Object> stripPlaces(List<Object> l) {
        List<Object> out = new ArrayList<>();
        if (l != null) for (Object o : l) if (o instanceof Map<?, ?> om) { Map<String, Object> c = new HashMap<>((Map<String, Object>) om); c.remove("x"); c.remove("y"); c.remove("r"); out.add(c); }
        return out;
    }
    @SuppressWarnings("unchecked")
    private static int countMissing(List<Object> l) {
        int n = 0;
        if (l != null) for (Object o : l) if (o instanceof Map<?, ?> om && rpg.item.Items.saved(Json.str((Map<String, Object>) om, "id", "")) == null) n++;
        return n;
    }

    /** The record beside a save: character.json in the same folder. */
    public static java.nio.file.Path besides(java.nio.file.Path save) {
        java.nio.file.Path dir = save.toAbsolutePath().getParent();
        return dir == null ? java.nio.file.Path.of("character.json") : dir.resolve("character.json");
    }
}
