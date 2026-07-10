package org.natmp3.controller.services.validation;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.natmp3.config.BinaryExtractor;

/**
 * QualityService provides utilities for handling video quality selections.
 */
public class QualityService {

    /*
     * Mapping of quality labels to their respective heights
     */
    private static final Map<String,Integer> QUALITY_TO_HEIGHT = Map.of(
        "2160p", 2160, "1440p", 1440, "1080p", 1080,
        "720p", 720, "480p", 480, "360p", 360, "144p", 144
    );

    /**
     * Converts a quality label to its corresponding height in pixels.
     * 
     * @param q Quality label (e.g., "1080p", "720p")
     * @return Height in pixels or null if not recognized
     */
    public Integer targetHeightFromQuality(String q) {
        if (q == null) return null;
        Matcher m = Pattern.compile("(\\d{3,4})\\s*p").matcher(q.toLowerCase());
        if (m.find()) return Integer.parseInt(m.group(1));
        return QUALITY_TO_HEIGHT.getOrDefault(q.toLowerCase(), null);
    }

    /**
     * Probes available video heights for a given URL using yt-dlp.
     * 
     * @param url - Video URL
     * @return List of available heights in pixels
     */
    public List<Integer> probeAvailableHeights(String url) {
        List<Integer> heights = new ArrayList<>();
        try {
            String ytDlpPath = BinaryExtractor.getExtractedBinaryPath("yt-dlp");
            if (ytDlpPath == null) {
                return heights;
            }
            ProcessBuilder pb = new ProcessBuilder(ytDlpPath, "-F", url);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) {
                    int xIdx = line.indexOf('x');
                    if (xIdx > 0) {
                        String tail = line.substring(xIdx + 1).trim();
                        int end = 0;
                        while (end < tail.length() && Character.isDigit(tail.charAt(end))) end++;
                        if (end > 0) {
                            try { heights.add(Integer.parseInt(tail.substring(0, end))); } catch (NumberFormatException ignored) {}
                        }
                    } else {
                        Matcher m = Pattern.compile("(\\d{3,4})p").matcher(line);
                        if (m.find()) heights.add(Integer.parseInt(m.group(1)));
                    }
                }
            }
            p.waitFor();
        } catch (Exception ignored) {}
        Set<Integer> set = new HashSet<>(heights);
        List<Integer> out = new ArrayList<>(set);
        out.sort(Comparator.reverseOrder());
        return out;
    }

    /**
     * Chooses the closest available height to the desired one.
     * 
     * @param available - List of available heights
     * @param wanted - Desired height
     * @return Closest available height
     */
    public int chooseClosestHeight(List<Integer> available, int wanted) {
        if (available == null || available.isEmpty()) return wanted;
        int best = available.get(0);
        int diff = Math.abs(best - wanted);
        for (int h : available) {
            int d = Math.abs(h - wanted);
            if (d < diff) { diff = d; best = h; }
        }
        return best;
    }

    /**
     * Gets the quality label for a given height.
     * 
     * @param h - Height in pixels
     */
    public String qualityLabelForHeight(int h) {
        return switch (h) {
            case 2160 -> "2160p";
            case 1440 -> "1440p";
            case 1080 -> "1080p";
            case 720  -> "720p";
            case 480  -> "480p";
            case 360  -> "360p";
            case 144  -> "144p";
            default -> h + "p";
        };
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