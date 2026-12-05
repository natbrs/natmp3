package org.natmp3.view.dialogs;

import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.CookiesFileService;
import org.natmp3.controller.services.validation.UrlValidator;
import org.natmp3.model.BrowserSpec;
import org.natmp3.view.utils.DialogUtils;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;

/**
 * Handles authentication error detection, log inspection, and auth-related
 * dialogs.
 */
public final class AuthDialog {
    private static final long ALERT_DEBOUNCE_MS = 45000L;
    private static final Map<String, Long> LAST_ALERT_TS = new ConcurrentHashMap<>();
    private static final Map<String, String> PENDING_AUTH = new ConcurrentHashMap<>();
    private static volatile Consumer<String> authSettingsCallback;

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private AuthDialog() {
    }

    /**
     * Sets a callback to be invoked when the user chooses to open authentication
     * settings from the auth issue dialog.
     * 
     * @param callback - The callback to be invoked when the user chooses to open
     *                 authentication settings
     */
    public static void setAuthSettingsCallback(Consumer<String> callback) {
        authSettingsCallback = callback;
    }

    /**
     * Checks if a log line indicates an authentication issue and shows a warning
     * dialog if needed.
     * 
     * @param line      - The log line to check for authentication issues
     * @param sourceUrl - The source URL associated with the log line
     * @param validator - The URL validator to extract platform keys
     */
    public static void notifyAuthIssueIfNeeded(String line, String sourceUrl, UrlValidator validator) {
        if (line == null || line.isBlank() || validator == null)
            return;
        String lower = line.toLowerCase(Locale.ROOT);
        if (!looksLikeAuthIssue(lower))
            return;
        String platformKey = extractPlatformKeyFromLine(lower);
        if (platformKey == null || platformKey.isBlank()) {
            platformKey = validator.extractPlatformKey(sourceUrl);
        }
        if (platformKey == null || platformKey.isBlank()) {
            System.err.println("[AuthDialog] Cannot identify platform for authentication issue: " + line);
            return;
        }
        PreferencesService preferencesService = new PreferencesService();
        String currentBrowser = preferencesService.getPlatformBrowser(platformKey);
        boolean transientTikTok = "tiktok".equals(platformKey);
        boolean hasBrowser = currentBrowser != null
                && !PreferencesService.BROWSER_NONE.equalsIgnoreCase(currentBrowser);
        System.out.println("[AuthDialog] Auth issue on " + platformKey + " (session kept): " + line);
        if (transientTikTok && (hasBrowser || CookiesFileService.getCookieFile(platformKey) != null)) {
            return;
        }
        if (sourceUrl != null && !sourceUrl.isBlank()) {
            PENDING_AUTH.put(sourceUrl.trim(), platformKey);
        }
    }

    /**
     * Presents the authentication issue dialog after a cell has been processed.
     * 
     * @param sourceUrl - The source URL associated with the pending authentication
     *                  issue
     */
    public static void presentAfterCell(String sourceUrl) {
        if (sourceUrl == null || sourceUrl.isBlank())
            return;
        String platformKey = PENDING_AUTH.remove(sourceUrl.trim());
        if (platformKey == null)
            return;
        long now = System.currentTimeMillis();
        Long last = LAST_ALERT_TS.get(platformKey);
        if (last != null && (now - last) < ALERT_DEBOUNCE_MS)
            return;
        LAST_ALERT_TS.put(platformKey, now);
        Platform.runLater(() -> showAuthIssueDialog(platformKey));
    }

    /**
     * Discards any pending authentication issue associated with the given source
     * URL.
     * 
     * @param sourceUrl - The source URL to discard
     */
    public static void discard(String sourceUrl) {
        if (sourceUrl != null && !sourceUrl.isBlank()) {
            PENDING_AUTH.remove(sourceUrl.trim());
        }
    }

    /**
     * Determines if a log line looks like an authentication issue based on known
     * patterns.
     * 
     * @param lower - The log line in lowercase
     * @return true if the log line indicates an authentication issue, false
     *         otherwise
     */
    static boolean looksLikeAuthIssue(String lower) {
        if (lower == null || lower.isBlank()) {
            return false;
        }
        if (lower.startsWith("warning:") || lower.contains("skipping client")) {
            return false;
        }
        if (lower.contains("unable to download video data")) {
            return false;
        }
        if (lower.contains("[errno 13]") || lower.contains("[errno 5]")
                || lower.contains("cannot write video metadata to json file")) {
            return false;
        }
        boolean needsLogin = lower.contains("error:")
                && (lower.contains("logged-in")
                        || lower.contains("logged in")
                        || lower.contains("provide account credentials")
                        || lower.contains("only works when logged"));
        boolean explicitAuthFailure = needsLogin
                || lower.contains("private video")
                || lower.contains("this video is private")
                || lower.contains("private track")
                || lower.contains("private account")
                || lower.contains("this post is private")
                || lower.contains("sign in")
                || lower.contains("login required")
                || lower.contains("log in")
                || lower.contains("confirm your age")
                || lower.contains("members-only")
                || lower.contains("only available to members")
                || lower.contains("permission denied")
                || lower.contains("the caller does not have permission")
                || (lower.contains("error:") && (lower.contains("401")
                        || lower.contains("403")
                        || lower.contains("unauthorized")
                        || lower.contains("forbidden")
                        || lower.contains("address is blocked")))
                || (lower.contains("[tiktok]") && lower.contains("unexpected response from webpage request"));
        if (explicitAuthFailure) {
            return true;
        }
        if (lower.contains("http error 404")) {
            return false;
        }
        boolean extractorTag = lower.contains("[youtube:tab]")
                || lower.contains("[soundcloud:set]")
                || lower.contains("[vimeo]");
        if (!extractorTag) {
            return false;
        }
        return lower.contains("error:")
                && (lower.contains("login") || lower.contains("logged") || lower.contains("sign in")
                        || lower.contains("private"));
    }

    /**
     * Extracts a platform key from a log line based on known patterns.
     * 
     * @param lower - The log line in lowercase
     * @return The platform key if recognized, null otherwise
     */
    private static String extractPlatformKeyFromLine(String lower) {
        if (lower.contains("[youtube"))
            return "youtube";
        if (lower.contains("[soundcloud"))
            return "soundcloud";
        if (lower.contains("[tiktok"))
            return "tiktok";
        if (lower.contains("[vimeo"))
            return "vimeo";
        if (lower.contains("[instagram"))
            return "instagram";
        if (lower.contains("[facebook") || lower.contains("[meta"))
            return "facebook";
        if (lower.contains("[twitter") || lower.contains("[x:"))
            return "twitter";
        return null;
    }

    /**
     * Shows a warning dialog indicating an authentication issue for a specific
     * platform.
     * 
     * @param platformKey - The key of the platform for which the authentication
     *                    issue occurred
     */
    private static void showAuthIssueDialog(String platformKey) {
        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        String platformLabel = platformLabelFor(platformKey, msg);

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(msg.getString("dialog.auth_issue.title"));
        alert.setHeaderText(msg.getString("dialog.auth_issue.header"));
        alert.setContentText(msg.getString("dialog.auth_issue.body").replace("{0}", platformLabel));

        ButtonType open = new ButtonType(msg.getString("dialog.auth_issue.open"), ButtonBar.ButtonData.OK_DONE);
        ButtonType later = new ButtonType(msg.getString("dialog.auth_issue.later"), ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(open, later);

        DialogUtils.applyTheme(alert);

        DialogUtils.showCenteredAlert(alert).ifPresent(type -> {
            if (type == open && authSettingsCallback != null) {
                authSettingsCallback.accept(platformKey);
            }
        });
    }

    /**
     * Shows a dialog indicating that authentication was successful for a specific
     * platform and browser.
     * 
     * @param platformLabel - The user-friendly label of the platform
     * @param browser       - The browser in which authentication was successful
     */
    public static void showAuthSuccessDialog(String platformLabel, String browser) {
        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        String title = msg.containsKey("dialog.auth_success.title")
                ? msg.getString("dialog.auth_success.title")
                : "Authentication Confirmed";

        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle(title);
            alert.setHeaderText(msg.containsKey("dialog.auth_success.header")
                    ? msg.getString("dialog.auth_success.header")
                    : "Session Detected!");
            String resolvedBrowserLabel = browserLabelFromValue(browser, msg);
            if (resolvedBrowserLabel == null || resolvedBrowserLabel.isBlank()) {
                resolvedBrowserLabel = browser;
            }
            String body = msg.containsKey("dialog.auth_success.body")
                    ? msg.getString("dialog.auth_success.body")
                            .replace("{0}", platformLabel)
                            .replace("{1}", resolvedBrowserLabel)
                    : "Authentication for " + platformLabel + " using the browser " + resolvedBrowserLabel
                            + " was successfully validated.";
            alert.setContentText(body);
            DialogUtils.applyTheme(alert);
            DialogUtils.showCenteredAlert(alert);
        });
    }

    /**
     * Shows a dialog indicating that authentication failed for a specific platform
     * and browser, including details.
     * 
     * @param platformLabel - The user-friendly label of the platform
     * @param browser       - The browser in which authentication was attempted
     * @param details       - Additional details about the authentication failure
     */
    public static void showAuthFailedDialog(String platformLabel, String browser, String details) {
        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        String title = msg.containsKey("dialog.auth_failed.title") ? msg.getString("dialog.auth_failed.title")
                : "Authentication Failed";
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle(title);
            alert.setHeaderText(
                    msg.containsKey("dialog.auth_failed.header") ? msg.getString("dialog.auth_failed.header")
                            : "Unable to Detect Active Session");
            alert.setContentText(msg.containsKey("dialog.auth_failed.body")
                    ? msg.getString("dialog.auth_failed.body").replace("{0}", platformLabel).replace("{1}", browser)
                            .replace("{2}", details)
                    : "Authentication failed for " + platformLabel + " in browser " + browser + ".\n\nDetails: "
                            + details);
            DialogUtils.applyTheme(alert);
            DialogUtils.showCenteredAlert(alert);
        });
    }

    /**
     * Maps known platform keys to their user-friendly labels for display in
     * dialogs.
     * 
     * @param key - The platform key to be converted to a user-friendly label
     * @param msg - The resource bundle containing localized strings
     * @return The user-friendly label for the platform key, or the key itself if
     *         not recognized
     */
    public static String platformLabelFor(String key, ResourceBundle msg) {
        return switch (key) {
            case "youtube" -> msg.getString("preferences.auth.platform.youtube");
            case "tiktok" -> msg.getString("preferences.auth.platform.tiktok");
            case "vimeo" -> msg.getString("preferences.auth.platform.vimeo");
            case "soundcloud" -> msg.getString("preferences.auth.platform.soundcloud");
            case "instagram" -> msg.getString("preferences.auth.platform.instagram");
            case "facebook" -> msg.getString("preferences.auth.platform.facebook");
            case "twitter" -> msg.getString("preferences.auth.platform.twitter");
            default -> key;
        };
    }

    /**
     * Returns the translated label of the browser based on its stored value. Custom
     * profiles are
     * labelled with their engine and directory name.
     * 
     * @param value - The stored browser value (e.g., "chrome", "firefox",
     *              "chromium:/path")
     * @param msg   - The resource bundle containing localized strings
     * @return The translated label of the browser, or "None" if not recognized
     */
    public static String browserLabelFromValue(String value, ResourceBundle msg) {
        if (BrowserSpec.isCustom(value)) {
            return customBrowserLabel(value, msg);
        }
        String v = value != null ? value.toLowerCase() : PreferencesService.BROWSER_NONE;
        return switch (v) {
            case "chrome" -> msg.getString("preferences.auth.browser.chrome");
            case "firefox" -> msg.getString("preferences.auth.browser.firefox");
            // case "safari" -> msg.getString("preferences.auth.browser.safari");
            case "brave" -> msg.getString("preferences.auth.browser.brave");
            case "edge" -> msg.getString("preferences.auth.browser.edge");
            case "opera" -> msg.getString("preferences.auth.browser.opera");
            case "vivaldi" -> msg.getString("preferences.auth.browser.vivaldi");
            case "opera-gx" -> msg.getString("preferences.auth.browser.opera-gx");
            case "librewolf" -> msg.getString("preferences.auth.browser.librewolf");
            case "arc" -> msg.getString("preferences.auth.browser.arc");
            case "chromium" -> msg.getString("preferences.auth.browser.chromium");
            default -> msg.getString("preferences.auth.browser.none");
        };
    }

    /**
     * Builds the label of a custom browser profile, e.g. "Firefox
     * (abcd.default-release)".
     * 
     * @param value - The custom browser value
     * @param msg   - The resource bundle containing localized strings
     * @return The label combining the engine name and the profile directory name
     */
    private static String customBrowserLabel(String value, ResourceBundle msg) {
        String engineLabel = BrowserSpec.customEngine(value)
                .map(engine -> msg.getString("preferences.auth.browser." + engine.ytDlpName()))
                .orElse(BrowserSpec.name(value));
        String directoryName = BrowserSpec.profilePath(value)
                .map(path -> path.getFileName() != null ? path.getFileName().toString() : path.toString())
                .orElse("");
        return directoryName.isBlank() ? engineLabel : engineLabel + " (" + directoryName + ")";
    }
}