package com.example.controller.services.validation;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Utility for importing/merging and inspecting a Netscape cookies.txt file.
 *
 * Note: this does not validate cookies against the network; it only checks structure and
 * whether domains for common platforms are present.
 */
public final class CookiesFileService {

    /**
     * Private constructor to prevent instantiation, as this is a utility class with static methods only.
     */
    private CookiesFileService() {}

    /**
     * Modes for importing cookies.
     */
    public enum ImportMode {
        REPLACE,
        MERGE
    }

    /**
     * Status of the cookies file after inspection.
     */
    public enum CookiesStatus {
        OK,
        NOT_FOUND,
        EMPTY,
        INVALID_FORMAT,
        READ_ERROR
    }

    /**
     * Presence of cookies for specific platforms, based on domain analysis.
     * 
     * @param youtube - Whether YouTube-related cookies are present
     * @param tiktok - Whether TikTok-related cookies are present
     * @param vimeo - Whether Vimeo-related cookies are present
     * @param soundcloud - Whether SoundCloud-related cookies are present
     * @param instagram - Whether Instagram-related cookies are present
     * @param facebook - Whether Facebook-related cookies are present
     * @param twitter - Whether Twitter/X-related cookies are present
     */
    public record PlatformPresence(
        boolean youtube,
        boolean tiktok,
        boolean vimeo,
        boolean soundcloud,
        boolean instagram,
        boolean facebook,
        boolean twitter
    ) {}

    /**
     * Report of the cookies file after inspection.
     * 
     * @param status - Overall status of the cookies file (e.g., OK, NOT_FOUND, etc.)
     * @param cookieLineCount - Number of valid cookie lines parsed
     * @param platforms - Presence of cookies for specific platforms
     * @param message - Additional message or details about the inspection result
     */
    public record CookiesReport(
        CookiesStatus status,
        long cookieLineCount,
        PlatformPresence platforms,
        String message
    ) {}

    /**
     * Inspects the cookies file at the given path and returns a report.
     * 
     * @param cookiesPath - Path to the cookies file
     * @return A report of the cookies file after inspection
     */
    public static CookiesReport inspect(Path cookiesPath) {
        if (cookiesPath == null) {
            return new CookiesReport(CookiesStatus.NOT_FOUND, 0, new PlatformPresence(false, false, false, false, false, false, false), "Missing cookies file");
        }
        if (!Files.exists(cookiesPath)) {
            return new CookiesReport(CookiesStatus.NOT_FOUND, 0, new PlatformPresence(false, false, false, false, false, false, false), "Missing cookies file");
        }
        if (!Files.isRegularFile(cookiesPath)) {
            return new CookiesReport(CookiesStatus.INVALID_FORMAT, 0, new PlatformPresence(false, false, false, false, false, false, false), "Not a file");
        }
        try {
            ParsedCookies parsed = parseCookies(cookiesPath);
            if (parsed.cookieLines.isEmpty()) {
                return new CookiesReport(CookiesStatus.EMPTY, 0, parsed.platformsPresence(), "No cookie entries");
            }
            return new CookiesReport(CookiesStatus.OK, parsed.cookieLines.size(), parsed.platformsPresence(), "OK");
        } catch (IOException e) {
            return new CookiesReport(CookiesStatus.READ_ERROR, 0, new PlatformPresence(false, false, false, false, false, false, false), "Read error");
        }
    }

    /**
     * Imports cookies from {@code sourcePath} into {@code destPath}.
     * 
     * @param sourcePath - Path to the source cookies file
     * @param destPath - Path to the destination cookies file
     * @param mode - Import mode (REPLACE or MERGE)
     * @throws IOException if an I/O error occurs
     *
     * REPLACE: copies file.
     * MERGE: merges by (domain,path,name) and keeps the entry with the latest expiration.
     */
    public static void importCookies(Path sourcePath, Path destPath, ImportMode mode) throws IOException {
        Objects.requireNonNull(sourcePath, "sourcePath");
        Objects.requireNonNull(destPath, "destPath");
        Objects.requireNonNull(mode, "mode");

        if (!Files.exists(sourcePath) || !Files.isRegularFile(sourcePath)) {
            throw new IOException("Source cookies file not found");
        }

        Files.createDirectories(destPath.toAbsolutePath().getParent());

        if (mode == ImportMode.REPLACE) {
            Files.copy(sourcePath, destPath, StandardCopyOption.REPLACE_EXISTING);
            return;
        }

        // MERGE
        ParsedCookies src = parseCookies(sourcePath);
        ParsedCookies dst = Files.exists(destPath) ? parseCookies(destPath) : new ParsedCookies();

        // Map key: domain|path|name
        Map<String, CookieLine> merged = new HashMap<>();
        for (CookieLine line : dst.cookieLines) merged.put(line.key(), line);

        for (CookieLine line : src.cookieLines) {
            CookieLine existing = merged.get(line.key());
            if (existing == null) {
                merged.put(line.key(), line);
            } else {
                // keep the one with the latest expiration when both parsable
                if (line.expiresEpochSeconds > existing.expiresEpochSeconds) {
                    merged.put(line.key(), line);
                }
            }
        }

        // Comments: preserve unique comments (excluding the Netscape header).
        Set<String> comments = new HashSet<>();
        comments.addAll(dst.comments);
        comments.addAll(src.comments);

        // Unknown/raw lines: preserve unique.
        Set<String> raw = new HashSet<>();
        raw.addAll(dst.unknownLines);
        raw.addAll(src.unknownLines);

        List<CookieLine> outLines = new ArrayList<>(merged.values());
        outLines.sort(Comparator
            .comparing((CookieLine l) -> l.domainKey)
            .thenComparing(l -> l.name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(l -> l.path, String.CASE_INSENSITIVE_ORDER)
        );

        writeCookies(destPath, comments, outLines, new ArrayList<>(raw));
    }

    /**
     * Writes the cookies to the destination path in Netscape format, including comments and unknown lines.
     * 
     * @param destPath - Path to write the cookies file to
     * @param comments - Set of comment lines to include (will be de-duplicated and sorted)
     * @param cookieLines - List of valid cookie lines to include
     * @param unknownLines - List of unknown/raw lines to include at the end (best-effort preservation)
     * @throws IOException if an I/O error occurs during writing
     */
    private static void writeCookies(Path destPath, Set<String> comments, List<CookieLine> cookieLines, List<String> unknownLines) throws IOException {
        List<String> out = new ArrayList<>();
        out.add("# Netscape HTTP Cookie File");
        out.add("# Imported by NatMP3 at " + Instant.now());

        List<String> commentList = new ArrayList<>(comments);
        commentList.removeIf(s -> s == null || s.isBlank());
        commentList.removeIf(s -> s.toLowerCase(Locale.ROOT).contains("netscape http cookie file"));
        Collections.sort(commentList);
        for (String c : commentList) {
            String line = c.startsWith("#") ? c : ("# " + c);
            out.add(line);
        }

        out.add("");

        for (CookieLine c : cookieLines) {
            out.add(c.toLine());
        }

        // Keep unknown lines at the end (best-effort).
        if (!unknownLines.isEmpty()) {
            out.add("");
            out.add("# --- Unparsed lines preserved ---");
            for (String u : unknownLines) {
                if (u == null || u.isBlank()) continue;
                out.add(u);
            }
        }

        Files.write(destPath, out, StandardCharsets.UTF_8);
    }

    /**
     * Represents the parsed cookies from a cookies file, including valid cookie lines, comments, and unknown lines.
     */
    private static final class ParsedCookies {
        private final List<CookieLine> cookieLines = new ArrayList<>();
        private final List<String> comments = new ArrayList<>();
        private final List<String> unknownLines = new ArrayList<>();
        private final Set<String> domains = new HashSet<>();

        PlatformPresence platformsPresence() {
            boolean yt = domains.stream().anyMatch(d -> d.contains("youtube.com") || d.contains("google.com"));
            boolean tt = domains.stream().anyMatch(d -> d.contains("tiktok.com") || d.contains("tiktokv.com") || d.contains("musical.ly"));
            boolean vi = domains.stream().anyMatch(d -> d.contains("vimeo.com"));
            boolean sc = domains.stream().anyMatch(d -> d.contains("soundcloud.com"));
            boolean ig = domains.stream().anyMatch(d -> d.contains("instagram.com"));
            boolean fb = domains.stream().anyMatch(d -> d.contains("facebook.com") || d.contains("fb.watch") || d.contains("messenger.com"));
            boolean tw = domains.stream().anyMatch(d -> d.contains("twitter.com") || d.contains("x.com"));
            return new PlatformPresence(yt, tt, vi, sc, ig, fb, tw);
        }
    }

    /**
     * Helper class to represent a single cookie line with its fields and provide parsing and serialization.
     *
     * @param path - Path to the cookies file to parse
     * @return ParsedCookies object containing valid cookie lines, comments, and unknown lines
     * @throws IOException if an I/O error occurs during reading
     */
    private static ParsedCookies parseCookies(Path path) throws IOException {
        ParsedCookies out = new ParsedCookies();

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;

                boolean isHttpOnlyCookie = line.startsWith("#HttpOnly_");
                boolean isComment = line.startsWith("#") && !isHttpOnlyCookie;

                if (isComment) {
                    out.comments.add(line);
                    continue;
                }

                CookieLine parsed = CookieLine.tryParse(line);
                if (parsed != null) {
                    out.cookieLines.add(parsed);
                    out.domains.add(parsed.domainKey);
                } else {
                    out.unknownLines.add(line);
                }
            }
        }

        return out;
    }
    
    /**
     * Represents a single cookie line with its fields and provides parsing and serialization methods.
     */
    private static final class CookieLine {
        private final String rawDomainField;
        private final String domainKey;
        private final String includeSubdomains;
        private final String path;
        private final String secure;
        private final long expiresEpochSeconds;
        private final String name;
        private final String value;

        private CookieLine(
            String rawDomainField,
            String domainKey,
            String includeSubdomains,
            String path,
            String secure,
            long expiresEpochSeconds,
            String name,
            String value
        ) {
            this.rawDomainField = rawDomainField;
            this.domainKey = domainKey;
            this.includeSubdomains = includeSubdomains;
            this.path = path;
            this.secure = secure;
            this.expiresEpochSeconds = expiresEpochSeconds;
            this.name = name;
            this.value = value;
        }

        /**
         * Attempts to parse a cookie line into a CookieLine object.
         *
         * @param line - The cookie line to parse
         * @return A CookieLine object if parsing is successful, null otherwise
         */
        static CookieLine tryParse(String line) {
            if (line == null || line.isBlank()) return null;

            String[] parts = line.split("\t");
            if (parts.length < 7) return null;

            String rawDomain = parts[0];
            String normalizedDomain = normalizeDomainKey(rawDomain);
            if (normalizedDomain == null || normalizedDomain.isBlank()) return null;

            long exp = 0L;
            try {
                exp = Long.parseLong(parts[4].trim());
            } catch (Exception ignored) {}

            return new CookieLine(
                rawDomain,
                normalizedDomain,
                parts[1],
                parts[2],
                parts[3],
                exp,
                parts[5],
                parts[6]
            );
        }

        String key() {
            return domainKey + "|" + path + "|" + name;
        }

        String toLine() {
            return rawDomainField + "\t" + includeSubdomains + "\t" + path + "\t" + secure + "\t" + expiresEpochSeconds + "\t" + name + "\t" + value;
        }

        /**
         * Normalizes the domain key by removing any leading "#HttpOnly_" prefix and leading dots,
         * and converting it to lowercase.
         *
         * @param rawDomainField The raw domain field from the cookie line
         * @return The normalized domain key
         */
        private static String normalizeDomainKey(String rawDomainField) {
            if (rawDomainField == null) return null;
            String d = rawDomainField.trim().toLowerCase(Locale.ROOT);
            if (d.startsWith("#httponly_")) d = d.substring("#httponly_".length());
            if (d.startsWith(".")) d = d.substring(1);
            return d;
        }
    }
}