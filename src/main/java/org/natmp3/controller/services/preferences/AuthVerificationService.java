package org.natmp3.controller.services.preferences;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

import org.natmp3.config.BinaryExtractor;
import org.natmp3.config.LanguageConfig;
import org.natmp3.config.UserDirs;
import org.natmp3.controller.services.conversion.YtDlpService;
import org.natmp3.controller.services.validation.ChromiumDetector;
import org.natmp3.controller.services.validation.CookiesFileService;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.model.BrowserSpec;

/**
 * Service for verifying authentication cookies for various platforms.
 */
public class AuthVerificationService {

    /**
     * Map of test URLs for each supported platform. This is used to verify if the
     * authentication cookies are valid.
     */
    private static final long PROCESS_TIMEOUT_SECONDS = 180L;

    private static final ReentrantLock VERIFY_LOCK = new ReentrantLock();
    private static final Path COOKIE_CHECK_DIR = Paths
            .get(System.getProperty("java.io.tmpdir"), "natmp3", "cookie-check").toAbsolutePath().normalize();
    private static final long COOKIE_CHECK_MIN_AGE_MS = TimeUnit.MINUTES.toMillis(30);

    public record CookieCleanupResult(int deleted, int failed, int skipped, long bytesFreed) {
    }

    public record TemporaryCookieScan(List<File> eligible, int recent) {
    }

    /**
     * Finds temporary cookies that are eligible for cleanup.
     * 
     * @return TemporaryCookieScan containing eligible and recent temporary cookies
     * @throws IOException if an error occurs while scanning for temporary cookies
     */
    public static TemporaryCookieScan findTemporaryCookies() throws IOException {
        List<File> files = new ArrayList<>();
        int recent = 0;
        if (Files.notExists(COOKIE_CHECK_DIR)) {
            return new TemporaryCookieScan(files, recent);
        }
        try (var entries = Files.newDirectoryStream(COOKIE_CHECK_DIR)) {
            for (Path path : entries) {
                if (isTemporaryCookie(path)) {
                    if (isOldTemporaryCookie(path)) {
                        files.add(path.toFile());
                    } else {
                        recent++;
                    }
                }
            }
        }
        return new TemporaryCookieScan(files, recent);
    }

    /**
     * Deletes the specified temporary cookies.
     * 
     * @param files - List of temporary cookie files to delete
     * @return CookieCleanupResult indicating the outcome of the deletion
     */
    public static CookieCleanupResult deleteTemporaryCookies(List<File> files) {
        int deleted = 0;
        int failed = 0;
        int skipped = 0;
        long bytes = 0;
        VERIFY_LOCK.lock();
        try {
            for (File file : files) {
                try {
                    Path path = file.toPath().toAbsolutePath().normalize();
                    if (isOldTemporaryCookie(path)) {
                        long size = Files.size(path);
                        if (Files.deleteIfExists(path)) {
                            deleted++;
                            bytes += size;
                        } else {
                            skipped++;
                        }
                    } else {
                        skipped++;
                    }
                } catch (IOException | SecurityException e) {
                    failed++;
                    System.err
                            .println("[AuthVerificationService] Could not delete temporary cookie: " + e.getMessage());
                }
            }
        } finally {
            VERIFY_LOCK.unlock();
        }
        return new CookieCleanupResult(deleted, failed, skipped, bytes);
    }

    /**
     * Checks if the specified path corresponds to a temporary cookie.
     * 
     * @param path - Path to check
     * @return true if the path is a temporary cookie
     */
    private static boolean isTemporaryCookie(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        return COOKIE_CHECK_DIR.equals(normalized.getParent())
                && normalized.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt")
                && Files.isRegularFile(normalized, LinkOption.NOFOLLOW_LINKS);
    }

    /**
     * Checks if the specified path corresponds to an old temporary cookie.
     * 
     * @param path - Path to check
     * @return true if the path is an old temporary cookie
     * @throws IOException if an error occurs while accessing the file's last
     *                     modified time
     */
    private static boolean isOldTemporaryCookie(Path path) throws IOException {
        return isTemporaryCookie(path)
                && System.currentTimeMillis() - Files.getLastModifiedTime(path).toMillis() >= COOKIE_CHECK_MIN_AGE_MS;
    }

    /**
     * Map storing the last verified timestamp for each platform-browser
     * combination.
     */
    private static final Map<String, Long> VERIFIED_AT = new ConcurrentHashMap<>();

    /**
     * Map storing the test URLs for each platform.
     */
    private static final Map<String, String> TEST_URLS = Map.of(
            "youtube", "https://www.youtube.com/watch?v=jNQXAC9IVRw",
            "tiktok", "https://www.tiktok.com/embed/v2/7265098338641382698",
            "vimeo", "https://vimeo.com/76979871",
            "soundcloud", "https://soundcloud.com/ethmusic/lostin-powers-she-so-heavy",
            "instagram", "https://www.instagram.com/p/Da26QiqAggP/",
            "facebook", "https://www.facebook.com/watch/?v=10153231379946729",
            "twitter", "https://x.com/ugoedita/status/2040423451723252080");

    /**
     * Verifies if the provided browser has valid authentication cookies for the
     * specified platform.
     * 
     * @param platformKey - The key of the platform to verify (e.g., "youtube",
     *                    "tiktok").
     * @param browser     - The browser from which to extract cookies.
     * @return A CompletableFuture that resolves to an AuthResult indicating the
     *         authentication status.
     */
    public static CompletableFuture<AuthResult> verifyBrowserAuth(String platformKey, String browser) {
        return CompletableFuture.supplyAsync(() -> {
            VERIFY_LOCK.lock();
            try {
                AuthResult result = verifyBrowserAuthBlocking(platformKey, browser);
                if (result.authenticated()) {
                    VERIFIED_AT.put(cacheKey(platformKey, browser), System.currentTimeMillis());
                }
                return result;
            } finally {
                VERIFY_LOCK.unlock();
            }
        });
    }

    /**
     * Same as {@link #verifyBrowserAuth(String, String)}, but reuses a recent
     * successful result for
     * Chromium browsers. Reading their cookies triggers the macOS keychain prompt
     * (and DPAPI/lock
     * errors on Windows), so background checks must not repeat it on every cycle.
     *
     * @param platformKey - The platform key
     * @param browser     - The browser from which to extract cookies
     * @param ttlMillis   - How long a previous success stays valid
     * @return A CompletableFuture with the authentication result
     */
    public static CompletableFuture<AuthResult> verifyBrowserAuthCached(String platformKey, String browser,
            long ttlMillis) {
        if (ChromiumDetector.requiresManualCookieCheck(browser)) {
            return verifySavedCookiesAuth(platformKey);
        }
        if (ChromiumDetector.isChromiumBased(browser)) {
            Long last = VERIFIED_AT.get(cacheKey(platformKey, browser));
            if (last != null && System.currentTimeMillis() - last < ttlMillis) {
                return CompletableFuture.completedFuture(
                        new AuthResult(true, "Session successfully validated via " + browser + "!"));
            }
        }
        return verifyBrowserAuth(platformKey, browser);
    }

    /**
     * Generates a cache key for storing the last successful authentication time for
     * a given platform and browser.
     * 
     * @param platformKey - The platform key for which to generate the cache key
     * @param browser     - The browser for which to generate the cache key
     * @return The generated cache key as a string
     */
    private static String cacheKey(String platformKey, String browser) {
        return (platformKey == null ? "" : platformKey.toLowerCase(Locale.ROOT)) + "|"
                + (browser == null ? "" : browser.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Verifies the authentication status for the specified platform and browser in
     * a blocking manner.
     * 
     * @param platformKey - The platform key for which to verify authentication
     * @param browser     - The browser from which to extract cookies for
     *                    verification
     * @return The result of the authentication verification as an AuthResult object
     */
    private static AuthResult verifyBrowserAuthBlocking(String platformKey, String browser) {
        {
            System.out.println("\n[AuthVerificationService] Starting verification");
            System.out.println("[AuthVerificationService] Plataform: " + platformKey);
            System.out.println("[AuthVerificationService] Browser: " + browser);

            String selectedBrowser = browser != null ? browser.trim() : "none";
            if ("none".equalsIgnoreCase(selectedBrowser) || selectedBrowser.isBlank()) {
                return new AuthResult(false, "No browser selected for authentication verification.");
            }

            String ytDlpPath = BinaryExtractor.getExtractedBinaryPath("yt-dlp");
            if (ytDlpPath == null) {
                return new AuthResult(false, "yt-dlp not found.");
            }

            String testUrl = TEST_URLS.getOrDefault(platformKey.toLowerCase(Locale.ROOT),
                    "https://www.youtube.com/watch?v=jNQXAC9IVRw");
            File manualCookieFile = CookiesFileService.getCookieFile(platformKey);
            boolean hasCookieFile = manualCookieFile != null && manualCookieFile.exists()
                    && manualCookieFile.length() > 0;

            boolean usesCookieFile = false;
            Path sessionDumpPath = null;

            List<String> args = new ArrayList<>();
            args.add(ytDlpPath);

            if ("cookies_file".equalsIgnoreCase(selectedBrowser)) {
                if (!hasCookieFile) {
                    return new AuthResult(false, "No 'cookies.txt' file found for " + platformKey + ".");
                }
                args.add("--cookies");
                args.add(manualCookieFile.getAbsolutePath());
                usesCookieFile = true;
            } else if (!"none".equalsIgnoreCase(selectedBrowser)) {
                // Always try the browser first so the result reflects the current login state.
                // The saved cookie file is used only as fallback when the browser fails
                // (handled by PreferencesDialog via verifySavedCookiesAuth).
                args.add("--cookies-from-browser");
                args.add(BrowserSpec.toYtDlpArgument(selectedBrowser));
            }

            // Cookie files must already contain a logged-in session for the platform
            if (usesCookieFile
                    && !CookiesFileService.hasLoggedInSessionCookies(platformKey, manualCookieFile.toPath())) {
                System.out.println("[AuthVerificationService] Cookie file has no logged-in session for " + platformKey);
                return AuthResult.definitive(notLoggedInMessage(platformKey));
            }

            // Browser flow: make yt-dlp dump the cookie jar to a temp file so we can
            // confirm a logged-in session exists, not just readable cookies
            if (!usesCookieFile) {
                sessionDumpPath = prepareSessionDumpPath(platformKey, BrowserSpec.name(selectedBrowser));
                if (sessionDumpPath != null) {
                    args.add("--cookies");
                    args.add(sessionDumpPath.toString());
                }
            }

            if ("youtube".equalsIgnoreCase(platformKey)) {
                args.add("--extractor-args");
                args.add(YtDlpService.YOUTUBE_EXTRACTOR_ARGS);
                addDenoRuntime(args);
            }

            args.add("--simulate");
            args.add("--get-title");
            args.add("--no-playlist");

            // YouTube reports rotated/invalid cookies only as a warning, so keep it visible
            if (!"youtube".equalsIgnoreCase(platformKey)) {
                args.add("--no-warnings");
            }
            args.add(testUrl);
            System.out.println("[AuthVerificationService] Command executed: " + String.join(" ", args));

            try {
                int exitCode = -1;
                String fullLog = "";
                AtomicBoolean timedOut = new AtomicBoolean(false);
                // Platform pages return transient 5xx/timeouts; retry before judging the
                // session
                for (int attempt = 1; attempt <= 4; attempt++) {
                    if (sessionDumpPath != null) {
                        Files.deleteIfExists(sessionDumpPath);
                    }
                    ProcessBuilder pb = UserDirs.applyUserEnvironment(new ProcessBuilder(args));
                    pb.redirectErrorStream(true);
                    Process process = pb.start();
                    timedOut = startWatchdog(process);
                    StringBuilder output = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            output.append(line).append("\n");
                        }
                    }
                    exitCode = process.waitFor();
                    fullLog = output.toString();
                    if (timedOut.get()) {
                        break;
                    }
                    if (exitCode == 0 || !isTransientNetworkError(fullLog.toLowerCase(Locale.ROOT))) {
                        break;
                    }
                    System.out.println("[AuthVerificationService] Transient error, retrying (" + attempt + ")");
                    Thread.sleep(1500L);
                }

                System.out.println("[AuthVerificationService] Exit Code: " + exitCode);
                System.out.println("[AuthVerificationService] Output: " + fullLog);

                if (timedOut.get()) {
                    return new AuthResult(false,
                            "Timed out while validating the session with " + selectedBrowser + ".");
                }

                String lowerLog = fullLog.toLowerCase(Locale.ROOT);

                System.out.println("[AuthVerificationService] Debug - Is blank? " + fullLog.isBlank());
                System.out
                        .println("[AuthVerificationService] Debug - Contains 'error:'? " + lowerLog.contains("error:"));

                // Verify if the output contains specific error messages related to cookie
                if (lowerLog.contains("could not copy") || lowerLog.contains("dpapi")
                        || lowerLog.contains("failed to decrypt") || lowerLog.contains("database is locked")) {
                    String browserName = BrowserSpec.name(browser);
                    return new AuthResult(false,
                            "The " + browserName
                                    + " on Windows protected the cookies against external access (App-Bound Encryption/DPAPI) or the database is locked.\n\n"
                                    +
                                    "Suggestion: Close " + browserName
                                    + " and try again, switch to Firefox (works natively without restrictions), or place a 'cookies.txt' file in the application cookies folder.");
                }

                if (lowerLog.contains("could not extract cookies") || lowerLog.contains("permission denied")) {
                    return new AuthResult(false,
                            "Permission denied when accessing cookies from " + BrowserSpec.name(selectedBrowser)
                                    + ".\n\nIf " + BrowserSpec.name(browser) + " is open, close it and try again.");
                }

                // TikTok extraction is frequently blocked by anti-bot or outdated extractors
                // even with valid
                // cookies, so the login state is judged by the dumped cookies plus the live
                // account endpoint
                if (!usesCookieFile && "tiktok".equalsIgnoreCase(platformKey) && exitCode != 0 && !timedOut.get()
                        && sessionDumpPath != null && Files.exists(sessionDumpPath) && Files.size(sessionDumpPath) > 0
                        && CookiesFileService.hasLoggedInSessionCookies(platformKey, sessionDumpPath)
                        && verifyTikTokLiveSession(sessionDumpPath)) {
                    return new AuthResult(true, "Session successfully validated via " + selectedBrowser + "!");
                }

                // The probe tweet may no longer contain a video- the extractor then fails
                // despite valid cookies
                if (!usesCookieFile && "twitter".equalsIgnoreCase(platformKey) && exitCode != 0 && !timedOut.get()
                        && lowerLog.contains("no video could be found")
                        && sessionDumpPath != null && Files.exists(sessionDumpPath) && Files.size(sessionDumpPath) > 0
                        && CookiesFileService.hasLoggedInSessionCookies(platformKey, sessionDumpPath)) {
                    return new AuthResult(true, "Session successfully validated via " + selectedBrowser + "!");
                }

                if (exitCode != 0 && (lowerLog.contains("403: forbidden") || lowerLog.contains("http error 403"))) {
                    return new AuthResult(false,
                            platformDisplayName(platformKey) + " blocked direct browser access (Error 403).\n\n" +
                                    "Please export your " + platformDisplayName(platformKey) + " cookies to '"
                                    + platformKey
                                    + "_cookies.txt' and place it in the application cookies folder.");
                }

                if ("youtube".equalsIgnoreCase(platformKey) && lowerLog.contains("cookies are no longer valid")) {
                    System.out.println("[AuthVerificationService] YouTube rejected the cookies (rotated/logged out).");
                    return AuthResult.definitive(notLoggedInMessage(platformKey));
                }

                if ("youtube".equalsIgnoreCase(platformKey) && hasYouTubeChallengeFailure(lowerLog)) {
                    return new AuthResult(false,
                            LanguageConfig.getInstance().getString("dialog.auth_failed.youtube_challenge"));
                }

                if (exitCode == 0 && !fullLog.isBlank() && !lowerLog.contains("error:")) {
                    if (!usesCookieFile) {
                        boolean loggedIn = false;
                        boolean dumpChecked = false;

                        // Prefer the yt-dlp cookie dump when it was actually written
                        if (sessionDumpPath != null && Files.exists(sessionDumpPath)
                                && Files.size(sessionDumpPath) > 0) {
                            dumpChecked = true;
                            loggedIn = CookiesFileService.hasLoggedInSessionCookies(platformKey, sessionDumpPath);
                            if (loggedIn && "tiktok".equalsIgnoreCase(platformKey)) {
                                loggedIn = verifyTikTokLiveSession(sessionDumpPath);
                            }
                        }

                        // The saved cookie file belongs to another browser/session and must not vouch
                        // for this one
                        if (!dumpChecked) {
                            System.out.println("[AuthVerificationService] No cookie dump produced for " + platformKey);
                            return new AuthResult(false,
                                    "Could not read the session cookies from " + selectedBrowser + ".");
                        }

                        if (!loggedIn) {
                            System.out.println(
                                    "[AuthVerificationService] Cookies readable, but no logged-in session detected for "
                                            + platformKey + ".");
                            return AuthResult.definitive(notLoggedInMessage(platformKey));
                        }
                    } else if ("tiktok".equalsIgnoreCase(platformKey) && hasCookieFile) {
                        if (!verifyTikTokLiveSession(manualCookieFile.toPath())) {
                            System.out.println(
                                    "[AuthVerificationService] TikTok cookie file rejected by account endpoint.");
                            return AuthResult.definitive(notLoggedInMessage(platformKey));
                        }
                    }
                    return new AuthResult(true, "Session successfully validated via " + selectedBrowser + "!");
                } else {
                    return new AuthResult(false,
                            "Failed to validate the session with cookies from " + selectedBrowser + ".");
                }
            } catch (Exception e) {
                System.err.println("[AuthVerificationService] Execution error: " + e.getMessage());
                return new AuthResult(false, "Error testing authentication: " + e.getMessage());
            } finally {
                if (sessionDumpPath != null) {
                    try {
                        Files.deleteIfExists(sessionDumpPath);
                    } catch (IOException e) {
                        System.err.println(
                                "[AuthVerificationService] Could not delete temporary cookie: " + e.getMessage());
                    }
                }
            }
        }
    }

    /**
     * Verifies if the saved cookies for the specified platform are valid.
     * 
     * @param platformKey - The key identifying the platform for which to verify
     *                    cookies.
     * @return A CompletableFuture that resolves to an AuthResult indicating the
     *         validity of the saved cookies.
     */
    public static CompletableFuture<AuthResult> verifySavedCookiesAuth(String platformKey) {
        return CompletableFuture.supplyAsync(() -> {
            File manualCookieFile = CookiesFileService.getCookieFile(platformKey);
            if (manualCookieFile == null || !manualCookieFile.exists() || manualCookieFile.length() == 0) {
                return new AuthResult(false, "No cookies file found.");
            }
            try {
                String content = Files.readString(manualCookieFile.toPath(), StandardCharsets.UTF_8);
                return verifyCookies(platformKey, content, content.contains("\t") ? manualCookieFile.toPath() : null);
            } catch (IOException e) {
                return new AuthResult(false, "Error testing saved cookies: " + e.getMessage());
            }
        });
    }

    /**
     * Verifies cookies pasted by the user before they are saved.
     * 
     * @param platformKey   - The key identifying the platform
     * @param cookieContent - Raw cookie content (Netscape or header format)
     * @return A CompletableFuture that resolves to an AuthResult indicating whether
     *         they hold a live session.
     */
    public static CompletableFuture<AuthResult> verifyCookieContent(String platformKey, String cookieContent) {
        return CompletableFuture.supplyAsync(() -> {
            VERIFY_LOCK.lock();
            Path probeFile = null;
            try {
                // yt-dlp only reads Netscape files; header-format content is checked without
                // the probe
                if (cookieContent.contains("\t")) {
                    Path dir = COOKIE_CHECK_DIR;
                    Files.createDirectories(dir);
                    probeFile = Files.createTempFile(dir, "pasted_", ".txt");
                    Files.writeString(probeFile, cookieContent, StandardCharsets.UTF_8);
                }
                return verifyCookies(platformKey, cookieContent, probeFile);
            } catch (IOException e) {
                return new AuthResult(false, "Error testing cookies: " + e.getMessage());
            } finally {
                try {
                    if (probeFile != null) {
                        try {
                            Files.deleteIfExists(probeFile);
                        } catch (IOException e) {
                            System.err.println(
                                    "[AuthVerificationService] Could not delete temporary cookie: " + e.getMessage());
                        }
                    }
                } finally {
                    VERIFY_LOCK.unlock();
                }
            }
        });
    }

    /**
     * Judges whether cookies hold a live logged-in session: session cookies must
     * exist, then the
     * platform's account endpoint decides when available, and finally a yt-dlp
     * probe.
     * 
     * @param platformKey - The key identifying the platform
     * @param content     - The raw cookie content
     * @param probeFile   - Netscape cookie file for the yt-dlp probe, or null to
     *                    skip it
     * @return The verification result
     */
    private static AuthResult verifyCookies(String platformKey, String content, Path probeFile) {
        if (!CookiesFileService.hasLoggedInSessionCookiesFromContent(platformKey, content)) {
            return AuthResult.definitive(notLoggedInMessage(platformKey));
        }

        LiveSessionChecker.SessionState live = liveSessionState(platformKey,
                CookiesFileService.toCookieHeader(platformKey, content));
        if (live == LiveSessionChecker.SessionState.LOGGED_OUT) {
            return AuthResult.definitive(notLoggedInMessage(platformKey));
        }
        if (live == LiveSessionChecker.SessionState.LOGGED_IN || probeFile == null) {
            return new AuthResult(true, "Saved cookies successfully validated!");
        }
        return probeWithYtDlp(platformKey, probeFile);
    }

    /**
     * Determines the live session state for the given platform using the provided
     * cookie header.
     * 
     * @param platformKey  - The key identifying the platform
     * @param cookieHeader - The cookie header to use for the session check
     * @return The session state indicating whether the user is logged in or out
     */
    private static LiveSessionChecker.SessionState liveSessionState(String platformKey, String cookieHeader) {
        if ("tiktok".equalsIgnoreCase(platformKey)) {
            return checkTikTokPassportApi(cookieHeader)
                    ? LiveSessionChecker.SessionState.LOGGED_IN
                    : LiveSessionChecker.SessionState.LOGGED_OUT;
        }
        return LiveSessionChecker.check(platformKey, cookieHeader);
    }

    /**
     * Runs yt-dlp with the cookie file against the platform's test URL. Failures
     * that are not
     * about authentication (extractor changes, anti-bot, network) do not mean the
     * cookies are bad.
     * 
     * @param platformKey - The key identifying the platform
     * @param cookieFile  - The path to the cookie file to use with yt-dlp
     * @return The result of the authentication probe
     */
    private static AuthResult probeWithYtDlp(String platformKey, Path cookieFile) {
        String ytDlpPath = BinaryExtractor.getExtractedBinaryPath("yt-dlp");
        if (ytDlpPath == null) {
            return new AuthResult(false, "yt-dlp not found.");
        }

        String testUrl = TEST_URLS.getOrDefault(platformKey.toLowerCase(Locale.ROOT), "https://www.youtube.com");

        List<String> args = new ArrayList<>();
        args.add(ytDlpPath);
        args.add("--cookies");
        args.add(cookieFile.toAbsolutePath().toString());
        if ("youtube".equalsIgnoreCase(platformKey)) {
            args.add("--extractor-args");
            args.add(YtDlpService.YOUTUBE_EXTRACTOR_ARGS);
            addDenoRuntime(args);
        }
        args.add("--simulate");
        args.add("--get-title");
        args.add("--no-playlist");
        if (!"youtube".equalsIgnoreCase(platformKey)) {
            args.add("--no-warnings");
        }
        args.add(testUrl);

        ProcessBuilder pb = UserDirs.applyUserEnvironment(new ProcessBuilder(args));
        pb.redirectErrorStream(true);
        try {
            Process process = pb.start();
            startWatchdog(process);
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            int exitCode = process.waitFor();
            String fullLog = output.toString();
            String lowerLog = fullLog.toLowerCase(Locale.ROOT);

            if ("youtube".equalsIgnoreCase(platformKey) && lowerLog.contains("cookies are no longer valid")) {
                return AuthResult.definitive(notLoggedInMessage(platformKey));
            }

            if ("youtube".equalsIgnoreCase(platformKey) && hasYouTubeChallengeFailure(lowerLog)) {
                return new AuthResult(false,
                        LanguageConfig.getInstance().getString("dialog.auth_failed.youtube_challenge"));
            }

            if (exitCode == 0 && !fullLog.isBlank() && !lowerLog.contains("error:")) {
                return new AuthResult(true, "Saved cookies successfully validated!");
            }
            if (looksLikeAuthFailure(lowerLog)) {
                return new AuthResult(false, "Cookies expired or invalid.");
            }
            System.out
                    .println("[AuthVerificationService] yt-dlp probe inconclusive for " + platformKey + ": " + fullLog);
            return new AuthResult(true, "Saved cookies accepted (the platform probe was inconclusive).");
        } catch (Exception e) {
            return new AuthResult(false, "Error testing saved cookies: " + e.getMessage());
        }
    }

    /**
     * Determines whether the given log output indicates an authentication failure.
     * 
     * @param lowerLog - The log output from the authentication probe, converted to
     *                 lowercase for easier matching
     * @return True if the log indicates an authentication failure, false otherwise
     */
    private static boolean looksLikeAuthFailure(String lowerLog) {
        return lowerLog.contains("sign in") || lowerLog.contains("log in") || lowerLog.contains("login")
                || lowerLog.contains("unauthorized") || lowerLog.contains("401")
                || lowerLog.contains("confirm your age") || lowerLog.contains("cookies are no longer valid");
    }

    private static boolean hasYouTubeChallengeFailure(String lowerLog) {
        return lowerLog.contains("n challenge solving failed")
                || lowerLog.contains("signature solving failed")
                || (lowerLog.contains("[jsc]") && lowerLog.contains("error solving"));
    }

    /**
     * Creates a non-existing temp file path where yt-dlp can dump the cookie jar,
     * so browser-extracted cookies can be inspected for a logged-in session.
     *
     * @param platformKey - The platform being verified
     * @param browser     - The browser used for extraction
     * @return A path for the cookie dump, or null if it could not be prepared
     */
    private static Path prepareSessionDumpPath(String platformKey, String browser) {
        try {
            Path dir = COOKIE_CHECK_DIR;
            Files.createDirectories(dir);
            String safePlatform = (platformKey == null || platformKey.isBlank())
                    ? "platform"
                    : platformKey.replaceAll("[^a-zA-Z0-9]", "_");
            String safeBrowser = (browser == null || browser.isBlank())
                    ? "browser"
                    : browser.replaceAll("[^a-zA-Z0-9]", "_");
            Path file = dir.resolve(safePlatform + "_" + safeBrowser + "_" + System.currentTimeMillis() + ".txt");
            // yt-dlp rejects an existing empty file as a cookie source; the file must not
            // exist yet
            Files.deleteIfExists(file);
            return file;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Verifies against TikTok's account endpoint whether the cookie jar represents
     * an active, live logged-in session, detecting server-side logged-out tokens.
     *
     * @param cookieFilePath - Path to the Netscape cookie file
     * @return true if the account endpoint confirms an active user session
     */
    public static boolean verifyTikTokLiveSession(Path cookieFilePath) {
        if (cookieFilePath == null || !Files.exists(cookieFilePath)) {
            return false;
        }
        try {
            List<String> lines = Files.readAllLines(cookieFilePath, StandardCharsets.UTF_8);
            StringBuilder cookieHeader = new StringBuilder();
            for (String raw : lines) {
                String line = raw == null ? "" : raw.trim();
                if (line.isEmpty() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) {
                    continue;
                }
                String[] parts = line.split("\t");
                if (parts.length >= 7) {
                    String domain = parts[0].toLowerCase(Locale.ROOT);
                    if (domain.contains("tiktok.com")) {
                        String name = parts[5].trim();
                        String val = parts[6].trim();
                        if (!name.isEmpty() && !val.isEmpty()) {
                            if (cookieHeader.length() > 0)
                                cookieHeader.append("; ");
                            cookieHeader.append(name).append("=").append(val);
                        }
                    }
                }
            }
            if (cookieHeader.length() == 0) {
                return false;
            }
            return checkTikTokPassportApi(cookieHeader.toString());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Queries TikTok's passport account info API with the provided cookie header.
     *
     * @param cookieHeader - The formatted Cookie header string
     * @return true if the session is confirmed active and not expired/logged-out
     */
    public static boolean checkTikTokPassportApi(String cookieHeader) {
        // The endpoint answers inconsistently- only a repeated explicit expiry counts
        // as logged out
        for (int attempt = 0; attempt < 3; attempt++) {
            if (checkTikTokPassportOnce(cookieHeader)) {
                return true;
            }
            try {
                Thread.sleep(700L);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                return true;
            }
        }
        return false;
    }

    private static boolean checkTikTokPassportOnce(String cookieHeader) {
        try {
            URL url = new URL("https://www.tiktok.com/passport/web/account/info/");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36");
            conn.setRequestProperty("Referer", "https://www.tiktok.com/");
            conn.setRequestProperty("Cookie", cookieHeader);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);

            int code = conn.getResponseCode();
            // Non-200 is inconclusive (rate limit/anti-bot)- cookies were already checked
            // locally
            if (code != HttpURLConnection.HTTP_OK) {
                return true;
            }

            StringBuilder resp = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    resp.append(line);
                }
            }

            String body = resp.toString().toLowerCase(Locale.ROOT);
            System.out.println("[AuthVerificationService] TikTok passport status: " + body);

            if (body.contains("session_expired") || body.contains("session expired")
                    || body.contains("\"error_code\":13") || body.contains("\"error_code\": 13")
                    || body.contains("not login") || body.contains("not_login")) {
                return false;
            }

            if (body.contains("\"user_id\"") || body.contains("\"username\"")
                    || body.contains("\"mobile\"") || body.contains("\"email\"")
                    || body.contains("\"status\": 0") || body.contains("\"status\":0")) {
                return true;
            }

            // Unrecognized body (anti-bot/empty) is inconclusive, not a logout
            return true;
        } catch (Exception e) {
            System.out.println("[AuthVerificationService] TikTok passport check error: " + e.getMessage());
            return true;
        }
    }

    /**
     * Passes the Deno runtime explicitly to yt-dlp, which is required to solve
     * YouTube
     * challenges (GUI apps on macOS do not inherit the shell PATH).
     *
     * @param args - The yt-dlp argument list to modify
     */
    private static void addDenoRuntime(List<String> args) {
        String denoPath = new ToolPathService().getDenoPath();
        if (denoPath != null && !denoPath.isBlank()) {
            args.add("--js-runtimes");
            args.add("deno:" + denoPath);
        }
    }

    /**
     * Kills the process if it hangs, so the UI spinner never stays forever.
     *
     * @param process - The running yt-dlp process
     * @return a flag that becomes true if the process had to be killed
     */
    private static AtomicBoolean startWatchdog(Process process) {
        AtomicBoolean timedOut = new AtomicBoolean(false);
        Thread t = new Thread(() -> {
            try {
                if (!process.waitFor(PROCESS_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    timedOut.set(true);
                    process.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "auth-process-watchdog");
        t.setDaemon(true);
        t.start();
        return timedOut;
    }

    /**
     * Detects temporary server/network failures that are worth retrying.
     *
     * @param lowerLog - Lowercase yt-dlp output
     * @return true if the failure looks transient
     */
    private static boolean isTransientNetworkError(String lowerLog) {
        return lowerLog.contains("http error 5") || lowerLog.contains("timed out")
                || lowerLog.contains("connection reset") || lowerLog.contains("temporarily unavailable")
                || lowerLog.contains("remote end closed") || lowerLog.contains("http error 429");
    }

    /**
     * Builds a localized "no logged-in session" message for the given platform.
     *
     * @param platformKey - The platform key
     * @return Localized detail message
     */
    private static String notLoggedInMessage(String platformKey) {
        String platformName = platformDisplayName(platformKey);
        try {
            ResourceBundle msg = LanguageConfig.getInstance().getResources();
            if (msg != null && msg.containsKey("dialog.auth_failed.no_session")) {
                String pattern = msg.getString("dialog.auth_failed.no_session");
                if (pattern != null && !pattern.isBlank()) {
                    return pattern.replace("{0}", platformName);
                }
            }
        } catch (Exception ignored) {
        }
        return "Cookies were readable, but no active login session was detected for " + platformName
                + ". Make sure you are logged in to " + platformName + " and try again.";
    }

    /**
     * Returns a display-friendly name for a platform key.
     *
     * @param platformKey - The platform key
     * @return Display name
     */
    private static String platformDisplayName(String platformKey) {
        if (platformKey == null || platformKey.isBlank())
            return "platform";
        return switch (platformKey.trim().toLowerCase(Locale.ROOT)) {
            case "youtube" -> "YouTube";
            case "tiktok" -> "TikTok";
            case "vimeo" -> "Vimeo";
            case "soundcloud" -> "SoundCloud";
            case "instagram" -> "Instagram";
            case "facebook" -> "Facebook";
            case "twitter" -> "Twitter/X";
            default -> platformKey;
        };
    }

    /**
     * Record to encapsulate the result of an authentication verification attempt.
     *
     * @param authenticated - Indicates if the authentication was successful
     * @param message       - The message associated with the authentication result
     * @param retryable     - Whether repeating the check could change the outcome
     */
    public record AuthResult(boolean authenticated, String message, boolean retryable) {
        public AuthResult(boolean authenticated, String message) {
            this(authenticated, message, true);
        }

        static AuthResult definitive(String message) {
            return new AuthResult(false, message, false);
        }
    }
}