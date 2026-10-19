package org.natmp3.controller.services.validation;

import java.util.Set;

import org.natmp3.model.BrowserSpec;

/**
 * Utility class for detecting Chromium-based browsers and platform-specific behaviors.
 */
public class ChromiumDetector {

    /**
     * Set of known Chromium-based browser identifiers.
     */
    private static final Set<String> CHROMIUM_BROWSERS = Set.of(
        "chrome", "edge", "brave", "opera", "vivaldi", "chromium"
    );

    /**
     * Checks if the current operating system is Windows.
     * 
     * @return {@code true} if the current operating system is Windows, {@code false} otherwise
     */
    public static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    /**
     * Checks if the current operating system is macOS.
     * 
     * @return {@code true} if the current operating system is macOS, {@code false} otherwise
     */
    public static boolean isMac() {
        return System.getProperty("os.name").toLowerCase().contains("mac");
    }

    /**
     * Determines if the given browser name corresponds to a Chromium-based browser.
     * 
     * @param browserName - Name of the browser to check
     * @return {@code true} if the browser is Chromium-based, {@code false} otherwise
     */
    public static boolean isChromiumBased(String browserName) {
        if (browserName == null) return false;
        String normalized = BrowserSpec.name(browserName);
        return CHROMIUM_BROWSERS.stream().anyMatch(normalized::contains);
    }

    // /**
    //  * Determines if the given browser name corresponds to Safari.
    //  * 
    //  * @param browserName Name of the browser to check
    //  * @return {@code true} if the browser is Safari, {@code false} otherwise
    //  */
    // public static boolean isSafari(String browserName) {
    //     if (browserName == null) return false;
    //     String normalized = BrowserSpec.name(browserName);
    //     return normalized.contains("safari");
    // }

    /**
     * Determines if manual cookie checking is required based on the selected browser and operating system.
     * 
     * @param selectedBrowser - Name of the selected browser
     * @return {@code true} if manual cookie checking is required, {@code false} otherwise
     */
    public static boolean requiresManualCookieCheck(String selectedBrowser) {
        boolean isWindowsChromium = isWindows() && isChromiumBased(selectedBrowser);
        // boolean isMacSafari = isMac() && isSafari(selectedBrowser);

        return isWindowsChromium; //|| isMacSafari;
    }
}