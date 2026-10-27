package org.natmp3.controller.services.preferences;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.natmp3.controller.storage.AuthPreferencesRepository;
import org.natmp3.model.BrowserEngine;
import org.natmp3.model.BrowserProfile;
import org.natmp3.model.BrowserSpec;

/**
 * Manages the browsers added manually by the user from local profile
 * directories.
 */
public class CustomBrowserService {

    public enum AddStatus {
        ADDED, INVALID_PROFILE, DUPLICATE
    }

    /**
     * Outcome of an attempt to add a custom browser.
     *
     * @param status  - Whether the browser was added, and why not otherwise
     * @param profile - The added browser (null unless status is ADDED)
     */
    public record AddResult(AddStatus status, BrowserProfile profile) {
    }

    private final BrowserProfileValidator validator;
    private final AuthPreferencesRepository repository;

    /**
     * Creates the service with default collaborators.
     */
    public CustomBrowserService() {
        this(new BrowserProfileValidator(), new AuthPreferencesRepository());
    }

    /**
     * Creates the service with the given collaborators.
     * 
     * @param validator  - Validates profile directories
     * @param repository - Persists the custom browser list
     */
    public CustomBrowserService(BrowserProfileValidator validator, AuthPreferencesRepository repository) {
        this.validator = validator;
        this.repository = repository;
    }

    /**
     * Captures the stored custom browsers so they can be restored later.
     *
     * @return A copy of the stored custom browser values
     */
    public List<String> snapshot() {
        return new ArrayList<>(repository.loadCustomBrowsers());
    }

    /**
     * Replaces the stored custom browsers with a previously captured list.
     *
     * @param values - The custom browser values to store
     */
    public void restore(List<String> values) {
        repository.saveCustomBrowsers(values == null ? List.of() : values);
    }

    /**
     * Lists the custom browsers stored by the user.
     * 
     * @return The custom browsers, in insertion order
     */
    public List<BrowserProfile> list() {
        List<BrowserProfile> profiles = new ArrayList<>();
        for (String value : repository.loadCustomBrowsers()) {
            Optional<BrowserEngine> engine = BrowserSpec.customEngine(value);
            Optional<Path> directory = BrowserSpec.profilePath(value);
            if (engine.isPresent() && directory.isPresent()) {
                profiles.add(new BrowserProfile(value, engine.get(), directory.get(), true));
            }
        }
        return profiles;
    }

    /**
     * Validates and stores a browser profile directory.
     * 
     * @param directory - The profile directory chosen by the user
     * @return The result of the operation
     */
    public AddResult add(Path directory) {
        Optional<BrowserEngine> engine = validator.detectEngine(directory);
        if (engine.isEmpty()) {
            return new AddResult(AddStatus.INVALID_PROFILE, null);
        }
        BrowserProfile profile = BrowserProfile.custom(engine.get(), directory);
        List<String> values = new ArrayList<>(repository.loadCustomBrowsers());
        if (values.contains(profile.value())) {
            return new AddResult(AddStatus.DUPLICATE, null);
        }
        values.add(profile.value());
        repository.saveCustomBrowsers(values);
        return new AddResult(AddStatus.ADDED, profile);
    }

    /**
     * Removes a custom browser from the stored list.
     * 
     * @param value - The custom browser value to remove
     * @return true if the browser was stored and has been removed
     */
    public boolean remove(String value) {
        List<String> values = new ArrayList<>(repository.loadCustomBrowsers());
        boolean removed = values.remove(value);
        if (removed) {
            repository.saveCustomBrowsers(values);
        }
        return removed;
    }
}
