package org.natmp3.controller.services.validation;

import java.io.BufferedReader;
import java.io.InputStreamReader;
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

import org.natmp3.config.BinaryExtractor;
import org.natmp3.config.UserDirs;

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
    private static final Pattern FORMAT_OBJECT = Pattern.compile("\\{[^{}]*\\}");
    private static final Pattern HEIGHT_FIELD = Pattern.compile("\"height\"\\s*:\\s*(\\d+)");
    private static final Pattern VCODEC_FIELD = Pattern.compile("\"vcodec\"\\s*:\\s*\"([^\"]*)\"");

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
        if (q == null)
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
        Set<Integer> heights = new HashSet<>();
        try {
            String ytDlpPath = BinaryExtractor.getExtractedBinaryPath("yt-dlp");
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
            args.add("%(formats.:.{height,vcodec})j");
            args.add(url);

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
                    if (trimmed.startsWith("[{")) {
                        collectVideoHeights(trimmed, heights);
                    }
                }
            }
            p.waitFor();

            if (heights.isEmpty()) {
                System.out.println("[QualityService] Probe returned no video heights. Output: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            System.err.println("[QualityService] Probe failed: " + e.getMessage());
        }

        List<Integer> out = new ArrayList<>(heights);
        out.sort(Comparator.reverseOrder());
        System.out.println("[QualityService] Probed video heights: " + out);
        return out;
    }

    /**
     * Collects video heights from the probe output.
     * 
     * @param json    - Probe output containing format objects
     * @param heights - Set to collect video heights into
     */
    private static void collectVideoHeights(String json, Set<Integer> heights) {
        Matcher objects = FORMAT_OBJECT.matcher(json);
        while (objects.find()) {
            String format = objects.group();
            Matcher vcodec = VCODEC_FIELD.matcher(format);
            if (vcodec.find() && "none".equalsIgnoreCase(vcodec.group(1))) {
                continue; // audio-only and storyboards
            }
            Matcher height = HEIGHT_FIELD.matcher(format);
            if (height.find()) {
                try {
                    int h = Integer.parseInt(height.group(1));
                    if (h > 0) {
                        heights.add(h);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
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