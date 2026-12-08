package org.natmp3.config;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Resolves the real (non-root) user's home directory, even when the app is
 * launched through sudo, where java's user.home points to root's home.
 */
public final class UserDirs {

    private UserDirs() {
    }

    // Private directory permissions for user-specific cache directories.
    private static final Set<PosixFilePermission> PRIVATE_DIRECTORY_PERMISSIONS = PosixFilePermissions
            .fromString("rwx------");

    /**
     * Determines whether the current operating system is Windows.
     *
     * @return true for Windows
     */
    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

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
     * Returns the home directory of the interactive user, even when running as root
     * through sudo.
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
     * Creates and validates the per-user temporary cache for bundled binaries.
     *
     * @param osFolder   platform resource directory
     * @param archFolder architecture resource directory
     * @return the private cache directory
     * @throws IOException if the cache cannot be created or used
     */
    static Path getBinaryCacheDirectory(String osFolder, String archFolder) throws IOException {
        String tempDirectory = System.getProperty("java.io.tmpdir");
        if (tempDirectory == null || tempDirectory.isBlank()) {
            throw new IOException("java.io.tmpdir is not configured");
        }

        String home = getUserHome();
        String userKey = userIdentifier(home == null ? System.getProperty("user.name", "unknown") : home);
        Path directory = Path.of(tempDirectory).toAbsolutePath().normalize().resolve(
                "natmp3_" + userKey + "_" + osFolder + "_" + archFolder);
        try {
            Files.createDirectory(directory, PosixFilePermissions.asFileAttribute(PRIVATE_DIRECTORY_PERMISSIONS));
        } catch (UnsupportedOperationException e) {
            try {
                Files.createDirectory(directory);
            } catch (FileAlreadyExistsException ignored) {
                // Validate the existing directory below.
            }
        } catch (FileAlreadyExistsException ignored) {
            // Validate the existing directory below.
        }

        if (Files.isSymbolicLink(directory) || !Files.isDirectory(directory)) {
            throw new IOException("Binary cache path is not a regular directory: " + directory);
        }
        try {
            Files.setPosixFilePermissions(directory, PRIVATE_DIRECTORY_PERMISSIONS);
        } catch (UnsupportedOperationException ignored) {
            // Windows permissions are inherited from the temporary directory.
        }
        if (!Files.isWritable(directory)) {
            throw new IOException("Binary cache directory is not writable: " + directory);
        }
        return directory;
    }

    /**
     * Generates a user-specific identifier by hashing the provided value.
     * 
     * @param value the value to hash
     * @return a 16-character hexadecimal identifier
     * @throws IOException if SHA-256 is unavailable
     */
    private static String userIdentifier(String value) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8))).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is unavailable", e);
        }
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
     * Creates the directory and, when running as root via sudo, hands ownership of
     * the
     * newly created folders back to the invoking user so they can write without
     * elevation.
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
     * When running as root through sudo, points the child process at the invoking
     * user's
     * home so tools like yt-dlp read that user's browser profile (cookies) instead
     * of root's.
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
     * @return the sudo-invoking user name when running as root through sudo,
     *         otherwise null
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