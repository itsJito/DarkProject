package rpg;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;

/**
 * The trail a crash report needs: the last screens opened, tabs and buttons pressed and where the player stood,
 * written to saves/session.log as they happen (each line flushed), so even a crash that takes the whole process down
 * with it (a native fault, a driver reset) leaves a record of what was being done. A session that ends without saying
 * so leaves saves/session.lock behind; the next start turns that session's trail into saves/crash-native-*.txt.
 */
public final class Breadcrumbs {
    private static final int KEEP = 200;
    private static final ArrayDeque<String> trail = new ArrayDeque<>();
    private static FileOutputStream out;
    private static final long started = System.nanoTime();

    private Breadcrumbs() {}

    /** Starts the session's trail; reports a previous session that ended without a clean exit. */
    public static synchronized void open(String version) {
        File dir = new File("saves");
        dir.mkdirs();
        File lock = new File(dir, "session.lock"), log = new File(dir, "session.log");
        if (lock.exists() && log.exists()) {
            try {
                File report = new File(dir, "crash-native-" + System.currentTimeMillis() + ".txt");
                Files.copy(log.toPath(), report.toPath(), StandardCopyOption.REPLACE_EXISTING);
                Files.writeString(report.toPath(), "\nThe session above ended without a clean exit (the process stopped). Its last lines are the last things done."
                        + " Look for hs_err_pid*.log in saves/ for the JVM's own report.\n", StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
            } catch (IOException ignored) { }
        }
        try {
            Files.writeString(lock.toPath(), version + " " + ProcessHandle.current().pid());
            out = new FileOutputStream(log, false);
        } catch (IOException e) { out = null; }
        add("session start " + version + " on " + System.getProperty("os.name") + " java " + System.getProperty("java.version"));
    }

    /** One line of the trail (screen opened, button pressed, key action). */
    public static synchronized void add(String what) {
        String line = String.format("%9.2fs  %s", (System.nanoTime() - started) / 1e9, what);
        trail.addLast(line);
        while (trail.size() > KEEP) trail.removeFirst();
        if (out != null) {
            try { out.write((line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8)); out.flush(); }
            catch (IOException e) { out = null; }
        }
    }

    /** The trail so far, newest last (for a crash report). */
    public static synchronized String recent() { return String.join(System.lineSeparator(), trail); }

    /** The session ended on purpose: no native-crash report next start. */
    public static synchronized void close() {
        add("session end");
        try { if (out != null) out.close(); } catch (IOException ignored) { }
        out = null;
        new File("saves", "session.lock").delete();
    }
}
