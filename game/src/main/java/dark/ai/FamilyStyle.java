package dark.ai;

import java.util.SplittableRandom;
import rpg.actor.Appearance;

/** Art direction for new Family characters. Never re-roll a recruit's existing identity. */
public final class FamilyStyle {
    private FamilyStyle() {}
    private static final String[] MEN = "Salvatore Antonio Giuseppe Marco Paolo Vincenzo Enzo Gaetano Carlo Luca Domenico Matteo Rosario Franco Angelo Vito Carmelo Rocco Pietro Giovanni".split(" ");
    private static final String[] WOMEN = "Giulia Francesca Lucia Chiara Rosa Angela Carmela Alessia Bianca Antonella Giovanna Elena Giuseppina Sofia Valentina Adriana Maria Isabella Concetta Rosalia".split(" ");
    private static final String[] LAST = "Greco Romano Costa Vitale Ferraro Messina Rizzo Marino Lombardo Mancuso Fiore Caruso Santoro Moretti Russo Giordano Conti Catalano Esposito Bellini Gallo LoPiccolo Amato Barone".split(" ");
    private static final int[] SKIN = {1,2,2,3,3,4};
    private static final int[] SHORT = {1,2,2,4,6,13};
    private static final int[] LONG = {2,6,9,10,10,14};
    private static final int[] COLOR = {0,0,1,1,2,4};

    public static String name(long seed, boolean female) {
        var rand = new SplittableRandom(seed ^ 0xFA17L);
        var first = female ? WOMEN : MEN;
        return first[rand.nextInt(first.length)]+" "+LAST[rand.nextInt(LAST.length)];
    }

    public static void style(Appearance a,long seed) {
        var rand = new SplittableRandom(seed ^ 0xC1AB);
        var cuts = a.female ? LONG : SHORT;
        a.skin = SKIN[rand.nextInt(SKIN.length)];
        a.hair = cuts[rand.nextInt(cuts.length)];
        a.hairColor = a.beardColor = COLOR[rand.nextInt(COLOR.length)];
    }
}
