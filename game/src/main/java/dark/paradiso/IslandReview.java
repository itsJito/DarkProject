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
    private static final int PACE_MS = PROFILE ? Integer.getInteger("paradiso.paceMs",0) : 0;
    private final Recorder film;
    private final PrintWriter timings;
    private final PrintWriter framing;
    private final int frames;
    private final float[][] values;
    private final float[] lastPasses=new float[NativeRenderer.GPU_PASSES];
    private float lastGpu;
    private int count,cpuCount;
    private AstrattoCam.Shot shot;
    private String view;
    private long markedStrike;

    IslandReview(NativeRenderer renderer,int width,int height,int frames,String pass,Path directory) throws IOException {
        this.frames=frames;
        values=new float[NativeRenderer.GPU_PASSES+2][frames];
        timings=new PrintWriter(Files.newBufferedWriter(directory.resolve("timings.csv")));
        framing=new PrintWriter(Files.newBufferedWriter(directory.resolve("framing.csv")));
        framing.println("camera,grade_out_of_10,criterion,points_out_of_10");
        timings.print("camera,quality,day,hour,weather,region,district,rain,wet,cloud,fog,wind_x,wind_z,visibility,framing_out_of_10,frames,readbacks_during_timing,samples,cpu_median_ms,gpu_median_ms,gpu_p95_ms");
        for (String n:NativeRenderer.GPU_PASS_NAMES) timings.print(","+n+"_median_ms");
        timings.println(",pace_ms,cpu_samples");
        film=new Recorder(renderer,width,height,Path.of("build/reels/PD-"+pass+".reel").toFile(),32);
    }

    void begin(String name,AstrattoCam.Shot selected,Walker p) {
        count=cpuCount=0;
        view=name;
        shot=selected;
        for (var item:shot.wishes().entrySet())
            framing.printf(Locale.ROOT,"%s,%.3f,%s,%.3f%n",view,shot.grade10(),item.getKey(),item.getValue()*10);
        if (framing.checkError()) throw new IllegalStateException("Could not write framing for "+view);
        film.roll(view);
        var s=p.weather.sample(p.x,p.y,p.z,1);
        markedStrike=-1;
        film.mark(String.format(Locale.ROOT,"%s  day %d  %.7f h  E %.1f  N %.1f  H %.1f",s.state(),p.weather.day(),p.hour,p.x,-p.z,p.y));
    }

    void frame(int frame,NativeRenderer.Stats stats,Walker p) {
        // readTimers keeps the last result when the driver is busy. A single
        // slow frame used to win the median just by hanging around long enough.
        boolean fresh=lastGpu!=stats.gpuMs || !Arrays.equals(lastPasses,stats.passGpuMs);
        lastGpu=stats.gpuMs;
        System.arraycopy(stats.passGpuMs,0,lastPasses,0,lastPasses.length);
        boolean warm=frame>=Math.min(24,frames/2);
        if (warm) values[0][cpuCount++]=stats.cpuMs;
        if (fresh && warm && stats.gpuMs>0 && Float.isFinite(stats.gpuMs)) {
            values[1][count]=stats.gpuMs;
            for (int i=0;i<NativeRenderer.GPU_PASSES;i++) values[2+i][count]=stats.passGpuMs[i];
            count++;
        }
        if (PROFILE && frame!=frames-1) {
            if (PACE_MS>0) java.util.concurrent.locks.LockSupport.parkNanos(PACE_MS*1_000_000L);
            return;
        }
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
        int samples=index==0 ? cpuCount : count;
        if (samples==0) return Float.NaN;
        float[] data=values[index];
        Arrays.sort(data,0,samples);
        return data[(int)Math.ceil(fraction*samples)-1];
    }

    void end(Walker p) {
        film.cut();
        var s=p.weather.sample(p.x,p.y,p.z,1);
        timings.printf(Locale.ROOT,"%s,%s,%d,%.5f,%s,%s,%s,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%b,%d,%.4f,%.4f,%.4f",
                view,System.getProperty("paradiso.quality","high"),p.weather.day(),p.hour,s.state(),s.county(),s.district(),
                s.rain(),s.wet(),s.cloud(),s.fog(),s.windX(),s.windZ(),s.visibility(),shot.grade10(),frames,!PROFILE,count,
                percentile(0,.5),percentile(1,.5),percentile(1,.95));
        for (int i=0;i<NativeRenderer.GPU_PASSES;i++) timings.printf(Locale.ROOT,",%.4f",percentile(i+2,.5));
        timings.printf(Locale.ROOT,",%d,%d%n",PACE_MS,cpuCount);
        timings.flush();
        if (timings.checkError()) throw new IllegalStateException("Could not write timings for "+view);
    }

    @Override public void close() {
        film.close();
        framing.close();
        timings.close();
    }
}
