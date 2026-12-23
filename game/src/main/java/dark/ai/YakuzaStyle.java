package dark.ai;

import java.util.Map;
import java.util.SplittableRandom;
import rpg.Rpg;
import rpg.actor.Appearance;
import rpg.ai.Npc;

/** The Yakuza: pressed, quiet, and every one of them looks like he's on his way to a meeting you're not invited to. */
public final class YakuzaStyle {
    private YakuzaStyle() {}
    private static final String[] MEN = "Haruto Ren Kaito Daichi Sota Takumi Hiroshi Kenji Ryo Akira Yuji Shun Tatsuya Masato Naoki Kazuki Kenta Yuto Satoshi Hayato".split(" ");
    private static final String[] WOMEN = "Aiko Yui Hana Emi Akari Sakura Haruka Rina Natsuki Yuka Mei Hikari Naomi Ayaka Keiko Riko Mika Sayaka Saki Mio".split(" ");
    private static final String[] LAST = "Tanaka Sato Suzuki Takahashi Yamamoto Watanabe Ito Nakamura Kobayashi Kato Yoshida Yamada Sasaki Matsumoto Inoue Kimura Hayashi Shimizu Mori Abe".split(" ");
    private static final int[] SKIN = {0, 1, 1, 2, 2, 3}, SHORT = {1, 2, 2, 3, 4, 4, 0}, LONG = {2, 9, 9, 14, 14, 4}, COLOR = {0, 0, 0, 0, 1}, BEARD = {0, 0, 0, 0, 1, 12};
    private static final String[] GUNS = {"pistol", "compact_pistol", "magnum_revolver", "smg"};

    public static String name(long seed, boolean female) {
        var r = new SplittableRandom(seed ^ 0x4A9L); var first = female ? WOMEN : MEN;
        return first[r.nextInt(first.length)] + " " + LAST[r.nextInt(LAST.length)];
    }
    public static void style(Appearance a, long seed) {
        var r = new SplittableRandom(seed ^ 0x893L); var cuts = a.female ? LONG : SHORT;
        a.skin = SKIN[r.nextInt(SKIN.length)]; a.hair = cuts[r.nextInt(cuts.length)];
        a.hairColor = a.beardColor = COLOR[r.nextInt(COLOR.length)]; a.beard = a.female ? 0 : BEARD[r.nextInt(BEARD.length)]; a.eyeColor = 1;
    }
    /** Dark suit, dark shirt, shoes you could shave in. */
    public static void dress(long seed, Map<String, String> on) {
        var r = new SplittableRandom(seed ^ 0x5017L);
        int cut = r.nextInt(5);
        on.put("top", cut == 4 ? "suit_vest" : r.nextInt(3) == 0 ? "dress_shirt_white" : "yakuza_shirt");
        if (cut < 4) on.put("outer", cut < 2 ? "yakuza_jacket" : "yakuza_jacket_ink");
        on.put("legs", cut == 2 || cut == 3 ? "pinstripe_trousers_navy" : "suit_trousers");
        on.put("shoes", r.nextBoolean() ? "oxfords_black" : "loafers_black");
        if (r.nextInt(4) == 0) on.put("eyes", "shades");
    }
    public static void arm(Rpg g, Npc n, int rank) {
        if (dark.item.CityItems.firearm(n.main())) return;
        for (var grid : n.grids()) for (var s : grid.stacks()) if (dark.item.CityItems.firearm(s.def)) return;
        People.carry(g, n, GUNS[new SplittableRandom(n.id ^ 0x6117L).nextInt(rank > 0 ? GUNS.length : 2)], 3);
    }
}
