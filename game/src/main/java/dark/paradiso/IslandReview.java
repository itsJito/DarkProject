package dark.paradiso;

import astratto.bridge.NativeRenderer;
import astratto.cam.AstrattoCam;
import astratto.exstress.Recorder;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Captures only. One EXSTRESS take per camera, keeping the original PNG as the
 * lossless reference. GPU timers come back several frames after submission. */
final class IslandReview implements AutoCloseable {
    private static final boolean PROFILE = Boolean.getBoolean("paradiso.profile");
    private final Recorder film;
    private final PrintWriter timings;
    private final int frames;
    private final float[][] values;
    private int count;
    private AstrattoCam.Shot shot;
    private String view;
    private long markedStrike;

    IslandReview(NativeRenderer renderer,int width,int height,int frames,String pass,Path directory) throws IOException {
        this.frames=frames;
        values=new float[NativeRenderer.GPU_PASSES+2][frames];
        timings=new PrintWriter(Files.newBufferedWriter(directory.resolve("timings.csv")));
        timings.print("camera,quality,day,hour,weather,region,district,rain,wet,cloud,fog,wind_x,wind_z,visibility,framing,frames,readbacks_during_timing,samples,cpu_median_ms,gpu_median_ms,gpu_p95_ms");
        for (String n:NativeRenderer.GPU_PASS_NAMES) timings.print(","+n+"_median_ms");
        timings.println();
        film=new Recorder(renderer,width,height,Path.of("build/reels/PD-"+pass+".reel").toFile(),32);
    }

    void begin(String name,AstrattoCam.Shot selected,Walker p) {
        count=0;
        view=name;
        shot=selected;
        film.roll(view);
        var s=p.weather.sample(p.x,p.y,p.z,1);
        markedStrike=-1;
        film.mark(String.format(Locale.ROOT,"%s  day %d  %.7f h  E %.1f  N %.1f  H %.1f",s.state(),p.weather.day(),p.hour,p.x,-p.z,p.y));
    }

    void frame(int frame,NativeRenderer.Stats stats,Walker p) {
        if (frame>=Math.min(24,frames/2) && stats.gpuMs>0 && Float.isFinite(stats.gpuMs)) {
            values[0][count]=stats.cpuMs;
            values[1][count]=stats.gpuMs;
            for (int i=0;i<NativeRenderer.GPU_PASSES;i++) values[2+i][count]=stats.passGpuMs[i];
            count++;
        }
        if (PROFILE && frame!=frames-1) return;
        List<Recorder.Fact> facts=List.of();
        if (film.due()) {
            var s=p.weather.sample(p.x,p.y,p.z,1);
            facts=List.of(new Recorder.Fact(s.county(),s.state(),0,0,p.x,p.z));
            var bolt=p.overlay==0 ? p.weather.strike() : null;
            if (bolt!=null && bolt.pulse()>=.008f && bolt.event()!=markedStrike) {
                markedStrike=bolt.event();
                film.mark(String.format(Locale.ROOT,"Strike %d  E %.1f  N %.1f  H %.1f  %.7f h",
                        bolt.event(),bolt.x(),-bolt.z(),bolt.y(),p.hour));
            }
        }
        film.frame(frame/60.,facts,shot);
    }

    private float percentile(int index,double fraction) {
        if (count==0) return Float.NaN;
        float[] data=values[index];
        Arrays.sort(data,0,count);
        return data[(int)Math.ceil(fraction*count)-1];
    }

    void end(Walker p) {
        film.cut();
        var s=p.weather.sample(p.x,p.y,p.z,1);
        timings.printf(Locale.ROOT,"%s,%s,%d,%.5f,%s,%s,%s,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%b,%d,%.4f,%.4f,%.4f",
                view,System.getProperty("paradiso.quality","high"),p.weather.day(),p.hour,s.state(),s.county(),s.district(),
                s.rain(),s.wet(),s.cloud(),s.fog(),s.windX(),s.windZ(),s.visibility(),shot.score(),frames,!PROFILE,count,
                percentile(0,.5),percentile(1,.5),percentile(1,.95));
        for (int i=0;i<NativeRenderer.GPU_PASSES;i++) timings.printf(Locale.ROOT,",%.4f",percentile(i+2,.5));
        timings.println();
        timings.flush();
        if (timings.checkError()) throw new IllegalStateException("Could not write timings for "+view);
    }

    @Override public void close() {
        film.close();
        timings.close();
    }
}
