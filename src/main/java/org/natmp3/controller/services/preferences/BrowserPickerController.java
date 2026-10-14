package org.natmp3.controller.services.preferences;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import org.natmp3.controller.services.preferences.CustomBrowserService.AddResult;
import org.natmp3.controller.services.preferences.CustomBrowserService.AddStatus;
import org.natmp3.model.BrowserProfile;

/**
 * Holds the state of one browser-selection session for a platform and orchestrates the services
 * behind it. It knows nothing about the UI toolkit; the view only renders it and forwards events.
 */
public class BrowserPickerController {

    public enum Action { SAVE, UNLINK, CANCEL }

    /**
     * The user's final choice when the picker closes.
     *
     * @param action       - What the user decided to do
     * @param browserValue - The selected browser value (only meaningful for SAVE)
     */
    public record Decision(Action action, String browserValue) {
    }

    private final String platformKey;
    private final String boundValue;
    private final CustomBrowserService customBrowserService;
    private final Consumer<String> onCustomBrowserRemoved;
    private final List<BrowserProfile> detected;

    private String selectedValue;
    private Decision decision = new Decision(Action.CANCEL, null);

    /**
     * Creates a picker session.
     * 
     * @param platformKey            - The platform being configured
     * @param boundValue             - The browser currently linked to the platform
     * @param detectionService       - Scans the system for installed browsers
     * @param customBrowserService   - Manages user-added browsers
     * @param onCustomBrowserRemoved - Notified when a custom browser is deleted
     */
    public BrowserPickerController(String platformKey, String boundValue,
            BrowserDetectionService detectionService, CustomBrowserService customBrowserService,
            Consumer<String> onCustomBrowserRemoved) {
        this.platformKey = platformKey;
        this.boundValue = boundValue == null ? PreferencesService.BROWSER_NONE : boundValue;
        this.customBrowserService = customBrowserService;
        this.onCustomBrowserRemoved = onCustomBrowserRemoved;
        this.detected = detectionService.detectInstalled();
        this.selectedValue = isLinked() ? this.boundValue : null;
    }

    /**
     * Returns the platform key associated with this browser picker session.
     * 
     * @return The platform key
     */
    public String platformKey() {
        return platformKey;
    }

    /**
     * Returns the list of detected browsers on the system.
     * 
     * @return The list of detected browsers
     */
    public List<BrowserProfile> detectedBrowsers() {
        return detected;
    }

    /**
     * Returns the list of custom browsers added by the user.
     * 
     * @return The list of custom browsers
     */
    public List<BrowserProfile> customBrowsers() {
        return customBrowserService.list();
    }

    /**
     * Returns the currently selected browser value.
     * 
     * @return The selected browser value
     */
    public String selectedValue() {
        return selectedValue;
    }

    /**
     * Selects a browser value.
     * 
     * @param value - The browser value to select
     */
    public void select(String value) {
        this.selectedValue = value;
    }

    /**
     * Determines whether the current selection can be saved.
     * 
     * @return True if the selection can be saved, false otherwise
     */
    public boolean canSave() {
        return selectedValue != null && !PreferencesService.BROWSER_NONE.equalsIgnoreCase(selectedValue);
    }

    /**
     * Determines whether the current platform can be unlinked from its browser.
     * 
     * @return True if the platform can be unlinked, false otherwise
     */
    public boolean canUnlink() {
        return isLinked();
    }

    /**
     * Adds a custom browser from a profile directory and selects it when valid.
     * 
     * @param directory - The directory chosen by the user
     * @return The result of the operation
     */
    public AddResult addCustomBrowser(Path directory) {
        AddResult result = customBrowserService.add(directory);
        if (result.status() == AddStatus.ADDED) {
            selectedValue = result.profile().value();
        }
        return result;
    }

    /**
     * Deletes a custom browser, clearing the selection if it was selected.
     * 
     * @param value - The custom browser value
     */
    public void removeCustomBrowser(String value) {
        if (!customBrowserService.remove(value)) {
            return;
        }
        if (value.equals(selectedValue)) {
            selectedValue = null;
        }
        if (onCustomBrowserRemoved != null) {
            onCustomBrowserRemoved.accept(value);
        }
    }
    
    /**
     * Saves the current selection as the chosen browser.
     */
    public void save() {
        if (canSave()) {
            decision = new Decision(Action.SAVE, selectedValue);
        }
    }

    /**
     * Unlinks the current platform from its browser.
     */
    public void unlink() {
        decision = new Decision(Action.UNLINK, PreferencesService.BROWSER_NONE);
    }

    /**
     * Returns the decision made by the user in the browser picker.
     * 
     * @return The user's decision
     */
    public Decision decision() {
        return decision;
    }

    /**
     * Determines whether the current platform is linked to a browser.
     * 
     * @return True if the platform is linked, false otherwise
     */
    private boolean isLinked() {
        return !PreferencesService.BROWSER_NONE.equalsIgnoreCase(boundValue);
    }
}
