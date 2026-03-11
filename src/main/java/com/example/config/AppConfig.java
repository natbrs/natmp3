package com.example.config;

/*
 * AppConfig class to hold application-wide constants.
 */
public class AppConfig {
    public static final String DEFAULT_DOWNLOAD_DIR = "downloads";
    public static final int WINDOW_WIDTH = 480;
    public static final int WINDOW_HEIGHT = 400;
    public static final String APP_TITLE = "NatMP3";

    /**
     * Delay in milliseconds before the convert button becomes active.
     */
    public static final int CONVERT_BUTTON_DELAY_MS = 2000;

    /**
     * Array of CSS file paths to be applied to the application scene.
     */
    public static final String[] CSS_FILES = {
        "/styles/base.css",
        "/styles/buttons.css",
        "/styles/metadata.css",
        "/styles/filterbar.css",
        "/styles/listview.css",
        "/styles/dialogs.css",
        "/styles/combo-popup.css"
    };
}