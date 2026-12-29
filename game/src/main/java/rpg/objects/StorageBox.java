package rpg.objects;

import java.util.function.LongPredicate;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.item.Inventory;

/** David: somebody's own box. Real grid, real owner, real lock. The wood you see is a Furniture, this is what's inside it. */
public final class StorageBox extends Container {
    /** How big inside, how tall outside, how good the lock is. Ain't none of 'em bigger than 10 by 8. */
    public enum Size {
        LOCKBOX(4, 3, 1, 30, Furniture.Kind.LOCKBOX), FOOTLOCKER(6, 5, 1, 5, Furniture.Kind.FOOTLOCKER), TRUNK(8, 6, 1, 15, Furniture.Kind.TRUNK), CABINET(10, 8, 2, 50, Furniture.Kind.CABINET);
        public final int w, h, tall, lock; public final Furniture.Kind kind;
        Size(int w, int h, int tall, int lock, Furniture.Kind kind) { this.w = w; this.h = h; this.tall = tall; this.lock = lock; this.kind = kind; }
        public static Size of(Furniture.Kind k) { for (Size s : values()) if (s.kind == k) return s; return null; }
    }
    public final Size size;
    /** What you see and walk into. */
    public final Furniture body;
    /** The place it's in (a DevCity place id). */
    public final String home;
    /** Everybody else livin' there. They go in it too. */
    public transient LongPredicate shares = id -> false;

    public StorageBox(long id, Size size, Furniture body, String home) {
        super(id, size.kind.title, "vault", body.x, body.floor + .5f, body.z, 0, new Inventory(size.w, size.h));
        this.size = size; this.body = body; this.home = home; lockLevel = size.lock; floorY = body.floor; contents.container = false;   // a packed bag goes in a trunk, sure
    }
    /** Theirs, or they live with whoever's it is. Nobody's box is everybody's. */
    public boolean mine(Actor a) { return owner == 0 || owner == a.id || shares.test(a.id); }
    @Override public boolean isTheft(Actor a) { return !mine(a); }
    /** A lock don't mean nothin' to somebody with the key. */
    @Override protected boolean shut(Actor a) { return locked && !mine(a); }
    /** You point at the furniture, never at this. */
    @Override public java.util.List<Option> options(Rpg g, Actor a) { return java.util.List.of(); }
    @Override public float focusRadius() { return .7f; }
    @Override public float focusEntry(float ox, float oy, float oz, float dx, float dy, float dz) { return Float.POSITIVE_INFINITY; }
    @Override public Result perform(Rpg g, Actor a, String action, long req) {
        if (shut(a) && !action.equals("lockpick")) return Result.no("Locked");
        if (!body.exists()) return Result.no("Broken");
        return super.perform(g, a, action, req);
    }
}
