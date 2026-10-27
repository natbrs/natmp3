package org.natmp3.controller.services.preferences;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.natmp3.controller.services.validation.ChromiumDetector;
import org.natmp3.controller.services.validation.CookiesFileService;

/**
 * Orchestrates the authentication settings: which browser is linked to each
 * platform, the
 * verification of a newly chosen browser and the changes staged until the user
 * applies them.
 */
public class AuthSetupController {

    public enum LinkStatus {
        AUTHENTICATED, FAILED, INVALID_COOKIES, MANUAL_COOKIES_REQUIRED, CANCELLED
    }

    /**
     * Result of linking a browser to a platform.
     *
     * @param status  - What happened
     * @param message - Failure details from the verification (may be null)
     */
    public record LinkOutcome(LinkStatus status, String message) {
        static LinkOutcome of(LinkStatus status) {
            return new LinkOutcome(status, null);
        }
    }

    private static final long SESSION_RECHECK_MILLIS = TimeUnit.HOURS.toMillis(12);
    private static final int STATUS_CHECK_ATTEMPTS = 3;

    private final PreferencesService preferencesService;
    private final BrowserDetectionService detectionService;
    private final CustomBrowserService customBrowserService;

    private final Map<String, String> pendingBrowsers = new ConcurrentHashMap<>();
    private final Map<String, String> pendingCookiesToSave = new ConcurrentHashMap<>();
    private final Set<String> pendingCookiesToDelete = ConcurrentHashMap.newKeySet();
    private final Map<String, String> validationTokens = new ConcurrentHashMap<>();
    private final Map<String, String> originalBrowsers = new LinkedHashMap<>();
    private final Map<String, String> originalCookies = new LinkedHashMap<>();
    private final Set<String> originalCookiesUnreadable = ConcurrentHashMap.newKeySet();
    private List<String> originalCustomBrowsers = List.of();

    /**
     * Creates the controller with default services.
     * 
     * @param preferencesService - Reads and writes the saved preferences
     */
    public AuthSetupController(PreferencesService preferencesService) {
        this(preferencesService, new BrowserDetectionService(), new CustomBrowserService());
    }

    /**
     * Creates the controller with the given services.
     * 
     * @param preferencesService   - Reads and writes the saved preferences
     * @param detectionService     - Scans the system for installed browsers
     * @param customBrowserService - Manages user-added browsers
     */
    public AuthSetupController(PreferencesService preferencesService, BrowserDetectionService detectionService,
            CustomBrowserService customBrowserService) {
        this.preferencesService = preferencesService;
        this.detectionService = detectionService;
        this.customBrowserService = customBrowserService;
        loadSavedBrowsers();
        captureOriginalState();
    }

    public List<String> platformKeys() {
        return PreferencesService.PLATFORM_KEYS;
    }

    /**
     * Gets the browser staged for a platform.
     * 
     * @param platformKey - The platform key
     * @return The browser value, or "none"
     */
    public String browserFor(String platformKey) {
        return pendingBrowsers.getOrDefault(platformKey, PreferencesService.BROWSER_NONE);
    }

    public boolean isLinked(String platformKey) {
        return !PreferencesService.BROWSER_NONE.equalsIgnoreCase(browserFor(platformKey));
    }

    /**
     * Opens a browser-selection session for a platform.
     * 
     * @param platformKey - The platform key
     * @return The picker controller
     */
    public BrowserPickerController newPicker(String platformKey) {
        return new BrowserPickerController(platformKey, browserFor(platformKey), detectionService,
                customBrowserService, this::releaseBrowser);
    }

    /**
     * Verifies a browser session for a platform and, when valid, stages it as the
     * platform's browser.
     * 
     * @param platformKey  - The platform key
     * @param browserValue - The browser value to link
     * @return A future with the outcome; CANCELLED when superseded by a newer
     *         change
     */
    public CompletableFuture<LinkOutcome> link(String platformKey, String browserValue) {
        String token = newToken(platformKey);
        boolean hasSavedCookies = hasUsableSavedCookies(platformKey, browserValue);

        return AuthVerificationService.verifyBrowserAuth(platformKey, browserValue)
                .thenCompose(result -> {
                    if (!isCurrent(platformKey, token)) {
                        return CompletableFuture.completedFuture(LinkOutcome.of(LinkStatus.CANCELLED));
                    }
                    if (result.authenticated()) {
                        return CompletableFuture.completedFuture(accept(platformKey, browserValue, token, true));
                    }
                    if (hasSavedCookies) {
                        return AuthVerificationService.verifySavedCookiesAuth(platformKey).thenApply(cookieResult -> {
                            if (!isCurrent(platformKey, token)) {
                                return LinkOutcome.of(LinkStatus.CANCELLED);
                            }
                            if (cookieResult.authenticated()) {
                                return accept(platformKey, browserValue, token, false);
                            }
                            return finish(platformKey, token,
                                    new LinkOutcome(LinkStatus.FAILED, cookieResult.message()));
                        });
                    }
                    LinkOutcome outcome = ChromiumDetector.requiresManualCookieCheck(browserValue)
                            ? LinkOutcome.of(LinkStatus.MANUAL_COOKIES_REQUIRED)
                            : new LinkOutcome(LinkStatus.FAILED, result.message());
                    return CompletableFuture.completedFuture(finish(platformKey, token, outcome));
                })
                .exceptionally(error -> finish(platformKey, token,
                        new LinkOutcome(LinkStatus.FAILED, error.getMessage())));
    }

    /**
     * Validates cookies pasted by the user and, when they hold a logged-in session,
     * stages them.
     * 
     * @param platformKey  - The platform key
     * @param browserValue - The browser the cookies were exported from
     * @param rawCookies   - The pasted cookie content
     * @return A future with the outcome
     */
    public CompletableFuture<LinkOutcome> submitManualCookies(String platformKey, String browserValue,
            String rawCookies) {
        String token = newToken(platformKey);
        return AuthVerificationService.verifyCookieContent(platformKey, rawCookies)
                .thenApply(result -> {
                    if (!isCurrent(platformKey, token)) {
                        return LinkOutcome.of(LinkStatus.CANCELLED);
                    }
                    if (!result.authenticated()) {
                        return finish(platformKey, token,
                                new LinkOutcome(LinkStatus.INVALID_COOKIES, result.message()));
                    }
                    pendingCookiesToSave.put(platformKey, rawCookies);
                    pendingCookiesToDelete.remove(platformKey);
                    pendingBrowsers.put(platformKey, browserValue);
                    return finish(platformKey, token, LinkOutcome.of(LinkStatus.AUTHENTICATED));
                })
                .exceptionally(error -> finish(platformKey, token,
                        new LinkOutcome(LinkStatus.FAILED, error.getMessage())));
    }

    /**
     * Unlinks the browser from a platform and schedules its saved cookies for
     * deletion.
     * 
     * @param platformKey - The platform key
     */
    public void unlink(String platformKey) {
        validationTokens.remove(platformKey);
        pendingBrowsers.put(platformKey, PreferencesService.BROWSER_NONE);
        pendingCookiesToDelete.add(platformKey);
        pendingCookiesToSave.remove(platformKey);
    }

    /**
     * Unlinks every platform, as when restoring the default preferences.
     */
    public void restoreDefaults() {
        for (String key : platformKeys()) {
            unlink(key);
        }
    }

    /**
     * A platform whose linked browser no longer holds a logged-in session.
     */
    public record LoggedOutSession(String platformKey, String browser, String message) {
    }

    /**
     * Checks, one platform at a time, whether the linked browsers still hold a
     * logged-in session.
     * Results are reported from a background thread and dropped if the platform
     * changed meanwhile.
     * A confirmed logout resets the platform immediately.
     * 
     * @param onResult    - Receives the platform key and whether its session is
     *                    authenticated
     * @param onLoggedOut - Receives the platforms that were confirmed logged out
     *                    and were reset
     */
    public void validateLinkedSessions(BiConsumer<String, Boolean> onResult, Consumer<LoggedOutSession> onLoggedOut) {
        Map<String, String> toValidate = new LinkedHashMap<>();
        for (String key : platformKeys()) {
            if (isLinked(key)) {
                toValidate.put(key, browserFor(key));
            }
        }
        if (toValidate.isEmpty()) {
            return;
        }

        // Sequential with retries: parallel reads of the same browser cookie DB and
        // transient 5xx cause false negatives
        Thread worker = new Thread(() -> toValidate.forEach((platformKey, browser) -> {
            var result = checkSession(platformKey, browser);
            if (!browser.equals(browserFor(platformKey)) || isLinking(platformKey)) {
                return;
            }
            if (!result.authenticated() && !result.retryable()) {
                // Confirmed logout: reset the platform right away instead of only hiding the
                // check icon
                unlink(platformKey);
                preferencesService.setPlatformBrowser(platformKey, PreferencesService.BROWSER_NONE);
                CookiesFileService.deleteCookies(platformKey);
                pendingCookiesToDelete.remove(platformKey);
                onLoggedOut.accept(new LoggedOutSession(platformKey, browser, result.message()));
                return;
            }
            onResult.accept(platformKey, result.authenticated());
        }), "auth-status-validation");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Captures the saved state when the dialog opens, so Cancel can undo even what
     * Apply persisted.
     */
    private void captureOriginalState() {
        originalBrowsers.clear();
        originalBrowsers.putAll(preferencesService.getPlatformBrowsers());

        originalCookies.clear();
        originalCookiesUnreadable.clear();
        for (String key : platformKeys()) {
            File file = CookiesFileService.getCookieFile(key);
            if (file == null || !file.exists()) {
                continue;
            }
            try {
                originalCookies.put(key, Files.readString(file.toPath(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                originalCookiesUnreadable.add(key);
                System.err
                        .println("[AuthSetupController] Could not snapshot cookies for " + key + ": " + e.getMessage());
            }
        }

        originalCustomBrowsers = customBrowserService.snapshot();
    }

    /**
     * Reverts everything done since the dialog opened, including changes already
     * persisted by the Apply action.
     * 
     * Apply: linked browsers, saved cookies and the custom browser list.
     */
    public void restoreOriginal() {
        cancelPending();

        customBrowserService.restore(originalCustomBrowsers);

        for (String key : platformKeys()) {
            if (originalCookiesUnreadable.contains(key)) {
                continue;
            }
            String original = originalCookies.get(key);
            if (original != null) {
                CookiesFileService.saveCookies(key, original);
            } else {
                CookiesFileService.deleteCookies(key);
            }
        }

        preferencesService.setPlatformBrowsers(new LinkedHashMap<>(originalBrowsers));
        loadSavedBrowsers();
    }

    /**
     * Tells whether a verification started by the user is still running for the
     * platform.
     * 
     * @param platformKey - The platform key
     * @return true if a verification is in flight
     */
    public boolean isLinking(String platformKey) {
        return validationTokens.containsKey(platformKey);
    }

    /**
     * Discards the staged changes and ignores the results of verifications still
     * running.
     */
    public void cancelPending() {
        validationTokens.clear();
        pendingCookiesToDelete.clear();
        pendingCookiesToSave.clear();
        loadSavedBrowsers();
    }

    /**
     * Persists the staged changes.
     */
    public void apply() {
        validationTokens.clear();
        for (String platformKey : pendingCookiesToDelete) {
            CookiesFileService.deleteCookies(platformKey);
        }
        for (Map.Entry<String, String> entry : pendingCookiesToSave.entrySet()) {
            CookiesFileService.saveCookies(entry.getKey(), entry.getValue());
        }
        pendingCookiesToDelete.clear();
        pendingCookiesToSave.clear();
        preferencesService.setPlatformBrowsers(new LinkedHashMap<>(pendingBrowsers));
    }

    /**
     * Skips the authentication setup, clearing every saved browser.
     */
    public void skipSetup() {
        cancelPending();
        preferencesService.clearAuthBrowsersToNone();
        preferencesService.markFirstRunAuthSetupCompleted();
    }

    /**
     * Completes the authentication setup process, marking it as finished in the
     * preferences.
     */
    public void completeSetup() {
        preferencesService.markFirstRunAuthSetupCompleted();
    }

    /**
     * Loads the saved browsers from the preferences into the pending state.
     */
    private void loadSavedBrowsers() {
        pendingBrowsers.clear();
        pendingBrowsers.putAll(preferencesService.getPlatformBrowsers());
        for (String key : platformKeys()) {
            pendingBrowsers.putIfAbsent(key, PreferencesService.BROWSER_NONE);
        }
    }

    /**
     * Unlinks every platform using a custom browser that was just deleted.
     * 
     * @param browserValue - The removed custom browser value
     */
    private void releaseBrowser(String browserValue) {
        for (String key : platformKeys()) {
            if (browserValue.equals(browserFor(key))) {
                unlink(key);
            }
        }
    }

    /**
     * Checks the authentication session for the given platform and browser.
     * 
     * @param platformKey - The key identifying the platform to check.
     * @param browser     - The browser to check the authentication session for.
     * @return The result of the authentication check.
     */
    private AuthVerificationService.AuthResult checkSession(String platformKey, String browser) {
        AuthVerificationService.AuthResult last = new AuthVerificationService.AuthResult(false, "", true);
        for (int attempt = 0; attempt < STATUS_CHECK_ATTEMPTS; attempt++) {
            try {
                var result = AuthVerificationService
                        .verifyBrowserAuthCached(platformKey, browser, SESSION_RECHECK_MILLIS).join();
                // Saved cookies only back up an inconclusive read; a confirmed logout must not
                // be masked by them
                if (!result.authenticated() && result.retryable()
                        && !ChromiumDetector.requiresManualCookieCheck(browser)) {
                    var saved = AuthVerificationService.verifySavedCookiesAuth(platformKey).join();
                    if (saved.authenticated()) {
                        result = saved;
                    }
                }
                last = result;
                // A confirmed state will not change by retrying
                if (result.authenticated() || !result.retryable()) {
                    return result;
                }
            } catch (Exception ignored) {
            }
        }
        return last;
    }

    /**
     * Generates a new validation token for the specified platform key.
     * 
     * @param platformKey - The key identifying the platform for which to generate a
     *                    new validation token.
     * @return The newly generated validation token.
     */
    private String newToken(String platformKey) {
        String token = UUID.randomUUID().toString();
        validationTokens.put(platformKey, token);
        return token;
    }

    /**
     * Checks if the provided token is the current valid token for the specified
     * platform key.
     * 
     * @param platformKey - The key identifying the platform to check.
     * @param token       - The token to verify.
     * @return True if the token is the current valid token for the platform key,
     *         false otherwise.
     */
    private boolean isCurrent(String platformKey, String token) {
        return token.equals(validationTokens.get(platformKey));
    }

    /**
     * Finalizes the authentication process for the specified platform key and
     * token, returning the given outcome.
     * 
     * @param platformKey - The key identifying the platform for which to finalize
     *                    authentication.
     * @param token       - The validation token associated with the authentication
     *                    session.
     * @param outcome     - The outcome to return after finalizing the
     *                    authentication.
     * @return The provided outcome.
     */
    private LinkOutcome finish(String platformKey, String token, LinkOutcome outcome) {
        validationTokens.remove(platformKey, token);
        return outcome;
    }

    /**
     * Accepts the authentication for the specified platform key and browser value,
     * handling live browser sessions and cookie management.
     * 
     * @param platformKey        - The key identifying the platform for which to
     *                           accept authentication.
     * @param browserValue       - The browser value associated with the
     *                           authentication session.
     * @param token              - The validation token associated with the
     *                           authentication session.
     * @param liveBrowserSession - Indicates whether the authentication is based on
     *                           a live browser session.
     * @return The outcome of the authentication acceptance.
     */
    private LinkOutcome accept(String platformKey, String browserValue, String token, boolean liveBrowserSession) {
        pendingBrowsers.put(platformKey, browserValue);
        if (liveBrowserSession) {
            pendingCookiesToDelete.add(platformKey);
            pendingCookiesToSave.remove(platformKey);
        } else {
            pendingCookiesToDelete.remove(platformKey);
        }
        return finish(platformKey, token, LinkOutcome.of(LinkStatus.AUTHENTICATED));
    }

    /**
     * Checks whether a saved (or staged) cookie file can stand in for a failed
     * browser read.
     * Chromium browsers on Windows never do: the user must paste fresh cookies,
     * since a leftover
     * file may belong to a session that no longer exists.
     * 
     * @param platformKey  - The key identifying the platform for which to check
     *                     saved cookies.
     * @param browserValue - The browser value associated with the authentication
     *                     session.
     * @return True if there are usable saved cookies for the specified platform and
     *         browser, false otherwise.
     */
    private boolean hasUsableSavedCookies(String platformKey, String browserValue) {
        if (ChromiumDetector.requiresManualCookieCheck(browserValue)) {
            return false;
        }
        File existingCookieFile = CookiesFileService.getCookieFile(platformKey);
        boolean onDisk = existingCookieFile != null && existingCookieFile.exists() && existingCookieFile.length() > 0
                && !pendingCookiesToDelete.contains(platformKey);
        return onDisk || pendingCookiesToSave.containsKey(platformKey);
    }
}