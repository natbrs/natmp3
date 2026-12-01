package org.natmp3.controller.services.preferences;

/**
 * NotificationMode defines the different modes for user notifications.
 */
public enum NotificationMode {
    DISABLED, ALWAYS, TRAY_ONLY;

    /**
     * Determines if a notification should be shown based on the current mode and tray status.
     * 
     * @param inTray - Whether the notification is in the system tray
     * @return true if a notification should be shown, false otherwise
     */
    public boolean shouldNotify(boolean inTray) {
        return this == ALWAYS || (this == TRAY_ONLY && inTray);
    }
}
