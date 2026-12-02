package org.natmp3.controller.services.validation;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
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

import org.natmp3.config.UserDirs;

/**
 * Utility for importing/merging and inspecting a Netscape cookies.txt file.
 *
 * Note: this does not validate cookies against the network; it only checks
 * structure and
 * whether domains for common platforms are present.
 */
public final class CookiesFileService {

    private static final Path COOKIES_DIR = Paths.get(UserDirs.getUserHome(), ".natmp3", "cookies");
    
    /**
     * Private constructor to prevent instantiation, as this is a utility class with
     * static methods only.
     */
    private CookiesFileService() {
    }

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
     * @param youtube    - Whether YouTube-related cookies are present
     * @param tiktok     - Whether TikTok-related cookies are present
     * @param vimeo      - Whether Vimeo-related cookies are present
     * @param soundcloud - Whether SoundCloud-related cookies are present
     * @param instagram  - Whether Instagram-related cookies are present
     * @param facebook   - Whether Facebook-related cookies are present
     * @param twitter    - Whether Twitter/X-related cookies are present
     */
    public record PlatformPresence(
            boolean youtube,
            boolean tiktok,
            boolean vimeo,
            boolean soundcloud,
            boolean instagram,
            boolean facebook,
            boolean twitter) {
    }

    /**
     * Report of the cookies file after inspection.
     * 
     * @param status          - Overall status of the cookies file (e.g., OK,
     *                        NOT_FOUND, etc.)
     * @param cookieLineCount - Number of valid cookie lines parsed
     * @param platforms       - Presence of cookies for specific platforms
     * @param message         - Additional message or details about the inspection
     *                        result
     */
    public record CookiesReport(
            CookiesStatus status,
            long cookieLineCount,
            PlatformPresence platforms,
            String message) {
    }

    /**
     * Inspects the cookies file at the given path and returns a report.
     * 
     * @param cookiesPath - Path to the cookies file
     * @return A report of the cookies file after inspection
     */
    public static CookiesReport inspect(Path cookiesPath) {
        if (cookiesPath == null || !Files.exists(cookiesPath)) {
            return new CookiesReport(CookiesStatus.NOT_FOUND, 0,
                    new PlatformPresence(false, false, false, false, false, false, false), "Missing cookies file");
        }
        if (!Files.isRegularFile(cookiesPath)) {
            return new CookiesReport(CookiesStatus.INVALID_FORMAT, 0,
                    new PlatformPresence(false, false, false, false, false, false, false), "Not a file");
        }
        try {
            ParsedCookies parsed = parseCookies(cookiesPath);
            if (parsed.cookieLines.isEmpty()) {
                return new CookiesReport(CookiesStatus.EMPTY, 0, parsed.platformsPresence(), "No cookie entries");
            }
            return new CookiesReport(CookiesStatus.OK, parsed.cookieLines.size(), parsed.platformsPresence(), "OK");
        } catch (IOException e) {
            return new CookiesReport(CookiesStatus.READ_ERROR, 0,
                    new PlatformPresence(false, false, false, false, false, false, false), "Read error");
        }
    }

    /**
     * Imports cookies from {@code sourcePath} into {@code destPath}.
     * 
     * @param sourcePath - Path to the source cookies file
     * @param destPath   - Path to the destination cookies file
     * @param mode       - Import mode (REPLACE or MERGE)
     * @throws IOException if an I/O error occurs
     *
     *                     REPLACE: copies file.
     *                     MERGE: merges by (domain,path,name) and keeps the entry
     *                     with the latest expiration.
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
        for (CookieLine line : dst.cookieLines)
            merged.put(line.key(), line);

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
                .thenComparing(l -> l.path, String.CASE_INSENSITIVE_ORDER));

        writeCookies(destPath, comments, outLines, new ArrayList<>(raw));
    }

    /**
     * Writes the cookies to the destination path in Netscape format, including
     * comments and unknown lines.
     * 
     * @param destPath     - Path to write the cookies file to
     * @param comments     - Set of comment lines to include (will be de-duplicated
     *                     and sorted)
     * @param cookieLines  - List of valid cookie lines to include
     * @param unknownLines - List of unknown/raw lines to include at the end
     *                     (best-effort preservation)
     * @throws IOException if an I/O error occurs during writing
     */
    private static void writeCookies(Path destPath, Set<String> comments, List<CookieLine> cookieLines,
            List<String> unknownLines) throws IOException {
        List<String> out = new ArrayList<>();
        out.add("# Netscape HTTP Cookie File");
        out.add("# Imported by NatMP3 at " + Instant.now());

        List<String> commentList = new ArrayList<>(comments);
        commentList.removeIf(
                s -> s == null || s.isBlank() || s.toLowerCase(Locale.ROOT).contains("netscape http cookie file"));
        Collections.sort(commentList);

        for (String c : commentList) {
            out.add(c.startsWith("#") ? c : ("# " + c));
        }

        out.add("");
        for (CookieLine c : cookieLines) {
            out.add(c.toLine());
        }

        if (!unknownLines.isEmpty()) {
            out.add("");
            out.add("# --- Unparsed lines preserved ---");
            for (String u : unknownLines) {
                if (u != null && !u.isBlank())
                    out.add(u);
            }
        }

        Files.write(destPath, out, StandardCharsets.UTF_8);
    }

    /**
     * Represents the parsed cookies from a cookies file, including valid cookie
     * lines, comments, and unknown lines.
     */
    private static final class ParsedCookies {
        private final List<CookieLine> cookieLines = new ArrayList<>();
        private final List<String> comments = new ArrayList<>();
        private final List<String> unknownLines = new ArrayList<>();
        private final Set<String> domains = new HashSet<>();

        PlatformPresence platformsPresence() {
            boolean yt = domains.stream().anyMatch(d -> d.contains("youtube.com") || d.contains("google.com"));
            boolean tt = domains.stream()
                    .anyMatch(d -> d.contains("tiktok.com") || d.contains("tiktokv.com") || d.contains("musical.ly"));
            boolean vi = domains.stream().anyMatch(d -> d.contains("vimeo.com"));
            boolean sc = domains.stream().anyMatch(d -> d.contains("soundcloud.com"));
            boolean ig = domains.stream().anyMatch(d -> d.contains("instagram.com"));
            boolean fb = domains.stream()
                    .anyMatch(d -> d.contains("facebook.com") || d.contains("fb.watch") || d.contains("messenger.com"));
            boolean tw = domains.stream().anyMatch(d -> d.contains("twitter.com") || d.contains("x.com"));
            return new PlatformPresence(yt, tt, vi, sc, ig, fb, tw);
        }
    }

    /**
     * Helper class to represent a single cookie line with its fields and provide
     * parsing and serialization.
     *
     * @param path - Path to the cookies file to parse
     * @return ParsedCookies object containing valid cookie lines, comments, and
     *         unknown lines
     * @throws IOException if an I/O error occurs during reading
     */
    private static ParsedCookies parseCookies(Path path) throws IOException {
        ParsedCookies out = new ParsedCookies();

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank())
                    continue;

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
     * Represents a single cookie line with its fields and provides parsing and
     * serialization methods.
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

        /**
         * Constructor for CookieLine.
         * 
         * @param rawDomainField      - The raw domain field from the cookie line
         * @param domainKey           - The normalized domain key
         * @param includeSubdomains   - Whether to include subdomains
         * @param path                - The path for the cookie
         * @param secure              - Whether the cookie is secure
         * @param expiresEpochSeconds - The expiration time in epoch seconds
         * @param name                - The name of the cookie
         * @param value               - The value of the cookie
         */
        private CookieLine(
                String rawDomainField,
                String domainKey,
                String includeSubdomains,
                String path,
                String secure,
                long expiresEpochSeconds,
                String name,
                String value) {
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
            if (line == null || line.isBlank())
                return null;

            String[] parts = line.split("\t");
            if (parts.length < 7)
                return null;

            String rawDomain = parts[0];
            String normalizedDomain = normalizeDomainKey(rawDomain);
            if (normalizedDomain == null || normalizedDomain.isBlank())
                return null;

            long exp = 0L;
            try {
                exp = Long.parseLong(parts[4].trim());
            } catch (Exception ignored) {
            }

            return new CookieLine(
                    rawDomain,
                    normalizedDomain,
                    parts[1],
                    parts[2],
                    parts[3],
                    exp,
                    parts[5],
                    parts[6]);
        }

        String key() {
            return domainKey + "|" + path + "|" + name;
        }

        String toLine() {
            return rawDomainField + "\t" + includeSubdomains + "\t" + path + "\t" + secure
                    + "\t" + expiresEpochSeconds + "\t" + name + "\t" + value;
        }

        /**
         * Normalizes the domain key by removing any leading "#HttpOnly_" prefix and
         * leading dots,
         * and converting it to lowercase.
         *
         * @param rawDomainField The raw domain field from the cookie line
         * @return The normalized domain key
         */
        private static String normalizeDomainKey(String rawDomainField) {
            if (rawDomainField == null)
                return null;
            String d = rawDomainField.trim().toLowerCase(Locale.ROOT);
            if (d.startsWith("#httponly_"))
                d = d.substring("#httponly_".length());
            if (d.startsWith("."))
                d = d.substring(1);
            return d;
        }
    }

    /**
     * Saves the provided cookie content to a file named after the platform key in
     * the cookies directory.
     * 
     * @param platformKey   The key identifying the platform (e.g., "youtube",
     *                      "tiktok")
     * @param cookieContent The content of the cookies to be saved
     * @return true if the cookies were successfully saved, false otherwise
     */
    public static boolean saveCookies(String platformKey, String cookieContent) {
        try {
            // Ensure the cookies directory exists
            if (!Files.exists(COOKIES_DIR)) {
                Files.createDirectories(COOKIES_DIR);
                System.out.println(
                        "[CookiesFileService] SUCCESS: Cookies directory created: " + COOKIES_DIR.toAbsolutePath());
            }

            // Define the path for the cookies file based on the platform key
            Path filePath = COOKIES_DIR.resolve(platformKey + "_cookies.txt");

            // Write the cookie content to the file, creating or truncating as necessary
            Files.writeString(filePath, cookieContent,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);

            System.out.println("[CookiesFileService] SUCCESS: Cookies saved to " + filePath.toAbsolutePath());
            return true;
        } catch (IOException e) {
            System.err.println(
                    "[CookiesFileService] ERROR: Failed to save cookies for '" + platformKey + "': " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Checks if the provided cookies file contains logged-in session cookies for
     * the specified platform.
     * 
     * @param platformKey - The key identifying the platform (e.g., "youtube",
     *                    "tiktok")
     * @param cookiesPath -The path to the cookies file to be checked
     * @return true if the cookies file contains logged-in session cookies for the
     *         specified platform, false otherwise
     */
    public static boolean hasLoggedInSessionCookies(String platformKey, Path cookiesPath) {
        if (cookiesPath == null || !Files.exists(cookiesPath))
            return false;
        try {
            ParsedCookies parsed = parseCookies(cookiesPath);
            Set<String> names = new HashSet<>();
            long now = System.currentTimeMillis() / 1000L;
            for (CookieLine c : parsed.cookieLines) {
                if (c.name == null || c.name.isBlank())
                    continue;
                // Only inspect cookies belonging to the target platform domain
                if (!isDomainForPlatform(c.domainKey, platformKey))
                    continue;
                // Skip expired cookies (exp > 0 and exp < now)
                if (c.expiresEpochSeconds > 0 && c.expiresEpochSeconds < now)
                    continue;
                // Skip cookies with empty or explicitly deleted values (common for logged-out
                // state)
                if (c.value == null || c.value.isBlank() || "deleted".equalsIgnoreCase(c.value.trim()))
                    continue;
                names.add(c.name.toLowerCase(Locale.ROOT));
            }
            return isLoggedInSession(platformKey, names);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Checks if raw cookie content (Netscape or HTTP header format) contains a
     * logged-in session for the specified platform.
     *
     * @param platformKey   - The key identifying the platform (e.g., "youtube",
     *                      "tiktok")
     * @param cookieContent - Raw cookie content pasted by the user
     * @return true if the content contains a known logged-in session cookie, false
     *         otherwise
     */
    public static boolean hasLoggedInSessionCookiesFromContent(String platformKey, String cookieContent) {
        if (platformKey == null || platformKey.isBlank() || cookieContent == null || cookieContent.isBlank()) {
            return false;
        }

        Set<String> names = new HashSet<>();
        long now = System.currentTimeMillis() / 1000L;
        for (String rawLine : cookieContent.split("\\R")) {
            String line = rawLine == null ? "" : rawLine.trim();
            if (line.isEmpty() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) {
                continue;
            }
            if (line.contains("\t")) {
                // Netscape format: domain, flag, path, secure, expires, name, value
                String[] parts = line.split("\t");
                if (parts.length >= 7 && parts[5] != null && !parts[5].isBlank()) {
                    String domain = parts[0];
                    if (!isDomainForPlatform(domain, platformKey))
                        continue;
                    try {
                        long exp = Long.parseLong(parts[4].trim());
                        if (exp > 0 && exp < now)
                            continue;
                    } catch (Exception ignored) {
                    }
                    // Skip empty or deleted values
                    if (parts[6] == null || parts[6].isBlank() || "deleted".equalsIgnoreCase(parts[6].trim()))
                        continue;
                    names.add(parts[5].trim().toLowerCase(Locale.ROOT));
                }
            } else {
                // Header format: "name=value; name2=value2" (optionally prefixed with
                // "Cookie:")
                for (String pair : line.split(";")) {
                    int eq = pair.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String namePart = pair.substring(0, eq).trim();
                    int colon = namePart.indexOf(':');
                    if (colon >= 0) {
                        namePart = namePart.substring(colon + 1).trim();
                    }
                    String valuePart = pair.substring(eq + 1).trim();
                    if (!namePart.isEmpty() && !valuePart.isEmpty() && !"deleted".equalsIgnoreCase(valuePart)) {
                        names.add(namePart.toLowerCase(Locale.ROOT));
                    }
                }
            }
        }
        return isLoggedInSession(platformKey, names);
    }

    /**
     * Converts raw cookie content (Netscape or HTTP header format) into a Cookie header value,
     * keeping only the platform's non-expired cookies when the content carries domains.
     *
     * @param platformKey   - The key identifying the platform
     * @param cookieContent - Raw cookie content
     * @return The Cookie header value, or an empty string if nothing usable was found
     */
    public static String toCookieHeader(String platformKey, String cookieContent) {
        if (cookieContent == null || cookieContent.isBlank()) {
            return "";
        }
        List<String> pairs = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000L;
        for (String rawLine : cookieContent.split("\\R")) {
            String line = rawLine == null ? "" : rawLine.trim();
            if (line.isEmpty() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) {
                continue;
            }
            if (line.contains("\t")) {
                String[] parts = line.split("\t");
                if (parts.length < 7 || parts[5].isBlank() || parts[6].isBlank()
                        || !isDomainForPlatform(parts[0], platformKey)) {
                    continue;
                }
                try {
                    long exp = Long.parseLong(parts[4].trim());
                    if (exp > 0 && exp < now)
                        continue;
                } catch (NumberFormatException ignored) {
                }
                pairs.add(parts[5].trim() + "=" + parts[6].trim());
            } else {
                for (String pair : line.split(";")) {
                    int eq = pair.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String name = pair.substring(0, eq).trim();
                    int colon = name.indexOf(':');
                    if (colon >= 0) {
                        name = name.substring(colon + 1).trim();
                    }
                    String value = pair.substring(eq + 1).trim();
                    if (!name.isEmpty() && !value.isEmpty()) {
                        pairs.add(name + "=" + value);
                    }
                }
            }
        }
        return String.join("; ", pairs);
    }

    /**
     * Builds a header for the root HTTPS path using only cookies scoped to the host.
     * 
     * @param host - The host for which to build the cookie header
     * @param cookieContent - The raw cookie content
     * @return The cookie header string for the specified host
     */
    public static String toCookieHeaderForHost(String host, String cookieContent) {
        if (host == null || cookieContent == null) return "";
        List<String> pairs = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000L;
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        for (String line : cookieContent.split("\\R")) {
            if (line.isBlank() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) continue;
            String[] parts = line.split("\t", -1);
            if (parts.length != 7 || !"/".equals(parts[2]) || parts[5].isBlank()
                    || parts[6].isBlank() || "deleted".equalsIgnoreCase(parts[6])) continue;
            String domain = parts[0].toLowerCase(Locale.ROOT);
            if (domain.startsWith("#httponly_")) domain = domain.substring("#httponly_".length());
            boolean domainCookie = domain.startsWith(".") || "TRUE".equalsIgnoreCase(parts[1]);
            if (domain.startsWith(".")) domain = domain.substring(1);
            if (!(normalizedHost.equals(domain) || (domainCookie && normalizedHost.endsWith("." + domain)))) continue;
            try {
                long expires = Long.parseLong(parts[4]);
                if (expires > 0 && expires < now) continue;
            } catch (NumberFormatException e) {
                continue;
            }
            pairs.add(parts[5] + "=" + parts[6]);
        }
        return String.join("; ", pairs);
    }

    /**
     * Checks if a domain string belongs to the given platform.
     *
     * @param domain      - The cookie domain
     * @param platformKey - The target platform key
     * @return true if domain belongs to the platform
     */
    private static boolean isDomainForPlatform(String domain, String platformKey) {
        if (domain == null || platformKey == null)
            return false;
        String d = domain.toLowerCase(Locale.ROOT);
        if (d.startsWith("#httponly_")) {
            d = d.substring("#httponly_".length());
        }
        return switch (platformKey.toLowerCase(Locale.ROOT)) {
            case "youtube" -> d.contains("youtube.com")
                    || d.contains("youtu.be")
                    || d.contains("google.com");
            case "tiktok" -> d.contains("tiktok.com") || d.contains("tiktokv.com")
                    || d.contains("byteoversea.com") || d.contains("ibytedtos.com");
            case "soundcloud" -> d.contains("soundcloud.com");
            case "vimeo" -> d.contains("vimeo.com");
            case "twitter" -> d.contains("twitter.com") || d.contains("x.com");
            case "instagram" -> d.contains("instagram.com");
            case "facebook" -> d.contains("facebook.com") || d.contains("fb.com") || d.contains("fbcdn.net");
            default -> true;
        };
    }

    /**
     * Evaluates whether the given cookie names represent a logged-in session for
     * the platform.
     *
     * @param platformKey - The key identifying the platform
     * @param names       - Lowercase cookie names present
     * @return true when a known session cookie is present
     */
    private static boolean isLoggedInSession(String platformKey, Set<String> names) {
        if (platformKey == null || platformKey.isBlank() || names == null || names.isEmpty()) {
            return false;
        }
        return switch (platformKey.toLowerCase(Locale.ROOT)) {
            case "youtube" ->
                names.contains("login_info");
            case "twitter" ->
                names.contains("auth_token") && names.contains("ct0");
            case "instagram" ->
                names.contains("sessionid");
            case "facebook" ->
                names.contains("c_user") && names.contains("xs");
            case "tiktok" ->
                names.contains("sessionid") || names.contains("sessionid_ss")
                        || names.contains("sid_tt");
            case "soundcloud" ->
                names.contains("oauth_token");
            case "vimeo" ->
                names.contains("vimeo") || names.contains("vimeo_session")
                        || names.contains("auth_token");
            default -> !names.isEmpty();
        };
    }

    /**
     * Returns the path to the cookies file for the given platform key, if it
     * exists.
     * 
     * @param platformKey - Name of the platform (e.g., "youtube", "tiktok")
     * @return File object for the cookies file or null if it doesn't exist
     */
    public static File getCookieFile(String platformKey) {
        Path filePath = COOKIES_DIR.resolve(platformKey + "_cookies.txt");
        if (Files.exists(filePath)) {
            return filePath.toFile();
        }
        return null;
    }

    /**
     * Remove cookies file for the given platform key, if it exists.
     * 
     * @param platformKey - Name of the platform (e.g., "youtube", "tiktok")
     */
    public static void deleteCookies(String platformKey) {
        try {
            Path filePath = COOKIES_DIR.resolve(platformKey + "_cookies.txt");
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            System.err.println("[CookiesFileService] ERROR: Failed to delete cookies for '" + platformKey + "': "
                    + e.getMessage());
        }
    }
}