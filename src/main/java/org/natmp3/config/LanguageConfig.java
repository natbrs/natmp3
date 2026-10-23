package org.natmp3.config;

import java.util.Locale;
import java.util.ResourceBundle;

import org.natmp3.controller.services.preferences.PreferencesHelper;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

/**
 * LanguageConfig manages the application's language settings and resource bundles.
 */
public class LanguageConfig {
    private static final LanguageConfig instance = new LanguageConfig();
    private static final String BUNDLE_BASE_NAME = "i18n.msg";

    private final ObjectProperty<ResourceBundle> resources = new SimpleObjectProperty<>();
    private String currentLanguageCode = "auto";
    
    /*
     * Private constructor to prevent instantiation.
     */
    private LanguageConfig() {
        setLanguage("auto");
    }

    /**
     * Returns the singleton instance of LanguageConfig.
     * 
     * @return LanguageConfig instance
     */
    public static LanguageConfig getInstance() {
        return instance;
    }

    /**
     * Sets the application's language based on the provided language code.
     * If the language code is "auto" or not supported, it will resolve to the system default language.
     *
     * @param langCode - Language code to set (e.g., "en", "pt", "auto")
     */
    public void setLanguage(String langCode) {
        if (langCode == null || langCode.isBlank()) {
            langCode = "auto";
        }
        
        this.currentLanguageCode = langCode.toLowerCase();
        String effectiveCode = PreferencesHelper.resolveEffectiveLanguage(this.currentLanguageCode);
        
        Locale locale = new Locale(effectiveCode);
        resources.set(ResourceBundle.getBundle(BUNDLE_BASE_NAME, locale));
    }

    /**
     * Sets the application's language based on the provided Locale.
     * If the locale is null or the language is not supported, it will resolve to the system default language.
     *
     * @param locale - Locale to set the language from
     */
    public void setLanguage(Locale locale) {
        if (locale != null) {
            String code = locale.getLanguage().toLowerCase();
            setLanguage(PreferencesHelper.isSupportedLanguage(code) ? code : "en");
        } else {
            setLanguage("auto");
        }
    }

    /**
     * Returns the current language code set in the application.
     *
     * @return Current language code (e.g., "en", "pt", "auto")
     */
    public String getCurrentLanguageCode() {
        return currentLanguageCode;
    }

    // Getters and Setters
    public ResourceBundle getResources() { return resources.get(); }
    public ObjectProperty<ResourceBundle> resourcesProperty() { return resources; }
    public String getString(String key) { return resources.get().getString(key); }
}