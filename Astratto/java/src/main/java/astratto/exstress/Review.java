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
        if (!new File(a[0]).isFile()) { System.out.println("no film yet: " + a[0]); System.exit(2); }
        File f = new File(a[0]); List<Take> all = new ArrayList<>();
        try (var in = new RandomAccessFile(f, "r")) {
            while (in.getFilePointer() < in.length()) all.add(read(in));
            if (a.length < 4) { for (int i = 0; i < all.size(); i++) report(in, i, all.get(i)); return; }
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

    private static void reviewPictures(RandomAccessFile f, Take take) throws IOException {
        float best=-1, worst=6;
        double sum=0, at=0, lowAt=0;
        int count=0;
        Exposure low=null;
        for (Shot s:take.shots) {
            if (s.len<=0) continue;
            BufferedImage image=picture(f,s);
            if (image==null) continue;
            Exposure q=exposure(image);
            float grade=s.framed<0 ? q.grade : Math.min(q.grade,5*s.framed);
            // A featureless sky above a black floor has ample tonal range,
            // but the recorder still found nothing to look at.
            if (s.blank) grade=Math.min(grade,2.5f);
            if (grade>best) { best=grade; at=s.t; }
            if (grade<worst) { worst=grade; lowAt=s.t; low=q; }
            count++;
            sum+=grade;
        }
        if (count>0) System.out.printf(Locale.ROOT,
            "   capture %.2f/5 over %d pictures | best %.2f/5 at %.3fs | worst %.2f/5 at %.3fs (luma P90-P10 %d, clipped %.1f%%)%n",
            sum/count,count,best,at,worst,lowAt,low.range,100*low.clipped);
    }

    private static void report(RandomAccessFile f, int no, Take k) throws IOException {
        long kept = k.shots.stream().filter(s -> s.len > 0).count(); double end = k.shots.getLast().t;
        System.out.printf("%d %s: %.1f s, %d pictures%n", no, k.name, end, kept);
        for (Shot s : k.shots) if (!s.note.isEmpty()) System.out.printf("   mark %6.1f  %s%n", s.t, s.note);
        // claims to be moving, isn't: the legs are running and the body's nailed down
        var since = new LinkedHashMap<String, double[]>(); var slid = new LinkedHashMap<String, double[]>(); var told = new TreeMap<Double, String>();
        for (Shot s : k.shots) for (var q : s.facts) {
            if (q.covered() > 12) told.put(s.t + told.size() * 1e-6, q.who() + " jumped " + String.format("%.1f m", q.covered() * Recorder.STEP / 60) + " (" + q.doing() + ")");
            // the other way about: standing there, sliding along like he's on a tea tray
            if (q.covered() > q.claimed() + 2 && q.covered() <= 12) { double[] d = slid.computeIfAbsent(q.who(), z -> new double[]{s.t, s.t, 0}); if (s.t - d[1] > .3) { d[0] = s.t; d[2] = 0; } d[1] = s.t; if (d[1] - d[0] > .14 && d[2] == 0) { d[2] = 1; told.put(d[0] + told.size() * 1e-6, q.who() + " slides along without walking (" + q.doing() + ")"); } }
            if (q.claimed() > .6f && q.covered() >= 0 && q.covered() < .15f) { double[] d = since.computeIfAbsent(q.who(), z -> new double[]{s.t, s.t, 0}); if (s.t - d[1] > .3) { d[0] = s.t; d[2] = 0; } d[1] = s.t; if (d[1] - d[0] > 1 && d[2] == 0) { d[2] = 1; told.put(d[0] + told.size() * 1e-6, q.who() + " walks and gets nowhere (" + q.doing() + ")"); } }
        }
        // nothing moving: the recorder counted how much of the picture changed, a sixteenth of a shade doesn't count
        double still = -1;
        for (Shot s : k.shots) { if (s.moved < 0) continue; if (s.moved == 0) { if (still < 0) still = s.t; } else { if (still >= 0 && s.t - still > 2) told.put(still + told.size() * 1e-6, String.format("nothing moves for %.1f s", s.t - still)); still = -1; } }
        double from = -1, mean = 0; int rated = 0; String why = "";
        for (Shot s : k.shots) { if (s.framed >= 0) { mean += s.framed; rated++; } boolean bad = s.framed >= 0 && s.framed < .5f; if (bad && from < 0) { from = s.t; why = s.why; } if (from >= 0 && (!bad || s == k.shots.getLast())) { if (s.t - from > .4) told.put(from + told.size() * 1e-6, String.format("badly framed for %.1f s: %s", s.t - from, why)); from = -1; } }
        reviewPictures(f,k);
        if (rated > 0) System.out.printf("   framing %.2f/5 on average (%.2f/5 and up is good)%n", 5*mean / rated, 5*astratto.cam.AstrattoCam.GOOD);
        // geometry gone to pieces draws as big burnt-out shapes. Films that were fine never got past 1.6% of the picture, exploded ones sat at 3 to 12
        double burnt = -1, worst = 0, lastBurnt = 0;
        for (int i = 0; i < k.shots.size(); i += 5) { Shot s = k.shots.get(i); if (s.len <= 0 || s.blank) continue; float w = white(picture(f, s)); if (w > .025f) { if (burnt < 0) burnt = s.t; worst = Math.max(worst, w); lastBurnt = s.t; } }
        if (burnt >= 0) told.put(burnt + told.size() * 1e-6, String.format("BURNT OUT: up to %.0f%% of the picture is pure white, until %.1f s. Exploded geometry, or a lamp in the lens", worst * 100, lastBurnt));
        for (int i = 0; i < k.shots.size();) {
            Shot first = k.shots.get(i);
            if (!first.blank) { i++; continue; }
            int start = i++;
            while (i < k.shots.size() && k.shots.get(i).blank) i++;
            int run = i - start;
            boolean dim = true;
            for (int j=start;j<i && dim;j++) {
                Shot sample=k.shots.get(j);
                dim=sample.len>0 && hasTonalRange(picture(f,sample));
            }
            told.put(first.t + told.size() * 1e-6, dim ? "LOW DETAIL: inspect silhouette and exposure (" + run + " samples)"
                    : "BLANK: " + run + (run == 1 ? " frame" : " frames"));
        }
        if (still >= 0 && end - still > 2) told.put(still + told.size() * 1e-6, String.format("nothing moves for %.1f s", end - still));
        int n = 0; for (var e : told.entrySet()) { if (n++ == 40) { System.out.println("   ... and " + (told.size() - 40) + " more"); break; } System.out.printf("   LOOK %6.1f  %s%n", e.getKey(), e.getValue()); }
        if (told.isEmpty()) System.out.println("   nothing obviously broken. Watch it anyway.");
    }

    private static void sheets(RandomAccessFile in, Take k, File f, double from, double to, int every) throws IOException {
        var pick = new ArrayList<Shot>(); int i = 0; for (Shot s : k.shots) if (s.len > 0 && s.t >= from && s.t <= to && i++ % every == 0) pick.add(s);
        int w = 620, h = w * Recorder.H / Recorder.W; File dir = new File(f.getAbsoluteFile().getParentFile().getParentFile(), "watch"); dir.mkdirs(); String base = f.getName().replace(".reel", "") + "-" + k.name.replaceAll("[^A-Za-z0-9]+", "-");
        for (int p = 0; p * 9 < pick.size(); p++) {
            var page = pick.subList(p * 9, Math.min(pick.size(), p * 9 + 9)); var im = new BufferedImage(w * 3, (h + 16) * ((page.size() + 2) / 3), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.setFont(new Font("SansSerif", Font.PLAIN, 11));
            for (int j = 0; j < page.size(); j++) {
                Shot s = page.get(j); int x = j % 3 * w, y = j / 3 * (h + 16); g.drawImage(picture(in, s), x, y + 16, w, h, null);
                var b = new StringBuilder(String.format("%.2f s%s  %s", s.t, s.framed < 0 ? "" : String.format("  framing %.2f/5", 5*s.framed), s.note)); for (var q : s.facts.subList(0, Math.min(2, s.facts.size()))) b.append(String.format("  | %s: %s %.1f/%.1f", q.who(), q.doing(), q.claimed(), q.covered()));
                g.setClip(x, y, w - 4, 16); g.setColor(s.note.isEmpty() ? Color.WHITE : Color.YELLOW); g.drawString(b.toString(), x + 4, y + 12); g.setClip(null);
            }
            g.dispose(); File o = new File(dir, base + String.format(Locale.ROOT, "-%.0f-%.0fs-", from, to) + (p + 1) + ".png"); ImageIO.write(im, "png", o); System.out.println(o);
        }
        System.out.println(pick.size() + " pictures");
    }
}
