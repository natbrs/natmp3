package org.natmp3.controller.storage;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/**
 * Journal of conversions in flight. A marker is written BEFORE yt-dlp starts and removed when the
 * conversion ends. Markers still present at startup belong to runs that were interrupted (crash,
 * forced close, power loss): their leftovers are deleted then.
 */
public final class RunJournal {

    private static final Path DIR = Paths.get(System.getProperty("user.home"), ".natmp3", "runs");

    /**
     * Registers a run before yt-dlp starts.
     *
     * @param token     - The run token (digits only)
     * @param outputDir - The folder the run writes to
     * @param stem      - File stem used by retries (they do not carry the token), or null
     */
    public void begin(String token, String outputDir, String stem) {
        if (!validToken(token) || outputDir == null || outputDir.isBlank()) return;
        Properties p = new Properties();
        p.setProperty("outputDir", outputDir);
        if (stem != null && !stem.isBlank()) p.setProperty("stem", stem);
        ProcessHandle me = ProcessHandle.current();
        p.setProperty("ownerPid", String.valueOf(me.pid()));
        p.setProperty("ownerStart", String.valueOf(startMillis(me)));
        write(token, p);
    }

    /**
     * Remembers the yt-dlp process of the run so an orphan can be killed after a crash.
     *
     * @param token   - The run token
     * @param process - The yt-dlp process
     */
    public void attachProcess(String token, Process process) {
        if (!validToken(token) || process == null) return;
        Properties p = read(marker(token));
        if (p == null) return;
        p.setProperty("pid", String.valueOf(process.pid()));
        p.setProperty("pidStart", String.valueOf(startMillis(process.toHandle())));
        write(token, p);
    }

    /**
     * Removes the marker: the run ended (success, failure or cancel).
     *
     * @param token - The run token
     */
    public void end(String token) {
        if (!validToken(token)) return;
        try {
            Files.deleteIfExists(marker(token));
        } catch (IOException ignored) {
        }
    }

    /**
     * Cleans what previous sessions left behind. Call it once at startup, BEFORE loading history.
     *
     * @return How many interrupted runs were cleaned
     */
    public int sweepOrphans() {
        if (!Files.isDirectory(DIR)) return 0;
        int cleaned = 0;
        try (DirectoryStream<Path> markers = Files.newDirectoryStream(DIR, "*.run")) {
            for (Path marker : markers) {
                try {
                    String name = marker.getFileName().toString();
                    String token = name.substring(0, name.length() - ".run".length());
                    Properties p = read(marker);
                    if (p == null) {
                        Files.deleteIfExists(marker);
                        continue;
                    }
                    if (isOwnerAlive(p)) continue; // another instance is still running this conversion
                    killOrphan(p);
                    if (deleteRunFiles(p.getProperty("outputDir"), token, p.getProperty("stem"))) {
                        Files.deleteIfExists(marker);
                        cleaned++;
                    }
                } catch (Exception e) {
                    System.err.println("[RunJournal] Could not clean " + marker + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.err.println("[RunJournal] Sweep failed: " + e.getMessage());
        }
        return cleaned;
    }

    /**
     * Deletes every file produced by a run: names containing "_{token}." plus, for retries, names
     * starting with the stem. Retries a few times because files may still be locked.
     *
     * @return true when nothing of the run remains
     */
    public static boolean deleteRunFiles(String dir, String token, String stem) {
        if (dir == null || dir.isBlank()) return true;
        boolean hasToken = token != null && !token.isBlank();
        boolean hasStem = stem != null && !stem.isBlank();
        if (!hasToken && !hasStem) return true; // nothing identifies the run - never guess

        File folder = new File(dir);
        for (int attempt = 0; attempt < 5; attempt++) {
            File[] files = folder.listFiles();
            if (files == null) return true;
            boolean remaining = false;
            for (File f : files) {
                if (!f.isFile() || !belongsToRun(f.getName(), token, stem)) continue;
                if (!f.delete() && f.exists()) remaining = true;
            }
            if (!remaining) return true;
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    /**
     * Determines if a given file name belongs to a specific run based on the token and stem.
     * 
     * @param fileName - The name of the file to check
     * @param token - The run token to match against
     * @param stem - The stem of the file to match against for retries
     * @return True if the file belongs to the run identified by the token or stem, false otherwise
     */
    private static boolean belongsToRun(String fileName, String token, String stem) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (token != null && !token.isBlank() && lower.contains("_" + token + ".")) return true;
        return stem != null && !stem.isBlank() && lower.startsWith(stem.toLowerCase(Locale.ROOT) + ".");
    }

    /**
     * Attempts to kill an orphaned process based on the provided properties.
     * 
     * @param p - The properties containing the PID and start time of the process to kill
     */
    private static void killOrphan(Properties p) {
        long pid = parseLong(p.getProperty("pid"));
        long start = parseLong(p.getProperty("pidStart"));
        if (pid <= 0 || start <= 0) return;
        ProcessHandle.of(pid).ifPresent(handle -> {
            if (!sameProcess(handle, start)) return; // the PID now belongs to an unrelated program
            handle.descendants().forEach(ProcessHandle::destroyForcibly);
            handle.destroyForcibly();
            try {
                handle.onExit().get(5, TimeUnit.SECONDS);
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * Checks if the owner process specified in the properties is still alive.
     * 
     * @param p - The properties containing the owner PID and start time
     * @return True if the owner process is alive, false otherwise
     */
    private static boolean isOwnerAlive(Properties p) {
        long pid = parseLong(p.getProperty("ownerPid"));
        long start = parseLong(p.getProperty("ownerStart"));
        if (pid <= 0) return false;
        return ProcessHandle.of(pid).map(h -> start <= 0 || sameProcess(h, start)).orElse(false);
    }

    /**
     * Determines if the given process handle corresponds to the expected start time.
     * 
     * @param handle - The process handle to check
     * @param expectedStart - The expected start time of the process in milliseconds
     * @return True if the process start time matches the expected start time, false otherwise
     */
    private static boolean sameProcess(ProcessHandle handle, long expectedStart) {
        long actual = startMillis(handle);
        return actual > 0 && Math.abs(actual - expectedStart) < 2000;
    }

    /**
     * Retrieves the start time of the given process handle in milliseconds.
     * 
     * @param handle - The process handle to check
     * @return The start time in milliseconds, or -1 if unavailable
     */
    private static long startMillis(ProcessHandle handle) {
        return handle.info().startInstant().map(Instant::toEpochMilli).orElse(-1L);
    }

    /**
     * Validates if the given token is in the expected format.
     * 
     * @param token - The token to validate
     * @return True if the token is valid, false otherwise
     */
    private static boolean validToken(String token) {
        return token != null && token.matches("\\d{6,}");
    }

    /**
     * Constructs the path to the marker file for the given token.
     * 
     * @param token - The token associated with the marker
     * @return The path to the marker file
     */
    private static Path marker(String token) {
        return DIR.resolve(token + ".run");
    }


    /**
     * Parses the given string as a long value.
     * 
     * @param value - The string to parse
     * @return The parsed long value, or -1 if parsing fails
     */
    private static long parseLong(String value) {
        try {
            return value == null ? -1 : Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Reads the properties from the given marker file.
     * 
     * @param marker - The path to the marker file
     * @return The properties if successfully read and containing "outputDir", null otherwise
     */
    private static Properties read(Path marker) {
        try {
            Properties p = new Properties();
            p.load(new StringReader(Files.readString(marker, StandardCharsets.UTF_8)));
            return p.getProperty("outputDir") == null ? null : p;
        } catch (Exception e) {
            return null;
        }
    }
    /**
     * Writes the given properties to the marker file associated with the token.
     * 
     * @param token - The token associated with the marker
     * @param p - The properties to write
     */
    private static void write(String token, Properties p) {
        try {
            Files.createDirectories(DIR);
            StringWriter out = new StringWriter();
            p.store(out, null);
            // SYNC - the marker must reach the disk before yt-dlp starts, or a power loss would lose it
            Files.writeString(marker(token), out.toString(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE, StandardOpenOption.SYNC);
        } catch (IOException e) {
            System.err.println("[RunJournal] Could not write marker: " + e.getMessage());
        }
    }
}