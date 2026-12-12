package org.natmp3.config;

import java.io.File;

/*
 * AppConfig class to hold application-wide constants.
 */
public class AppConfig {
    public static final String DEFAULT_DOWNLOAD_DIR = getDownloadDir();
    public static final int WINDOW_WIDTH = 480;
    public static final int WINDOW_HEIGHT = 400;
    public static final String APP_TITLE = "NatMP3";
    public static final String APP_ICON_PATH = "/img/icons/natmp3.png";
    public static final String TRAY_ICON_PATH = "/img/icons/natmp3_tray.ico";

    /**
     * Returns the full version from the packaged application JAR, if available.
     */
    public static String getAppVersion() {
        return AppConfig.class.getPackage().getImplementationVersion();
    }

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

    /**
     * Defines the initial download directory for the application.
     * 
     * @return The absolute path to the initial download directory.
     */
    public static String getDownloadDir() {
        // Get the user's home directory
        String userHome = UserDirs.getUserHome();
        
        if (userHome != null && !userHome.isEmpty()) {
            File systemDownloads = UserDirs.getDownloadsFolder();
            
            // Create a subfolder named "NatMP3" inside the user's official Downloads folder
            File natMp3Dir = new File(systemDownloads, "NatMP3");
            
            // Ensure the folder physically exists on the computer
            if (!natMp3Dir.exists()) {
                UserDirs.mkdirsForUser(natMp3Dir);
            }
            
            return natMp3Dir.getAbsolutePath();
        }
        return "downloads";
    }

    /**
     * Defines the application directory based on the operating system.
     * 
     * @return The absolute path to the application directory.
     */
    public static String getAppDirectory() {
        String userHome = System.getProperty("user.home");
        String appData = System.getenv("APPDATA");
        
        File dir;
        if (appData != null && !appData.isEmpty()) {
            // On Windows, use the APPDATA directory for application data
            dir = new File(appData, "NatMP3");
        } else if (userHome != null && !userHome.isEmpty()) {
            // On Linux/macOS, use /home/username/.natmp3
            dir = new File(userHome, ".natmp3");
        } else {
            dir = new File("natmp3_data");
        }

        if (!dir.exists()) {
            dir.mkdirs();
        }

        return dir.getAbsolutePath();
    }
}