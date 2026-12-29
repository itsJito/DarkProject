package rpg.item;

import java.util.ArrayList;
import java.util.List;

/**
 * A spatial inventory (gamefixes, Item & Inventory System): a grid of cells in which every item occupies its own
 * footprint - a sword one cell wide and four long, a body armor three by three, a coin stack one cell - so an item's bulk
 * matters as well as its weight, and gear is arranged like a puzzle. An item may lie turned (its footprint rotated).
 * Stackable items of one kind (and one owner and provenance) merge into one stack in one place.
 *
 * <p>A character carries a base grid of 8 x 5; equipped containers (a backpack, a pouch) are grids of their own, not
 * more cells in this one; world containers and corpses are grids too, and a container may be made of several
 * compartments (a shelf of small grids). A container item (a bag) holds a grid of its own and goes with it wherever it
 * goes; it may be put into another grid only when it is empty.
 *
 * <p>Every operation either applies whole or changes nothing: {@link #canAdd} and {@link #count} are the checks, and
 * {@link #add} and {@link #remove} refuse rather than apply partly. Entries keep their index while they exist (an index
 * is the item's handle for the interface: get, set, take), and an emptied index is reused.
 */
public final class Inventory {
    public static final int STACK_CAP = Integer.MAX_VALUE;
    public static int cap(ItemDef d) { return d.maxStack > 0 ? d.maxStack : STACK_CAP; }
    /** The grid's size in cells. */
    public final int w;
    public int h;
    /** Whether this grid is itself a container's (a bag, a chest, a corpse): a container item that is not empty may not go in. */
    public boolean container;
    private ItemStack[] stacks;
    private int[] px, py;
    private boolean[] turned;
    private int[] cell;   // which entry covers each cell (-1: free)

    public Inventory(int w, int h) {
        this.w = Math.max(1, w); this.h = Math.max(1, h);
        int n = this.w * this.h;
        stacks = new ItemStack[n]; px = new int[n]; py = new int[n]; turned = new boolean[n];
        cell = new int[n];
        java.util.Arrays.fill(cell, -1);
    }

    /** A grid of a number of cells (the old fixed-slot form): ten wide, as many rows as needed. */
    public Inventory(int cells) { this(Math.min(10, Math.max(1, cells)), Math.max(1, (cells + 9) / 10)); }

    /** Append rows without moving items or invalidating their slot handles. */
    public void growRows(int rows) {
        if (rows <= h) return;
        int old = cell.length, size = Math.multiplyExact(w, rows);
        stacks = java.util.Arrays.copyOf(stacks, size);
        px = java.util.Arrays.copyOf(px, size); py = java.util.Arrays.copyOf(py, size);
        turned = java.util.Arrays.copyOf(turned, size);
        cell = java.util.Arrays.copyOf(cell, size);
        java.util.Arrays.fill(cell, old, size, -1);
        h = rows;
    }

    // ------------------------------------------------------------------ footprints
    public static int fw(ItemDef d, boolean turn) { return turn ? d.gh : d.gw; }
    public static int fh(ItemDef d, boolean turn) { return turn ? d.gw : d.gh; }

    /** Whether an item of a definition fits with its corner at (x, y), turned or not, ignoring one entry (the one being moved). */
    public boolean fits(ItemDef d, int x, int y, boolean turn, int ignore) {
        int ww = fw(d, turn), hh = fh(d, turn);
        if (x < 0 || y < 0 || x + ww > w || y + hh > h) return false;
        for (int j = y; j < y + hh; j++) for (int i = x; i < x + ww; i++) { int c = cell[j * w + i]; if (c >= 0 && c != ignore) return false; }
        return true;
    }

    /** The first place an item fits (row by row; the turned way when the straight one does not), or null. */
    public int[] findSpace(ItemDef d, int ignore) {
        for (int pass = 0; pass < 2; pass++) {
            boolean turn = pass == 1;
            if (turn && d.gw == d.gh) break;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (fits(d, x, y, turn, ignore)) return new int[]{x, y, turn ? 1 : 0};
        }
        return null;
    }

    private void mark(int e, int v) {
        ItemDef d = stacks[e].footprint();
        int ww = fw(d, turned[e]), hh = fh(d, turned[e]);
        for (int j = py[e]; j < py[e] + hh; j++) for (int i = px[e]; i < px[e] + ww; i++) cell[j * w + i] = v;
    }

    private int freeEntry() { for (int i = 0; i < stacks.length; i++) if (stacks[i] == null) return i; return -1; }

    private boolean placeNew(ItemStack s, int x, int y, boolean turn) {
        int e = freeEntry();
        if (e < 0 || !fits(s.footprint(), x, y, turn, -1)) return false;
        stacks[e] = s; px[e] = x; py[e] = y; turned[e] = turn;
        mark(e, e);
        return true;
    }

    // ------------------------------------------------------------------ the old slot-shaped interface (entries)
    /** The number of entries (an upper bound on items: one a cell). */
    public int size() { return stacks.length; }
    public ItemStack get(int i) { return i >= 0 && i < stacks.length ? stacks[i] : null; }
    public int x(int i) { return px[i]; }
    public int y(int i) { return py[i]; }
    public boolean turned(int i) { return turned[i]; }
    /** The entry covering a cell, or -1. */
    public int at(int x, int y) { return x < 0 || y < 0 || x >= w || y >= h ? -1 : cell[y * w + x]; }

    /** Sets an entry: null removes it; another stack replaces it where it lies (or goes wherever it fits). False when it does not fit. */
    public boolean set(int i, ItemStack s) {
        if (i < 0 || i >= stacks.length) return false;
        if (stacks[i] != null) {
            ItemStack old = stacks[i];
            mark(i, -1);
            stacks[i] = null;
            if (s == null) return true;
            if (fits(s.footprint(), px[i], py[i], turned[i], -1)) { stacks[i] = s; mark(i, i); return true; }
            int[] sp = findSpace(s.footprint(), -1);
            if (sp == null) { stacks[i] = old; mark(i, i); return false; }
            stacks[i] = s; px[i] = sp[0]; py[i] = sp[1]; turned[i] = sp[2] == 1; mark(i, i);
            return true;
        }
        if (s == null) return true;
        int[] sp = findSpace(s.footprint(), -1);
        if (sp == null) return false;
        stacks[i] = s; px[i] = sp[0]; py[i] = sp[1]; turned[i] = sp[2] == 1; mark(i, i);
        return true;
    }

    /** Moves an entry to (x, y), turned or not; false (and nothing moved) when it does not fit there. */
    public boolean move(int i, int x, int y, boolean turn) {
        ItemStack s = get(i);
        if (s == null || !fits(s.footprint(), x, y, turn, i)) return false;
        mark(i, -1);
        px[i] = x; py[i] = y; turned[i] = turn;
        mark(i, i);
        return true;
    }

    /** Puts a stack at a place (merging into a stack of the same kind there); false when it does not fit. */
    public boolean putAt(ItemStack s, int x, int y, boolean turn) {
        if (!accepts(s)) return false;
        var drug=dark.econ.Drug.of(s.def);
        if(drug!=null && s.amount>drug.maxUnits()) return false;
        int there = at(x, y);
        if (there >= 0 && s.def.stackable && stacks[there].sameKind(s)) {
            if(dark.econ.Drug.of(s.def)!=null) return mergeLot(there,s);
            if ((long) stacks[there].amount + s.amount > cap(s.def)) return false; stacks[there].absorb(s); return true; }
        return placeNew(s.copyWhole(), x, y, turn);
    }

    private boolean mergeLot(int slot,ItemStack incoming) {
        ItemStack existing=stacks[slot];
        if((long)existing.amount+incoming.amount>dark.econ.Drug.of(existing.def).maxUnits()) return false;
        ItemStack combined=existing.copyWhole();
        combined.absorb(incoming);
        return set(slot,combined);
    }

    /** Free cells (room: an item needs its footprint of them, in the right shape). */
    public int freeSlots() { int n = 0; for (int c : cell) if (c < 0) n++; return n; }
    public boolean isEmpty() { for (ItemStack s : stacks) if (s != null) return false; return true; }

    // ------------------------------------------------------------------ adding and removing
    /** Whether a stack may go in at all (a container item that is not empty may not go into a container). */
    /** What goes in it, if it's fussy (a fridge). */
    public transient java.util.function.Predicate<ItemStack> only;
    public boolean accepts(ItemStack s) { return s != null && (only == null || only.test(s)) && s.amount > 0 && !(container && s.inner != null && !s.inner.isEmpty()); }

    /** Whether all of the stack fits (into a matching stack, or into free space shaped for it; one place a unit when it does not stack). */
    public boolean canAdd(ItemStack s) {
        if (!accepts(s)) return false;
        if(dark.econ.Drug.of(s.def)!=null || s.def.maxStack > 0) return copy().add(s);
        if (s.def.stackable) {
            for (ItemStack t : stacks) if (t != null && t.sameKind(s)) return (long) t.amount + s.amount <= STACK_CAP;
            return findSpace(s.footprint(), -1) != null;
        }
        if (s.amount == 1) return findSpace(s.footprint(), -1) != null;
        return copy().add(s);
    }

    /** Whether several stacks fit together. */
    public boolean canAddAll(List<ItemStack> list) {
        Inventory probe = copy();
        for (ItemStack s : list) if (!probe.add(s)) return false;
        return true;
    }

    /** Adds all of it or nothing; true when added. The stack is copied in (a bag's contents go with it). */
    private boolean addLot(ItemStack s,int limit) {
        if(s.amount>(long)size()*limit) return false;
        Inventory probe=copy();
        ItemStack tail=s.copyWhole();
        int remaining=s.amount;
        for(int i=0;i<size() && remaining>0;i++) {
            ItemStack t=probe.get(i);
            if(t==null || !t.sameKind(s)) continue;
            int n=Math.min(remaining,limit-t.amount);
            if(n>0 && probe.mergeLot(i,tail.copy(n))) { remaining-=n; tail.amount=remaining; }
        }
        while(remaining>0) {
            ItemStack part=tail.copy(Math.min(limit,remaining));
            int[] pos=probe.findSpace(part.footprint(),-1);
            if(pos==null || !probe.placeNew(part,pos[0],pos[1],pos[2]==1)) return false;
            remaining-=part.amount; tail.amount=remaining;
        }
        for(int i=0;i<size();i++) if(stacks[i]==null || stacks[i].amount!=probe.stacks[i].amount) stacks[i]=probe.stacks[i];
        px=probe.px; py=probe.py; turned=probe.turned; cell=probe.cell;
        return true;
    }

    public boolean add(ItemStack s) {
        if (!accepts(s)) return false;
        var drug=dark.econ.Drug.of(s.def);
        if(drug!=null) return addLot(s,drug.maxUnits());
        if (s.def.stackable && s.def.maxStack > 0) return copy().pile(s) && pile(s);
        if (s.def.stackable) {
            for (ItemStack t : stacks) if (t != null && t.sameKind(s)) { if ((long) t.amount + s.amount > STACK_CAP) return false; t.absorb(s); return true; }
            int[] sp = findSpace(s.footprint(), -1);
            return sp != null && placeNew(s.copyWhole(), sp[0], sp[1], sp[2] == 1);
        }
        // one place a unit: all of them or none
        if (s.amount == 1) { int[] sp = findSpace(s.footprint(), -1); return sp != null && placeNew(s.copyWhole(), sp[0], sp[1], sp[2] == 1); }
        if (s.amount > 1) {
            Inventory probe = copy();
            for (int k = 0; k < s.amount; k++) { int[] sp = probe.findSpace(s.footprint(), -1); if (sp == null || !probe.placeNew(s.copy(1), sp[0], sp[1], sp[2] == 1)) return false; }
        }
        for (int k = 0; k < s.amount; k++) {
            int[] sp = findSpace(s.footprint(), -1);
            placeNew(k == 0 && s.amount == 1 ? s.copyWhole() : s.copy(1), sp[0], sp[1], sp[2] == 1);
        }
        return true;
    }

    /** Tops up what's there, then starts new piles. Try it on a copy first, it don't roll back. */
    private boolean pile(ItemStack s) {
        ItemStack rest = s.copyWhole(); int max = cap(s.def);
        for (ItemStack t : stacks) if (t != null && t.sameKind(rest) && t.amount < max) { int n = Math.min(max - t.amount, rest.amount); t.absorb(rest.copy(n)); rest.amount -= n; if (rest.amount == 0) return true; }
        while (rest.amount > 0) { ItemStack part = rest.copy(Math.min(max, rest.amount)); int[] at = findSpace(part.footprint(), -1); if (at == null || !placeNew(part, at[0], at[1], at[2] == 1)) return false; rest.amount -= part.amount; }
        return true;
    }

    public int count(ItemDef d) { int n = 0; for (ItemStack t : stacks) if (t != null && t.def == d) n += t.amount; return n; }
    public boolean has(ItemDef d, int n) { return count(d) >= n; }
    public int first(ItemDef d) { for (int i = 0; i < stacks.length; i++) if (stacks[i] != null && stacks[i].def == d) return i; return -1; }

    /** Removes n of a definition (clean stacks last), returning what was taken merged by kind - or null, with nothing taken, when there are fewer. */
    public List<ItemStack> remove(ItemDef d, int n) {
        if (count(d) < n) return null;
        List<ItemStack> out = new ArrayList<>();
        int left = n;
        // Jim: his own first. Eating the sandwich you paid for isn't stealing the one you haven't
        for (int pass = 0; pass < 2; pass++) for (int i = stacks.length - 1; i >= 0 && left > 0; i--) {
            ItemStack t = stacks[i];
            if (t == null || t.def != d || (t.unpaid != null) != (pass == 1)) continue;
            int take = Math.min(left, t.amount);
            merge(out, t.copy(take));
            reduce(i,take);
            left -= take;
        }
        return out;
    }

    /** Takes an entry's stack, or part of it. */
    public ItemStack take(int i, int n) {
        ItemStack t = get(i);
        if (t == null || n <= 0) return null;
        n = Math.min(n, t.amount);
        ItemStack out = n == t.amount ? t.copyWhole() : t.copy(n);
        reduce(i,n);
        return out;
    }

    private void reduce(int i,int amount) {
        ItemStack s=stacks[i];
        mark(i,-1);
        s.amount-=amount;
        if(s.amount==0) stacks[i]=null;
        else mark(i,i);
    }

    /**
     * David: one move, all of it or none of it. at = {x, y, turned}, null finds a spot; lands on one other thing, they trade places.
     * Null when it's done, else why it ain't.
     */
    public static String shift(Inventory from, int slot, int n, Inventory to, int[] at) {
        ItemStack s = from.get(slot);
        if (s == null || n <= 0) return "Gone";
        if (s.inner == to) return "Can't go in itself";
        if (from != to && !to.accepts(s)) return "Doesn't go in there";
        if (from == to && n >= s.amount) { if (at == null) return null; if (from.move(slot, at[0], at[1], at[2] == 1)) return null; }
        Inventory a = from.copy(), b = from == to ? a : to.copy();   // try it on paper first
        if (!hop(a, slot, n, b, at)) return "No room";
        hop(from, slot, n, to, at);
        return null;
    }
    private static boolean hop(Inventory from, int slot, int n, Inventory to, int[] at) {
        int ox = from.px[slot], oy = from.py[slot]; boolean ot = from.turned[slot], whole = n >= from.stacks[slot].amount;
        ItemStack moving = from.take(slot, n);
        if (at == null) return to.add(moving);
        if (to.putAt(moving, at[0], at[1], at[2] == 1)) return true;
        int other = whole ? to.only(moving.footprint(), at[0], at[1], at[2] == 1) : -1;
        if (other < 0 || !to.accepts(moving)) return false;
        ItemStack back = to.stacks[other]; boolean bt = to.turned[other];
        if (!from.accepts(back)) return false;
        back = to.take(other, back.amount);
        return to.placeNew(moving, at[0], at[1], at[2] == 1) && (from.placeNew(back, ox, oy, bt) || from.placeNew(back, ox, oy, ot) || from.add(back));
    }
    /** The one thing lyin' in the way there, or -1: nothin', more than one, or off the edge. */
    public int only(ItemDef d, int x, int y, boolean turn) {
        int ww = fw(d, turn), hh = fh(d, turn), one = -1;
        if (x < 0 || y < 0 || x + ww > w || y + hh > h) return -1;
        for (int j = y; j < y + hh; j++) for (int i = x; i < x + ww; i++) { int c = cell[j * w + i]; if (c < 0 || c == one) continue; if (one >= 0) return -1; one = c; }
        return one;
    }

    public void swap(int a, int b) {
        ItemStack sa = get(a), sb = get(b);
        if (sa == null || sb == null) return;
        int ax = px[a], ay = py[a], bx = px[b], by = py[b];
        boolean at = turned[a], bt = turned[b];
        mark(a, -1); mark(b, -1);
        stacks[a] = sb; stacks[b] = sa;
        if (fits(sb.footprint(), ax, ay, at, -1)) { px[a] = ax; py[a] = ay; turned[a] = at; mark(a, a); }
        else { stacks[a] = sa; stacks[b] = sb; mark(a, a); mark(b, b); return; }
        if (fits(sa.footprint(), bx, by, bt, -1)) { px[b] = bx; py[b] = by; turned[b] = bt; mark(b, b); }
        else { mark(a, -1); stacks[a] = sa; stacks[b] = sb; px[a] = ax; py[a] = ay; turned[a] = at; px[b] = bx; py[b] = by; turned[b] = bt; mark(a, a); mark(b, b); }
    }

    public void clear() { java.util.Arrays.fill(stacks, null); java.util.Arrays.fill(cell, -1); }

    public List<ItemStack> stacks() { List<ItemStack> l = new ArrayList<>(); for (ItemStack s : stacks) if (s != null) l.add(s); return l; }

    /** The total weight (kg) of what is in the grid, bags' contents included. */
    public float weight() { float kg = 0; for (ItemStack s : stacks) if (s != null) kg += s.weight(); return kg; }

    /** The order a tidy pack keeps: arms, armour, tools, goods, food, bags, other things, coins last. */
    private static final ItemDef.Category[] SHELF = {ItemDef.Category.WEAPON, ItemDef.Category.ARMOR, ItemDef.Category.TOOL, ItemDef.Category.RESOURCE,
            ItemDef.Category.CONSUMABLE, ItemDef.Category.CONTAINER, ItemDef.Category.MISC, ItemDef.Category.CURRENCY};
    private static int shelf(ItemDef d) { return java.util.Arrays.asList(SHELF).indexOf(d.category()); }
    public static final java.util.Comparator<ItemStack> TIDY = java.util.Comparator.<ItemStack>comparingInt(s -> shelf(s.def))
            .thenComparing(s -> -s.footprint().gw * s.footprint().gh).thenComparing(s -> s.def.name);

    /**
     * The interface's Auto-Sort: like stacks merged, then everything laid again from the top left in {@link #TIDY}
     * order (kinds together), or - when that order leaves no room for something - largest first. False (and unchanged)
     * if neither fits.
     */
    public boolean sort() {
        List<ItemStack> l = new ArrayList<>();
        outer:
        for (ItemStack s : stacks()) {
            if (s.def.maxStack > 0 && s.def.stackable) for (int i = 0; i < l.size(); i++) { ItemStack t = l.get(i); int n = t.sameKind(s) ? Math.min(cap(s.def) - t.amount, s.amount) : 0; if (n <= 0) continue; ItemStack m = t.copyWhole(); m.absorb(s.copy(n)); l.set(i, m); if (n == s.amount) continue outer; s = s.copyWhole(); s.amount -= n; }
            else for (int i = 0; i < l.size(); i++) if (s.def.stackable && dark.econ.Drug.of(s.def)==null && l.get(i).sameKind(s)) { ItemStack m = l.get(i).copyWhole(); m.absorb(s.copyWhole()); l.set(i, m); continue outer; }
            l.add(s);
        }
        l.sort(TIDY);
        if (pack(l)) return true;
        l.sort((a, b) -> Integer.compare(b.footprint().gw * b.footprint().gh, a.footprint().gw * a.footprint().gh));
        return pack(l);
    }

    private boolean pack(List<ItemStack> l) {
        Inventory probe = new Inventory(w, h);
        probe.container = container;
        for (ItemStack s : l) { int[] sp = probe.findSpace(s.footprint(), -1); if (sp == null || !probe.placeNew(s, sp[0], sp[1], sp[2] == 1)) return false; }
        clear();
        System.arraycopy(probe.stacks, 0, stacks, 0, stacks.length);
        System.arraycopy(probe.px, 0, px, 0, px.length); System.arraycopy(probe.py, 0, py, 0, py.length);
        System.arraycopy(probe.turned, 0, turned, 0, turned.length); System.arraycopy(probe.cell, 0, cell, 0, cell.length);
        return true;
    }

    public Inventory copy() {
        Inventory c = new Inventory(w, h);
        c.container = container;
        for (int i = 0; i < stacks.length; i++) if (stacks[i] != null) { c.stacks[i] = stacks[i].copyWhole(); c.px[i] = px[i]; c.py[i] = py[i]; c.turned[i] = turned[i]; }
        System.arraycopy(cell, 0, c.cell, 0, cell.length);
        return c;
    }

    private static void merge(List<ItemStack> out, ItemStack s) {
        for (ItemStack o : out) if (o.sameKind(s) && dark.econ.Drug.of(s.def)==null) { o.absorb(s); return; }
        out.add(s);
    }
}
