package org.natmp3.controller.services.validation;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.TimeUnit;

import org.natmp3.config.UserDirs;
import org.natmp3.controller.services.conversion.YtDlpService;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

/**
 * QualityService provides utilities for handling video quality selections.
 */
public class QualityService {

    /*
     * Mapping of quality labels to their respective heights
     */
    private static final Map<String, Integer> QUALITY_TO_HEIGHT = Map.of(
            "2160p", 2160, "1440p", 1440, "1080p", 1080,
            "720p", 720, "480p", 480, "360p", 360, "144p", 144);

    private static final int[] QUALITY_TIERS = { 144, 240, 360, 480, 720, 1080, 1440, 2160, 4320 };
    private static final long PROBE_TIMEOUT_SECONDS = 90L;

    /**
     * Probes the resolution of a video file using ffprobe.
     *
     * @param ffprobe - Path to the ffprobe binary
     * @param file    - Path to the video file
     * @return The minimum of width and height if available, otherwise null
     */
    public static Integer probeFileResolution(String ffprobe, String file) {
        if (ffprobe == null || file == null) {
            return null;
        }
        Process process = null;
        try {
            process = new ProcessBuilder(ffprobe, "-v", "error", "-select_streams", "v:0",
                    "-show_entries", "stream=width,height", "-of", "json", file).start();
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.exitValue() != 0) {
                System.err.println("[QualityService] ffprobe failed: "
                        + new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8));
                return null;
            }
            JSONArray streams = new JSONObject(output).optJSONArray("streams");
            JSONObject stream = streams == null ? null : streams.optJSONObject(0);
            int width = stream == null ? 0 : stream.optInt("width", 0);
            int height = stream == null ? 0 : stream.optInt("height", 0);
            return width > 0 && height > 0 ? Math.min(width, height) : null;
        } catch (IOException | JSONException e) {
            System.err.println("[QualityService] Could not inspect output: " + e.getMessage());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) {
                process.destroyForcibly();
            }
            return null;
        }
    }

    /**
     * Renames the video output file and its associated sidecar files based on the
     * requested and actual quality.
     *
     * @param file      - Path to the original video file
     * @param requested - The requested quality label
     * @param format    - The video format
     * @param actual    - The actual quality label
     * @return The path to the renamed video file
     * @throws IOException If renaming fails or target files already exist
     */
    public static String renameVideoOutput(String file, String requested, String format, String actual)
            throws IOException {
        if (file == null || format == null) {
            return file;
        }
        Path source = Path.of(file);
        String name = source.getFileName().toString();
        String oldLabel = requested == null || requested.isBlank()
                ? "Best"
                : requested.replaceAll("[^a-zA-Z0-9]", "_");
        Pattern pattern = Pattern.compile("^(.*)_" + Pattern.quote(oldLabel) + "_.+_"
                + Pattern.quote(format) + "_\\d+\\.[^.]+$", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(name);
        if (!matcher.matches() || oldLabel.equals(actual)) {
            return file;
        }
        int start = matcher.end(1) + 1;
        String newName = name.substring(0, start) + actual + name.substring(start + oldLabel.length());
        Path target = source.resolveSibling(newName);
        String oldStem = name.substring(0, name.lastIndexOf('.'));
        String newStem = newName.substring(0, newName.lastIndexOf('.'));
        String[] extensions = { ".info.json", ".jpg", ".jpeg", ".webp", ".image" };
        if (Files.exists(target)) {
            throw new IOException("Target already exists: " + target);
        }
        for (String extension : extensions) {
            if (Files.exists(source.resolveSibling(oldStem + extension))
                    && Files.exists(source.resolveSibling(newStem + extension))) {
                throw new IOException("Sidecar target already exists: " + newStem + extension);
            }
        }
        Files.move(source, target);
        for (String extension : extensions) {
            Path sidecar = source.resolveSibling(oldStem + extension);
            if (Files.exists(sidecar)) {
                try {
                    Files.move(sidecar, source.resolveSibling(newStem + extension));
                } catch (IOException e) {
                    System.err.println("[QualityService] Could not rename sidecar " + sidecar + ": " + e.getMessage());
                }
            }
        }
        return target.toString();
    }

    /**
     * Returns the smallest quality tier that is greater than or equal to the given
     * height.
     * 
     * @param height - Video height in pixels
     * @return Smallest quality tier greater than or equal to the given height
     */
    public static int tierForHeight(int height) {
        for (int tier : QUALITY_TIERS) {
            if (height <= tier) {
                return tier;
            }
        }
        return QUALITY_TIERS[QUALITY_TIERS.length - 1];
    }

    /**
     * Converts stream heights into distinct quality tiers, highest first.
     * 
     * @param heights - Stream heights in pixels
     * @return Distinct quality tiers, highest first
     */
    public static List<Integer> toTiers(List<Integer> heights) {
        Set<Integer> tiers = new HashSet<>();
        if (heights != null) {
            for (int h : heights) {
                tiers.add(tierForHeight(h));
            }
        }
        List<Integer> out = new ArrayList<>(tiers);
        out.sort(Comparator.reverseOrder());
        return out;
    }

    /**
     * Converts a quality label to its corresponding height in pixels.
     * 
     * @param q Quality label (e.g., "1080p", "720p")
     * @return Height in pixels or null if not recognized
     */
    public static Integer targetHeightFromQuality(String q) {
        if (q == null || q.trim().toLowerCase().startsWith("best"))
            return null;
        Matcher m = Pattern.compile("(\\d{3,4})\\s*p").matcher(q.toLowerCase());
        if (m.find())
            return Integer.parseInt(m.group(1));
        return QUALITY_TO_HEIGHT.getOrDefault(q.toLowerCase(), null);
    }

    /**
     * Probes available video heights for a given URL using yt-dlp.
     * 
     * @param url - Video URL
     * @return List of available heights in pixels
     */
    public static List<Integer> probeAvailableHeights(String url, List<String> extraArgs) {
        return probeAvailableHeights(url, extraArgs, new ToolPathService());
    }

    /**
     * Probes available video heights for a given URL using yt-dlp with a specified
     * ToolPathService.
     * 
     * @param url             - Video URL
     * @param extraArgs       - Additional yt-dlp arguments
     * @param toolPathService - The ToolPathService to use for locating yt-dlp and
     *                        other tools
     * @return List of available heights in pixels
     */
    public static List<Integer> probeAvailableHeights(String url, List<String> extraArgs,
            ToolPathService toolPathService) {
        Set<Integer> heights = new HashSet<>();
        try {
            String ytDlpPath = toolPathService.getYtDlpPath();
            if (ytDlpPath == null) {
                System.err.println("[QualityService] yt-dlp path is NULL!");
                return new ArrayList<>();
            }

            List<String> args = new ArrayList<>();
            args.add(ytDlpPath);
            args.add("--no-playlist");
            args.add("--no-warnings");
            if (extraArgs != null) {
                args.addAll(extraArgs);
            }
            args.add("--print");
            args.add("%(formats.:.{height,width,vcodec})j");
            args.add(url);

            String output = runProbe(args, heights);
            if (heights.isEmpty() && url != null && url.toLowerCase().contains("tiktok.com")) {
                List<String> anonymous = YtDlpService.anonymousTikTokRetry(args, output);
                if (anonymous != null) {
                    System.out.println("[QualityService] Retrying TikTok probe without cookies after HTTP 403.");
                    output = runProbe(anonymous, heights);
                }
            }
            if (heights.isEmpty()) {
                System.out.println("[QualityService] Probe returned no video heights. Output: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            System.err.println("[QualityService] Probe failed: " + e.getMessage());
        }

        List<Integer> out = new ArrayList<>(heights);
        out.sort(Comparator.reverseOrder());
        System.out.println("[QualityService] Probed video heights: " + out);
        return out;
    }

    /**
     * Runs a probe using yt-dlp to collect video heights.
     *
     * @param args    - List of yt-dlp arguments
     * @param heights - Set to collect video heights into
     * 
     * @return The output of the probe command
     * @throws IOException          If an I/O error occurs
     * @throws InterruptedException If the process is interrupted
     */
    private static String runProbe(List<String> args, Set<Integer> heights) throws IOException, InterruptedException {
        ProcessBuilder pb = UserDirs.applyUserEnvironment(new ProcessBuilder(args));
        pb.redirectErrorStream(true);
        Process p = pb.start();

        Thread watchdog = new Thread(() -> {
            try {
                if (!p.waitFor(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "quality-probe-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();

        StringBuilder output = new StringBuilder();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                output.append(line).append('\n');
                String trimmed = line.trim();
                if (trimmed.startsWith("[")) {
                    collectVideoHeights(trimmed, heights);
                }
            }
        }
        p.waitFor();
        return output.toString();
    }

    /**
     * Collects video heights from the probe output.
     * 
     * @param json    - Probe output containing format objects
     * @param heights - Set to collect video heights into
     */
    static void collectVideoHeights(String json, Set<Integer> heights) {
        try {
            JSONArray formats = new JSONArray(json);
            for (int i = 0; i < formats.length(); i++) {
                JSONObject format = formats.optJSONObject(i);
                if (format == null || "none".equalsIgnoreCase(format.optString("vcodec"))) {
                    continue;
                }
                int height = format.optInt("height", 0);
                int width = format.optInt("width", 0);
                if (height > 0) {
                    heights.add(width > 0 ? Math.min(height, width) : height);
                }
            }
        } catch (JSONException e) {
            // yt-dlp diagnostics may also start with '['.
        }
    }

    /**
     * Chooses the closest available height to the desired one.
     * 
     * @param available - List of available heights
     * @param wanted    - Desired height
     * @return Closest available height
     */
    public static int chooseClosestHeight(List<Integer> available, int wanted) {
        if (available == null || available.isEmpty())
            return wanted;
        int best = available.get(0);
        int diff = Math.abs(best - wanted);
        for (int h : available) {
            int d = Math.abs(h - wanted);
            if (d < diff) {
                diff = d;
                best = h;
            }
        }
        return best;
    }

    /**
     * Gets the quality label for a given height.
     * 
     * @param h - Height in pixels
     */
    public static String qualityLabelForHeight(int h) {
        return switch (h) {
            case 2160 -> "2160p";
            case 1440 -> "1440p";
            case 1080 -> "1080p";
            case 720 -> "720p";
            case 480 -> "480p";
            case 360 -> "360p";
            case 144 -> "144p";
            default -> h + "p";
        };
    }

    /**
     * Probes the available video heights for a source URL.
     * 
     * @param url - Source URL
     * @return Available video heights
     */
    public static List<Integer> probeAvailableHeights(String url) {
        return probeAvailableHeights(url, List.of());
    }

    /**
     * Checks if the source URL is audio-only.
     * 
     * @param url - Source URL
     * @return true if the source is audio-only, false otherwise
     */
    public boolean isAudioOnlySource(String url) {
        String s = url == null ? "" : url.toLowerCase();
        return s.contains("soundcloud.com");
    }
}