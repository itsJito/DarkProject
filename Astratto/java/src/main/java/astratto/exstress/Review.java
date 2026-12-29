package astratto.exstress;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * EXSTRESS, the other half: go through a film without playing the game again.
 * <pre>Review FILE                         the takes, their marks, and whatever looks broken
 * Review FILE TAKE FROM TO [EVERY]    film strips of those seconds, nine to a page (TAKE by number or part of its name)</pre>
 */
public final class Review {
    private record Shot(int moved, double t, boolean blank, float framed, String why, String note, List<Recorder.Fact> facts, long at, int len) {}
    private record Take(String name, List<Shot> shots) {}

    public static void main(String[] a) throws IOException {
        ImageIO.setUseCache(false);   // David: it was writin' a temp file for every damn picture, more than half the wait
        if (!new File(a[0]).isFile()) { System.out.println("no film yet: " + a[0]); System.exit(2); }
        File f = new File(a[0]); List<Take> all = new ArrayList<>();
        try (var in = new RandomAccessFile(f, "r")) {
            while (in.getFilePointer() < in.length()) all.add(read(in));
            if (a.length < 4) { for (Take k : all) { steady(k); int n = 0; for (Shot s : k.shots) if (s.len > 0) n++; film += n * step(k) / 3; } for (int i = 0; i < all.size(); i++) report(in, i, all.get(i)); worst(in, f);
                if (all.isEmpty()) { System.out.println("REJECTED empty film"); System.exit(4); }
                if (REJECTED.isEmpty()) return; System.out.println("REJECTED " + REJECTED.size() + " of " + all.size() + ": " + String.join(", ", REJECTED)); System.exit(4); }
            Take k = null; for (int i = 0; i < all.size(); i++) if (a[1].equals("" + i) || k == null && all.get(i).name.toLowerCase().contains(a[1].toLowerCase())) k = all.get(i);
            if (k == null) { System.out.println("no take called " + a[1]); System.exit(2); }
            sheets(in, k, f, Double.parseDouble(a[2]), Double.parseDouble(a[3]), a.length > 4 ? Integer.parseInt(a[4]) : 1);
        }
    }
    private static Take read(RandomAccessFile f) throws IOException {
        var in = new DataInputStream(new BufferedInputStream(new InputStream() {   // the headers are thousands of tiny reads
            @Override public int read() throws IOException { return f.read(); }
            @Override public int read(byte[] b, int o, int n) throws IOException { return f.read(b, o, n); }
        }, 1 << 16) { @Override public int available() { return count - pos; } });
        int kind = in.readInt(); if (kind > Recorder.MAGIC || kind < Recorder.MAGIC - 2) throw new IOException("not an EXSTRESS film");
        String name = in.readUTF(); int n = in.readInt(); var raw = new ArrayList<Shot>(); long at = 0; double t0 = 0;
        for (int i = 0; i < n; i++) {
            int moved = kind == Recorder.MAGIC ? in.readShort() : -1; double t = in.readDouble(); if (i == 0) t0 = t; int len = in.readInt(); boolean blank = in.readBoolean(); float framed = kind > Recorder.MAGIC - 2 ? in.readFloat() : -1; String why = kind > Recorder.MAGIC - 2 ? in.readUTF() : ""; String note = in.readUTF(); int k = in.readShort(); var facts = new ArrayList<Recorder.Fact>(k);
            for (int j = 0; j < k; j++) facts.add(new Recorder.Fact(in.readUTF(), in.readUTF(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat()));
            raw.add(new Shot(moved, t - t0, blank, framed, why, note, facts, at, len)); at += len;
        }
        long base = f.getFilePointer() - in.available(); f.seek(base + at); var s = new ArrayList<Shot>(n); for (Shot q : raw) s.add(new Shot(q.moved, q.t, q.blank, q.framed, q.why, q.note, q.facts, base + q.at, q.len)); return new Take(name, s);
    }
    private static BufferedImage picture(RandomAccessFile f, Shot s) throws IOException { byte[] b = new byte[s.len]; f.seek(s.at); f.readFully(b); return ImageIO.read(new ByteArrayInputStream(b)); }

    /** How much of it is burnt-out white, on every sixth pixel. */
    private static float white(BufferedImage im) {
        if (im == null) return 0; int n = 0, w = 0;
        for (int y = 0; y < im.getHeight(); y += 6) for (int x = 0; x < im.getWidth(); x += 6) { int c = im.getRGB(x, y); n++; if (Math.min(c >> 16 & 255, Math.min(c >> 8 & 255, c & 255)) > 222) w++; }
        return w / (float) n;
    }

    // A ridge in the rain can have very little fine detail. Look for broad
    // tonal differences too, without letting a few bright raindrops vote.
    static boolean hasTonalRange(BufferedImage image) {
        if (image == null) return false;
        int[] histogram = new int[256];
        int count = 0;
        for (int y = image.getHeight() / 2; y < image.getHeight(); y += 4)
            for (int x = 0; x < image.getWidth(); x += 4) {
                int c = image.getRGB(x, y);
                histogram[((c >> 16 & 255) + 2 * (c >> 8 & 255) + (c & 255)) / 4]++;
                count++;
            }
        int lo = 0, hi = 255, trim = count / 10;
        for (int n = trim; histogram[lo] <= n; lo++) n -= histogram[lo];
        for (int n = trim; histogram[hi] <= n; hi--) n -= histogram[hi];
        return hi - lo >= 6;
    }

    // A camera can have a perfect sightline into a wall of fog. Judge the
    // rendered picture separately so a great angle cannot hide a whiteout.
    /** @param grade the old one, out of 5. It's only here so the new one can never be kinder. */
    record Exposure(int range, float clipped, float grade) {}
    static Exposure exposure(BufferedImage image) {
        int[] bins = new int[256];
        int n=0, clipped=0;
        for (int y=0;y<image.getHeight();y+=4) for (int x=0;x<image.getWidth();x+=4) {
            int c=image.getRGB(x,y);
            int l=((c>>16&255)+2*(c>>8&255)+(c&255))/4;
            bins[l]++;
            if (l<=3 || l>=252) clipped++;
            n++;
        }
        int lo=0,hi=255;
        for (int k=n/10;bins[lo]<=k;lo++) k-=bins[lo];
        for (int k=n/10;bins[hi]<=k;hi--) k-=bins[hi];
        float lost=clipped/(float)n;
        return new Exposure(hi-lo,lost,5*Math.min(Math.min(1,(hi-lo)/40f),Math.clamp((1-lost)/.95f,0,1)));
    }

    // David: long films open one in four, plus anything ugly, marked or sudden. Counts the whole film: eleven short takes is a long film too.
    private static final int LONG = 200;
    private static int film;
    private static boolean[] worthALook(Take k) {
        int n = k.shots.size(); boolean[] on = new boolean[n];
        for (int i = 0; i < n; i++) { Shot s = k.shots.get(i), p = k.shots.get(Math.max(0, i - 1)); on[i] = film <= LONG || i % 4 == 0 || i == n - 1 || s.blank || !s.note.isEmpty() || s.framed >= 0 && s.framed < .6f && i % 2 == 0 || s.moved > 700 && s.moved > p.moved * 2; }
        return on;
    }
    /** What one look at a picture gives you. Open it once, ask it everything, throw it out. */
    private record Seen(Exposure light, float white, boolean tones, Map<String, Float> marks) {}
    private static boolean scene(Shot s) { for (var f : s.facts) if (f.who().equals("@seen")) return !f.doing().isEmpty(); return false; }
    private static Map<String, Float> marks(BufferedImage im, Exposure light, Shot s) { var m = Looks.at(im).marks(light.range, light.clipped); if (scene(s)) m.put("soft", Looks.focus(im)); return m; }
    private static Seen[] lookAt(RandomAccessFile f, Take k) throws IOException {
        boolean[] on = worthALook(k);
        if (Boolean.getBoolean("exstress.allFrames")) Arrays.fill(on,true);
        var out = new Seen[on.length];
        for (int i = 0; i < on.length; i++) { Shot s = k.shots.get(i); if (!on[i] || s.len <= 0) continue; var im = picture(f, s); if (im == null) throw new IOException("Unreadable frame in "+k.name+" at "+s.t+" s");
            var light = exposure(im);
            out[i] = new Seen(light, white(im), s.blank && hasTonalRange(im), marks(im, light, s));
        }
        return out;
    }
    private record Ugly(float grade, String take, int no, Shot shot, String why) {}
    private static final List<Ugly> UGLY = new ArrayList<>();
    /** The nine worst moments of the whole film on one page, so nobody has to type seconds to see what's wrong. */
    private static void worst(RandomAccessFile in, File film) throws IOException {
        File home = film.getAbsoluteFile().getParentFile(); if (!home.getName().equals("reels")) return;
        UGLY.sort(Comparator.comparingDouble(Ugly::grade)); var pick = new ArrayList<Ugly>();
        for (Ugly u : UGLY) if (u.grade < 7 && pick.size() < 9 && pick.stream().noneMatch(p -> p.no == u.no && Math.abs(p.shot.t - u.shot.t) < 1.5)) pick.add(u);
        if (pick.isEmpty()) { System.out.println("no ugly moments to lay out"); return; }
        int w = 620, h = w * Recorder.H / Recorder.W; var im = new BufferedImage(w * 3, (h + 16) * ((pick.size() + 2) / 3), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); g.setFont(new Font("SansSerif", Font.PLAIN, 11)); g.setColor(Color.WHITE);
        for (int j = 0; j < pick.size(); j++) { Ugly u = pick.get(j); int x = j % 3 * w, y = j / 3 * (h + 16); g.drawImage(picture(in, u.shot), x, y + 16, w, h, null); g.drawString(String.format(Locale.ROOT, "%.1f/10  take %d %s  %.2f s  %s", u.grade, u.no, u.take, u.shot.t, u.why), x + 4, y + 12); }
        g.dispose(); File dir = new File(home.getParentFile(), "watch"); dir.mkdirs(); File o = new File(dir, film.getName().replace(".reel", "") + "-worst.png"); ImageIO.write(im, "png", o); System.out.println("the worst " + pick.size() + ": " + o);
    }

    /** The pictures of one take: the average, how bad the worst tenth is, and what's usually wrong. */
    private record Pictures(float mean, float worstTenth, String moan, float worstSecond, float bad) {}
    private static Pictures reviewPictures(Seen[] seen, int no, Take take) {
        var when = new ArrayList<Double>(); int bad = 0; var all = new ArrayList<Float>(); var lost = new TreeMap<String, Float>(); float best = -1, worst = 11; double at = 0, lowAt = 0; int i = -1;
        for (Shot s : take.shots) {
            if (seen[++i] == null) continue; Seen q = seen[i];
            float old = s.framed < 0 ? q.light.grade : Math.min(q.light.grade, 5 * s.framed); if (s.blank) old = Math.min(old, 2.5f);   // sky over a black floor has plenty of contrast and nothing to look at
            float grade = Math.min(Looks.grade(q.marks, s.framed), 2 * old);
            String why = s.why; Recorder.Fact who = s.facts.stream().filter(e -> e.who().equals("@seen")).findFirst().orElse(null);
            if (who != null && who.doing().equals("card")) continue;   // words on black
            if (who != null && who.x() < 1) { grade = Math.min(grade, 4.5f); lost.merge("nobody in it", 1f, Float::sum); why += (why.isEmpty() ? "" : ", ") + "nobody in it"; }
            else if (who != null && who.z() >= 3 && who.x() < who.z() * .6f) { float hid = 1 - who.x() / who.z(); grade *= 1 - .5f * hid; lost.merge("people hidden behind each other", hid, Float::sum); why += (why.isEmpty() ? "" : ", ") + "people hidden behind each other"; } for (var m : q.marks.entrySet()) if (m.getValue() < .9f) { lost.merge(m.getKey(), 1 - m.getValue(), Float::sum); if (m.getValue() < .6f) why += (why.isEmpty() ? "" : ", ") + m.getKey(); }
            UGLY.add(new Ugly(grade, take.name, no, s, why.isEmpty() && s.framed < 0 ? "nobody graded the camera" : why)); all.add(grade); when.add(s.t); if (grade < PASS) bad++;
            if (grade > best) { best = grade; at = s.t; } if (grade < worst) { worst = grade; lowAt = s.t; }
        }
        if (all.isEmpty()) return null; int n = all.size(); var up = all.stream().sorted().toList(); float mean = 0, tenth = 0; for (float g : all) mean += g / n; int k = Math.max(1, n / 10); for (int j = 0; j < k; j++) tenth += up.get(j) / k;
        String moan = lost.entrySet().stream().filter(e -> e.getValue() / n > .04f).sorted(Map.Entry.<String, Float>comparingByValue().reversed()).limit(3).map(Map.Entry::getKey).collect(java.util.stream.Collectors.joining(", "));
        System.out.printf(Locale.ROOT, "   pictures %.1f/10 over %d | best %.1f at %.1f s | worst %.1f at %.1f s | worst tenth %.1f%s%n", mean, n, best, at, worst, lowAt, tenth, moan.isEmpty() ? "" : " | " + moan);
        float second = mean; for (int a = 0, b = 0; b < n; b++) { while (when.get(b) - when.get(a) > 1) a++; if (when.get(b) - when.get(a) < .7) continue; float sum = 0; for (int j = a; j <= b; j++) sum += all.get(j); second = Math.min(second, sum / (b - a + 1)); }
        return new Pictures(mean, tenth, moan, second, (float) bad / n);
    }

    /**
     * Framing, the middle one of the half second round it. Simon: 9.0, 4.2, 3.7, 8.9 for four pictures you couldn't tell
     * apart. Hoodie: somebody's elbow crossed the lens for two of them. One blink isn't a bad shot, half a second is.
     */
    private static void steady(Take k) {
        int n = k.shots.size(); float[] was = new float[n]; for (int i = 0; i < n; i++) was[i] = k.shots.get(i).framed;
        for (int i = 0; i < n; i++) {
            if (was[i] < 0) continue; Shot s = k.shots.get(i); var near = new ArrayList<Integer>();
            for (int j = i; j >= 0 && s.t - k.shots.get(j).t <= .26; j--) if (was[j] >= 0) near.add(j);
            for (int j = i + 1; j < n && k.shots.get(j).t - s.t <= .26; j++) if (was[j] >= 0) near.add(j);
            near.sort(Comparator.comparingDouble(j -> was[j])); float mid = Math.min(was[near.get((near.size() - 1) / 2)], was[i] + .1f);   // a point at most, or old films get better on their own
            if (mid != s.framed) k.shots.set(i, new Shot(s.moved, s.t, s.blank, mid, s.why, s.note, s.facts, s.at, s.len));
        }
    }
    /** One picture in how many frames: off the clock in the film, so the old ones still read right. */
    static int step(Take k) {
        double d = 1; for (int i = 1; i < k.shots.size(); i++) { double q = k.shots.get(i).t - k.shots.get(i - 1).t; if (q > .004) d = Math.min(d, q); }
        return Math.abs(d - 1 / 30.0) < .009 ? 2 : 3;
    }

    private static void report(RandomAccessFile f, int no, Take k) throws IOException {
        long kept = k.shots.stream().filter(s -> s.len > 0).count(); double end = k.shots.getLast().t;
        System.out.printf("%d %s: %.1f s, %d pictures, filmed at %d a second%n", no, k.name, end, kept, 60 / step(k));
        for (Shot s : k.shots) if (!s.note.isEmpty()) System.out.printf("   mark %6.1f  %s%n", s.t, s.note);
        // claims to be moving, isn't: the legs are running and the body's nailed down
        int step = step(k); double leap = 36.0 / step;   // 60 cm between two pictures, whatever the rate
        var since = new LinkedHashMap<String, double[]>(); var slid = new LinkedHashMap<String, double[]>(); var told = new TreeMap<Double, String>();
        for (Shot s : k.shots) for (var q : s.facts) {
            if (q.covered() > leap) told.put(s.t + told.size() * 1e-6, q.who() + " jumped " + String.format("%.1f m", q.covered() * step / 60) + " (" + q.doing() + ")");
            // the other way about: standing there, sliding along like he's on a tea tray
            if (q.covered() > q.claimed() + 2 && q.covered() <= leap) { double[] d = slid.computeIfAbsent(q.who(), z -> new double[]{s.t, s.t, 0}); if (s.t - d[1] > .3) { d[0] = s.t; d[2] = 0; } d[1] = s.t; if (d[1] - d[0] > .14 && d[2] == 0) { d[2] = 1; told.put(d[0] + told.size() * 1e-6, q.who() + " slides along without walking (" + q.doing() + ")"); } }
            if (q.claimed() > .6f && q.covered() >= 0 && q.covered() < .15f) { double[] d = since.computeIfAbsent(q.who(), z -> new double[]{s.t, s.t, 0}); if (s.t - d[1] > .3) { d[0] = s.t; d[2] = 0; } d[1] = s.t; if (d[1] - d[0] > 1 && d[2] == 0) { d[2] = 1; told.put(d[0] + told.size() * 1e-6, q.who() + " walks and gets nowhere (" + q.doing() + ")"); } }
        }
        // nothing moving: the recorder counted how much of the picture changed, a sixteenth of a shade doesn't count
        double still = -1;
        for (Shot s : k.shots) { if (s.moved < 0) continue; if (s.moved == 0) { if (still < 0) still = s.t; } else { if (still >= 0 && s.t - still > 2) told.put(still + told.size() * 1e-6, String.format("nothing moves for %.1f s", s.t - still)); still = -1; } }
        // the picture can be moving and the scene still dead: rain, traffic, a camera on the drift. So the people in it get asked too. Five seconds of nothing and it's a photo
        double idle = -1; int asked = 0; double doing = 0;
        for (Shot s : k.shots) {
            Recorder.Fact q = null; for (var x : s.facts) if (x.who().equals("@acting")) q = x; boolean dead = q != null && q.claimed() < IDLE; if (q != null) { asked++; doing += q.claimed(); }
            if (dead && idle < 0) idle = s.t; if (idle >= 0 && (!dead || s == k.shots.getLast())) { if (s.t - idle > 5) told.put(idle + told.size() * 1e-6, String.format(Locale.ROOT, "nobody does anything for %.1f s", s.t - idle)); idle = -1; }
        }
        if (asked > 0) System.out.printf(Locale.ROOT, "   acting: hands, heads and feet at %.2f m/s on average%n", doing / asked);
        double from = -1, mean = 0; int rated = 0; String why = "";
        for (Shot s : k.shots) { if (s.framed >= 0) { mean += s.framed; rated++; } boolean bad = s.framed >= 0 && s.framed < .5f; if (bad && from < 0) { from = s.t; why = s.why; } if (from >= 0 && (!bad || s == k.shots.getLast())) { if (s.t - from > .4) told.put(from + told.size() * 1e-6, String.format("badly framed for %.1f s: %s", s.t - from, why)); from = -1; } }
        Seen[] seen = lookAt(f, k); Pictures look = reviewPictures(seen, no, k);
        if (rated > 0) System.out.printf("   framing %.1f/10 on average (%.1f and up is good)%n", 10 * mean / rated, 10 * astratto.cam.AstrattoCam.GOOD);
        // geometry gone to pieces draws as big burnt-out shapes. Films that were fine never got past 1.6% of the picture, exploded ones sat at 3 to 12
        double burnt = -1, worst = 0, lastBurnt = 0;
        for (int i = 0; i < seen.length; i++) { Shot s = k.shots.get(i); if (seen[i] == null || s.blank) continue; float w = seen[i].white; if (w > .025f) { if (burnt < 0) burnt = s.t; worst = Math.max(worst, w); lastBurnt = s.t; } }
        if (burnt >= 0) told.put(burnt + told.size() * 1e-6, String.format("BURNT OUT: up to %.0f%% of the picture is pure white, until %.1f s. Exploded geometry, or a lamp in the lens", worst * 100, lastBurnt));
        for (int i = 0; i < k.shots.size();) {
            Shot first = k.shots.get(i);
            if (!first.blank) { i++; continue; }
            int start = i++;
            while (i < k.shots.size() && k.shots.get(i).blank) i++;
            int run = i - start;
            boolean dim = true;
            for (int j=start;j<i && dim;j++) {
                dim=seen[j]!=null && seen[j].tones;
            }
            told.put(first.t + told.size() * 1e-6, dim ? "LOW DETAIL: inspect silhouette and exposure (" + run + " samples)"
                    : "BLANK: " + run + (run == 1 ? " frame" : " frames"));
        }
        if (still >= 0 && end - still > 2) told.put(still + told.size() * 1e-6, String.format("nothing moves for %.1f s", end - still));
        grade(k, look, told, end, rated);
        int n = 0; for (var e : told.entrySet()) { if (n++ == 40) { System.out.println("   ... and " + (told.size() - 40) + " more"); break; } System.out.printf("   LOOK %6.1f  %s%n", e.getKey(), e.getValue()); }
        if (told.isEmpty()) System.out.println("   nothing obviously broken. Watch it anyway.");
    }

    /**
     * One number a take. Starts from the pictures, leans on the worst tenth, then pays for everything that moves wrong.
     * Hoodie: David, this only ever goes DOWN from double your old one, on purpose. And it can't see bad acting: ten
     * out of ten means the film isn't broken, it doesn't mean the scene's any good. Eyes, people.
     */
    static final float PASS = 5, IDLE = .06f; private static final List<String> REJECTED = new ArrayList<>();
    private static void grade(Take k, Pictures look, Map<Double, String> told, double end, int rated) {
        if (look == null) { System.out.println("   GRADE none, no pictures in it. REJECTED"); REJECTED.add(k.name); return; }
        // Hoodie: people remember the worst part, so it weighs nearly as much as the rest put together
        float base = .55f * look.mean + .45f * look.worstTenth; int slides = 0, jumps = 0, nowhere = 0, cuts = 0, blanks = 0; double still = 0, dead = 0; Shot was = null;
        for (String s : told.values()) { if (s.contains(" slides along")) slides++; else if (s.contains(" jumped ")) jumps++; else if (s.contains("gets nowhere")) nowhere++; else if (s.startsWith("nobody does anything for")) dead += Double.parseDouble(s.replaceAll("[^0-9.]", "")); else if (s.startsWith("nothing moves for")) still += Double.parseDouble(s.replaceAll("[^0-9.]", "")); }
        for (Shot s : k.shots) { if (s.blank) blanks++; if (was != null && s.moved > 700 && s.moved > was.moved * 2 && !scene(s)) cuts++;   // a scene cuts when the script says so
            was = s; }
        double per = 10 / Math.max(10, end); var off = new LinkedHashMap<String, Double>();   // per ten seconds, so a long film isn't punished for being long
        off.put("sliding", Math.min(2, .5 * slides * per)); off.put("teleporting", Math.min(3, 1.0 * jumps * per)); off.put("walking on the spot", Math.min(2, .5 * nowhere * per)); off.put("nothing happening", Math.min(3, 4 * still / Math.max(1, end))); off.put("nobody acting", Math.min(3, 5 * dead / Math.max(1, end))); off.put("cuts too often", Math.min(1.5, .5 * Math.max(0, cuts * per - 3))); off.put("empty pictures", Math.min(3, 6.0 * blanks / k.shots.size()));
        double g = base; var b = new StringBuilder(); for (var e : off.entrySet()) if (e.getValue() >= .05) { g -= e.getValue(); b.append(String.format(Locale.ROOT, ", %s -%.1f", e.getKey(), e.getValue())); }
        if (g > look.worstSecond + 2.5) { g = look.worstSecond + 2.5; b.append(String.format(Locale.ROOT, ", held down by one bad second at %.1f", look.worstSecond)); }
        if (g > 8.5 && !b.isEmpty()) { g = 8.5; b.append(", no 9 with a fault in it"); }
        String no = rejection(g,look.worstSecond,look.bad);
        g = Math.round(10 * Math.max(0, g)) / 10.0;
        if (no != null) { REJECTED.add(k.name); b.append(". REJECTED, ").append(no); }
        System.out.printf(Locale.ROOT, "   GRADE %.1f/10 (pictures %.1f%s)%s%n", g, base, b, rated == 0 ? " nobody graded this camera, so 7 is the most it gets" : "");
    }

    // Judge before rounding. A sustained failure cannot be averaged away by a long take.
    static String rejection(double grade,float worstSecond,float bad) {
        if (!Double.isFinite(grade) || !Float.isFinite(worstSecond) || !Float.isFinite(bad)) return "invalid grade";
        if (grade < PASS) return "under 5 before rounding";
        if (worstSecond < PASS) return String.format(Locale.ROOT,"worst sustained interval %.2f/10",worstSecond);
        return bad > .25f ? Math.round(100 * bad) + "% of the pictures are under 5" : null;
    }

    private static void sheets(RandomAccessFile in, Take k, File f, double from, double to, int every) throws IOException {
        var pick = new ArrayList<Shot>(); int i = 0; for (Shot s : k.shots) if (s.len > 0 && s.t >= from && s.t <= to && i++ % every == 0) pick.add(s);
        int w = 620, h = w * Recorder.H / Recorder.W; File dir = new File(f.getAbsoluteFile().getParentFile().getParentFile(), "watch"); dir.mkdirs(); String base = f.getName().replace(".reel", "") + "-" + k.name.replaceAll("[^A-Za-z0-9]+", "-");
        for (int p = 0; p * 9 < pick.size(); p++) {
            var page = pick.subList(p * 9, Math.min(pick.size(), p * 9 + 9)); var im = new BufferedImage(w * 3, (h + 16) * ((page.size() + 2) / 3), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.setFont(new Font("SansSerif", Font.PLAIN, 11));
            for (int j = 0; j < page.size(); j++) {
                Shot s = page.get(j); int x = j % 3 * w, y = j / 3 * (h + 16); g.drawImage(picture(in, s), x, y + 16, w, h, null);
                var b = new StringBuilder(String.format("%.2f s%s  %s", s.t, s.framed < 0 ? "" : String.format("  framing %.1f/10", 10 * s.framed), s.note)); for (var q : s.facts.subList(0, Math.min(2, s.facts.size()))) b.append(String.format("  | %s: %s %.1f/%.1f", q.who(), q.doing(), q.claimed(), q.covered()));
                g.setClip(x, y, w - 4, 16); g.setColor(s.note.isEmpty() ? Color.WHITE : Color.YELLOW); g.drawString(b.toString(), x + 4, y + 12); g.setClip(null);
            }
            g.dispose(); File o = new File(dir, base + String.format(Locale.ROOT, "-%.0f-%.0fs-", from, to) + (p + 1) + ".png"); ImageIO.write(im, "png", o); System.out.println(o);
        }
        System.out.println(pick.size() + " pictures");
    }
}
