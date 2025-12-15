package com.example.config;

import java.util.Locale;
import java.util.ResourceBundle;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

/*
 * LanguageConfig manages the application's language settings and resource bundles.
 */
public class LanguageConfig {
    private static final LanguageConfig instance = new LanguageConfig();
    private final ObjectProperty<ResourceBundle> resources = new SimpleObjectProperty<>();
    
    /*
     * Private constructor to prevent instantiation.
     */
    private LanguageConfig() {
        // Get system default locale
        Locale systemLocale = Locale.getDefault();
        setLanguage(systemLocale);
    }

    // Getters and Setters
    public static LanguageConfig getInstance() { return instance; }
    public void setLanguage(Locale locale) { resources.set(ResourceBundle.getBundle("i18n.msg", locale)); }
    public ResourceBundle getResources() { return resources.get(); }
    public ObjectProperty<ResourceBundle> resourcesProperty() { return resources; }
    public String getString(String key) { return resources.get().getString(key); }
}