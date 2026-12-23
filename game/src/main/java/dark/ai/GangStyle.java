package dark.ai;

import dark.role.Roles.Role;
import java.util.Map;
import java.util.SplittableRandom;
import rpg.Rpg;
import rpg.actor.Appearance;
import rpg.ai.Npc;

/**
 * What a gang's people look like: names, faces, hair, colours on their back and what's in the waistband. Most of a crew
 * comes from the same neighbourhood; about one in ten walked in from somewhere else and nobody gives a shit.
 */
public final class GangStyle {
    private GangStyle() {}

    private record Look(String[] men, String[] women, String[] last, int[] skin, int[] menHair, int[] womenHair, int[] hairColor, int[] beards, String[] guns) {}
    private static final Look DEMONIOS = new Look(
            "Mateo Diego Alejandro Luis Javier Carlos Andrés Miguel Rafael Gabriel Emiliano Nicolás Santiago Daniel Julio Tomás Ángel Ernesto Héctor Rodrigo".split(" "),
            "Camila Valeria Isabel Lucía Marisol Sofía Elena Gabriela Daniela Natalia Carmen Adriana Rosa Ximena Ana Paloma Eva Alejandra Inés Beatriz".split(" "),
            "Morales Rivera Cruz Reyes Santiago Delgado Ortiz Mendoza Navarro Castillo Herrera Flores Romero Vargas Ríos Vega Serrano Medina Salazar Torres".split(" "),
            new int[]{2, 3, 3, 4, 4, 5, 5, 6}, new int[]{0, 1, 1, 2, 4, 6, 7, 7}, new int[]{9, 10, 10, 14, 14, 2}, new int[]{0, 0, 0, 1, 1, 2}, new int[]{0, 1, 1, 3, 6, 13, 15},
            new String[]{"pistol", "pistol", "compact_pistol", "smg", "pump_shotgun", "magnum_revolver"});
    private static final Look KINFOLK = new Look(
            "Jamal Malik Darius Isaiah Andre Marcus DeShawn Jordan Elijah Xavier Jalen Donovan Cameron Miles Terrence Quincy Malcolm Aaron Avery Devon".split(" "),
            "Aaliyah Imani Nia Jasmine Maya Brianna Amara Simone Zora Destiny Kiara Taylor Morgan Alicia Renee Jada Layla Naomi Tiana Camille".split(" "),
            "Johnson Williams Brown Davis Jackson Robinson Harris Thompson Moore Thomas Anderson Lewis Walker Clark Young Allen Wright Carter Mitchell Brooks".split(" "),
            new int[]{7, 8, 8, 9, 9, 10, 10, 11}, new int[]{0, 5, 5, 7, 7, 8, 11, 15}, new int[]{5, 11, 11, 15, 14}, new int[]{0, 0, 0, 0, 1}, new int[]{0, 0, 1, 4, 6, 13, 15},
            new String[]{"pistol", "compact_pistol", "pistol", "smg", "pump_shotgun", "assault_rifle"});

    private static Look look(Role gang) { return gang == Role.KINFOLK ? KINFOLK : DEMONIOS; }
    private static <T> int pick(SplittableRandom r, int[] a) { return a[r.nextInt(a.length)]; }
    /** The one in ten who isn't from the block. */
    private static boolean outsider(long seed) { return new SplittableRandom(seed ^ 0x0DD5L).nextInt(10) == 0; }

    public static int rank(long seed) { double at = new SplittableRandom(seed ^ 0x7A4EL).nextDouble(); return at < .5 ? 0 : at < .85 ? 1 : 2; }
    /** Where somebody off the street stands: mostly nobodies, a few who've put work in, now and then the one giving orders. */
    public static String title(Role gang, long seed) {
        int rank = rank(seed);
        return gang == Role.DEMONIOS ? "Demonios " + new String[]{"chequeo", "homeboy", "palabrero"}[rank] : "Kinfolk " + new String[]{"BG", "YG", "shotcaller"}[rank];
    }
    public static String name(Role gang, long seed, boolean female) {
        var r = new SplittableRandom(seed ^ 0x6A46L);
        Look k = look(gang);
        if (outsider(seed)) { String n = rpg.ai.Names.drawn(seed, female); return n.indexOf(' ') < 0 ? n + " " + k.last[r.nextInt(k.last.length)] : n; }
        String[] first = female ? k.women : k.men;
        return first[r.nextInt(first.length)] + " " + k.last[r.nextInt(k.last.length)];
    }

    public static void style(Role gang, Appearance a, long seed) {
        if (!outsider(seed)) face(gang, a, seed);
    }
    /** The same with no outsiders: for people whose name already says who they are. */
    static void face(Role gang, Appearance a, long seed) {
        var r = new SplittableRandom(seed ^ 0xF0CEL);
        Look k = look(gang);
        a.skin = pick(r, k.skin);
        a.hair = pick(r, a.female ? k.womenHair : k.menHair);
        a.hairColor = a.beardColor = pick(r, k.hairColor);
        a.beard = a.female ? 0 : pick(r, k.beards);
        a.eyeColor = r.nextInt(3) == 0 ? 0 : 1;
    }

    /** Everyday clothes with the gang's colour somewhere you can see it from across the street. */
    public static void dress(Role gang, long seed, Map<String, String> on) {
        var r = new SplittableRandom(seed ^ 0xC107L);
        String c = gang == Role.KINFOLK ? "kinfolk_" : "demonios_";
        on.put("top", c + (r.nextInt(2) == 0 ? "hoodie" : "tee"));
        on.put("legs", new String[]{"jeans_black", "jeans_blue", "joggers_grey", "jeans_black"}[r.nextInt(4)]);
        on.put("shoes", r.nextInt(3) == 0 ? "boots_brown" : "sneakers_white");
        if (r.nextInt(5) < 2) on.put("hat", c + "cap");
        if (r.nextInt(4) == 0) on.put("neck", "gold_chain");
        if (r.nextInt(6) == 0) on.put("eyes", "shades");
    }

    /** A gun if they haven't got one: whoever's higher up gets first pick of the good stuff. */
    public static void arm(Rpg g, Npc n, Role gang, int rank) {
        if (dark.item.CityItems.firearm(n.main())) return;
        for (var grid : n.grids()) for (var s : grid.stacks()) if (dark.item.CityItems.firearm(s.def)) return;
        String[] guns = look(gang).guns;
        int i = new SplittableRandom(n.id ^ 0x6117L).nextInt(rank > 0 ? guns.length : 3);
        People.carry(g, n, guns[i], 3);
        if (n.skills.level(rpg.skill.Skill.HEALTH) < 18) for (var s : new rpg.skill.Skill[]{rpg.skill.Skill.ATTACK, rpg.skill.Skill.STRENGTH, rpg.skill.Skill.DEFENSE, rpg.skill.Skill.HEALTH}) n.skills.setLevel(s, 18 + rank * 3);
    }
}
