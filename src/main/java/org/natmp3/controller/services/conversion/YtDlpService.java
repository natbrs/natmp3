package org.natmp3.controller.services.conversion;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.CookiesFileService;
import org.natmp3.controller.services.validation.ChromiumDetector;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.controller.services.validation.UrlValidator;
import org.natmp3.model.BrowserSpec;

/**
 * Service responsible for yt-dlp argument composition extensions.
 */
public class YtDlpService {

    public static final String YOUTUBE_EXTRACTOR_ARGS = "youtube:player_js_variant=tv";

    // Dependencies
    private final PreferencesService preferencesService;
    private final UrlValidator urlValidator;
    private final ToolPathService toolPathService = new ToolPathService();

    /**
     * Map of allowed domains for each supported platform. This is used to filter
     * cookies for authentication.
     */
    private static final Map<String, List<String>> PLATFORM_ALLOWED_DOMAINS = Map.of(
            "youtube",
            List.of("youtube.com", "youtu.be", "google.com", "googlevideo.com", "ytimg.com", "accounts.google.com"),
            "tiktok", List.of("tiktok.com", "tiktokv.com", "byteoversea.com", "ibytedtos.com"),
            "vimeo", List.of("vimeo.com"),
            "soundcloud", List.of("soundcloud.com"),
            "instagram", List.of("instagram.com"),
            "facebook", List.of("facebook.com", "fbcdn.net"),
            "twitter", List.of("twitter.com", "x.com", "twimg.com"));

    /**
     * Constructor for YtDlpService.
     * 
     * @param preferencesService - Service to access user preferences for platform
     *                           authentication.
     * @param urlValidator       - Service to validate and extract platform
     *                           information from URLs.
     */
    public YtDlpService(PreferencesService preferencesService, UrlValidator urlValidator) {
        this.preferencesService = preferencesService;
        this.urlValidator = urlValidator;
    }

    /**
     * Injects platform-scoped cookie file for the URL platform when auth is
     * enabled.
     * 
     * @param url  - URL to check for platform and auth
     * @param args - List of yt-dlp arguments to modify
     */
    public void injectPlatformAuthArgs(String url, List<String> args) {
        if (url == null || url.isBlank() || args == null)
            return;

        String platform = normalizePlatform(urlValidator.extractPlatformKey(url));
        if (platform == null || platform.isBlank())
            return;
        if (!PLATFORM_ALLOWED_DOMAINS.containsKey(platform))
            return;

        removeOptionWithValue(args, "--cookies");
        removeOptionWithValue(args, "--cookies-from-browser");

        String browser = preferencesService.getPlatformBrowser(platform);
        boolean hasBrowserConfigured = browser != null && !browser.isBlank()
                && !PreferencesService.BROWSER_NONE.equalsIgnoreCase(browser);

        File platformCookieFile = CookiesFileService.getCookieFile(platform);
        boolean hasCookieFile = platformCookieFile != null && platformCookieFile.exists()
                && platformCookieFile.length() > 0;
        args.add("--user-agent");
        args.add(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36");
        if (hasCookieFile && (!hasBrowserConfigured || "cookies_file".equalsIgnoreCase(browser)
                || ChromiumDetector.requiresManualCookieCheck(browser))) {
            args.add("--cookies");
            args.add(platformCookieFile.getAbsolutePath());
            System.out.println("[YtDlpService] Using dedicated cookie file: " + platformCookieFile.getAbsolutePath());
            return;
        }
        if (hasBrowserConfigured) {
            args.add("--cookies-from-browser");
            args.add(BrowserSpec.toYtDlpArgument(browser));
            System.out.println("[YtDlpService] Extracting cookies directly from browser: " + browser);
        }
    }

    /**
     * Injects platform-specific resilience arguments for yt-dlp based on the URL
     * platform.
     * 
     * @param url  - the URL to check for platform
     * @param args - the list of yt-dlp arguments to modify
     */
    public void injectPlatformResilienceArgs(String url, List<String> args) {
        if (url == null || url.isBlank() || args == null)
            return;

        String platform = urlValidator.extractPlatformKey(url);
        if (platform == null)
            return;

        if ("youtube".equalsIgnoreCase(platform)) {
            args.add("--extractor-retries");
            args.add("5");

            args.add("--extractor-args");
            args.add(YOUTUBE_EXTRACTOR_ARGS);

            String denoPath = toolPathService.getDenoPath();
            if (denoPath != null && !denoPath.isBlank()) {
                args.add("--js-runtimes");
                args.add("deno:" + denoPath);
            }
        } else if ("tiktok".equalsIgnoreCase(platform)) {
            removeOptionWithValue(args, "-f");
            removeOptionWithValue(args, "--format");
            args.add("--add-header");
            args.add("Referer:https://www.tiktok.com/");
            args.add("-f");
            args.add("b/bv*+ba/best");
            args.add("--no-check-formats");
            args.add("--retry-sleep");
            args.add("fragment:exp=1:20");
            args.add("--extractor-retries");
            args.add("5");
            args.add("--write-thumbnail");
            args.add("--convert-thumbnails");
            args.add("jpg");
        } else if ("vimeo".equalsIgnoreCase(platform)) {
            args.add("--extractor-retries");
            args.add("5");
            args.add("--referer");
            args.add("https://vimeo.com/");

            File cookieFile = CookiesFileService.getCookieFile("vimeo");
            String browser = preferencesService.getPlatformBrowser("vimeo");
            boolean hasAuth = (cookieFile != null && cookieFile.exists() && cookieFile.length() > 0)
                    || (browser != null && !browser.isBlank()
                            && !PreferencesService.BROWSER_NONE.equalsIgnoreCase(browser));

            if (hasAuth) {
                args.add("--extractor-args");
                args.add("vimeo:client=web");
            }
            args.add("--write-thumbnail");
            args.add("--convert-thumbnails");
            args.add("jpg");
        }
    }

    /**
     * Injects the arguments a metadata probe needs to see what the real download
     * will see:
     * the platform's cookies and, for YouTube, the same clients and JS runtime.
     *
     * @param url  - The media URL
     * @param args - The yt-dlp argument list to modify
     */
    public void injectProbeArgs(String url, List<String> args) {
        if (url == null || url.isBlank() || args == null)
            return;

        injectPlatformAuthArgs(url, args);

        String platform = normalizePlatform(urlValidator.extractPlatformKey(url));
        if ("youtube".equals(platform)) {
            injectPlatformResilienceArgs(url, args);
        }
    }

    /**
     * Removes an option and its associated value from the list of arguments.
     * 
     * @param args   - the list of arguments to modify
     * @param option - the option to remove along with its value
     */
    private void removeOptionWithValue(List<String> args, String option) {
        if (args == null || args.isEmpty() || option == null || option.isBlank())
            return;
        for (int i = 0; i < args.size(); i++) {
            if (option.equals(args.get(i))) {
                args.remove(i);
                if (i < args.size()) {
                    args.remove(i);
                }
                i--;
            }
        }
    }

    /**
     * Normalizes the platform string to a lowercase trimmed value, or null if
     * blank.
     * 
     * @param platform - the platform string to normalize
     * @return normalized platform string or null if blank
     */
    private String normalizePlatform(String platform) {
        if (platform == null || platform.isBlank())
            return null;
        return platform.trim().toLowerCase(Locale.ROOT);
    }
}