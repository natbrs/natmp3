package org.natmp3.controller.services.preferences;

/**
 * Represents the update mode for the application.
 *
 * - MANUAL checks for updates and lets the user initiate the download.
 * - AUTO checks for and downloads updates automatically.
 * - DISABLED turns off update checks. Installation is always manual.
 */
public enum UpdateMode {
    MANUAL, AUTO, DISABLED
}
