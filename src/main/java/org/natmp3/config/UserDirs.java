package org.natmp3.config;

import java.io.File;
import java.nio.file.Files;
import java.util.*;

/**
 * Resolves the real (non-root) user's home directory, even when the app is
 * launched through sudo, where java's user.home points to root's home.
 */
public final class UserDirs {

    private UserDirs() {}

    /**
     * Determines whether the current operating system is macOS.
     *
     * @return true for macOS or Darwin
     */
    public static boolean isMac() {
        return isMac(System.getProperty("os.name", ""));
    }

    /**
     * Determines whether the given operating system string represents macOS.
     *
     * @param os - The operating system name
     * @return true for macOS or Darwin
     */
    static boolean isMac(String os) {
        String normalized = os.toLowerCase(Locale.ROOT);
        return normalized.contains("mac") || normalized.contains("darwin");
    }

    /**
     * Returns the home directory of the interactive user, even when running as root through sudo.
     * 
     * @return the home directory of the interactive user
     */
    public static String getUserHome() {
        String home = System.getProperty("user.home");
        String sudoUser = System.getenv("SUDO_USER");
        boolean rootHome = home == null || home.isBlank() || home.equals("/root") || home.equals("/var/root");

        if (sudoUser != null && !sudoUser.isBlank() && !"root".equals(sudoUser) && rootHome) {
            File candidate = new File(isMac() ? "/Users" : "/home", sudoUser);
            if (candidate.isDirectory()) {
                return candidate.getAbsolutePath();
            }
        }
        return home;
    }

    /**
     * Returns the user's Downloads folder, honoring localized names on Linux
     * (XDG_DOWNLOAD_DIR in ~/.config/user-dirs.dirs). Falls back to "Downloads".
     * 
     * @return the Downloads folder of the interactive user
     */
    public static File getDownloadsFolder() {
        String home = getUserHome();
        File fallback = new File(home, "Downloads");
        if (System.getProperty("os.name", "").toLowerCase().contains("linux")) {
            File cfg = new File(home, ".config/user-dirs.dirs");
            if (cfg.isFile()) {
                try {
                    for (String line : Files.readAllLines(cfg.toPath())) {
                        line = line.trim();
                        if (line.startsWith("XDG_DOWNLOAD_DIR=")) {
                            String v = line.substring("XDG_DOWNLOAD_DIR=".length()).trim();
                            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                                v = v.substring(1, v.length() - 1);
                            }
                            v = v.replace("$HOME", home);
                            if (!v.isBlank() && !v.equals(home)) {
                                return new File(v);
                            }
                        }
                    }
                } catch (Exception ignored) {
                    // use the fallback below
                }
            }
        }
        return fallback;
    }

    /**
     * Creates the directory and, when running as root via sudo, hands ownership of the
     * newly created folders back to the invoking user so they can write without elevation.
     * 
     * @param dir directory to create
     */
    public static void mkdirsForUser(File dir) {
        if (dir.exists()) {
            return;
        }
        List<File> created = new ArrayList<>();
        for (File f = dir; f != null && !f.exists(); f = f.getParentFile()) {
            created.add(f);
        }
        dir.mkdirs();
        String user = getSudoUser();
        if (user == null) {
            return;
        }
        for (File f : created) {
            if (f.exists()) {
                try {
                    new ProcessBuilder("chown", user, f.getAbsolutePath()).start().waitFor();
                } catch (Exception ignored) {
                    // ownership is best-effort
                }
            }
        }
    }

    /**
     * When running as root through sudo, points the child process at the invoking user's
     * home so tools like yt-dlp read that user's browser profile (cookies) instead of root's.
     * 
     * @param pb - The process builder to adjust
     * @return the same builder
     */
    public static ProcessBuilder applyUserEnvironment(ProcessBuilder pb) {
        if (getSudoUser() == null) {
            return pb;
        }
        String home = getUserHome();
        if (home == null || home.isBlank()) {
            return pb;
        }
        Map<String, String> env = pb.environment();
        env.put("HOME", home);
        env.put("XDG_CONFIG_HOME", home + "/.config");
        env.put("XDG_DATA_HOME", home + "/.local/share");
        env.put("XDG_CACHE_HOME", home + "/.cache");
        env.remove("XDG_RUNTIME_DIR");
        return pb;
    }

    /**
     * Returns the username of the user who invoked sudo, if applicable.
     * 
     * @return the sudo-invoking user name when running as root through sudo, otherwise null
     */
    public static String getSudoUser() {
        String sudoUser = System.getenv("SUDO_USER");
        if (sudoUser != null && !sudoUser.isBlank() && !"root".equals(sudoUser)
                && "root".equals(System.getProperty("user.name"))) {
            return sudoUser;
        }
        return null;
    }
}