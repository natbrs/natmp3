package org.natmp3.view.utils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.natmp3.config.UserDirs;

/*
 * Utility class for performing OS-specific file actions such as revealing a file
 */
public final class OsActions {
    /*
     * Private constructor to prevent instantiation
     */
    private OsActions() {}

    /*
     * Runs the macOS "open" command; when the app runs as root via sudo, it is
     * executed as the invoking user so it reaches that user's GUI session.
     * 
     * @param command - The command and its arguments to be executed on macOS.
     * @throws Exception If an error occurs while trying to execute the command.
     */
    private static void startMac(String... command) throws Exception {
        String sudoUser = UserDirs.getSudoUser();
        if (sudoUser != null) {
            List<String> cmd = new ArrayList<>(List.of("sudo", "-u", sudoUser));
            cmd.addAll(List.of(command));
            new ProcessBuilder(cmd).start();
        } else {
            new ProcessBuilder(command).start();
        }
    }

    /**
     * Reveals the given file in the system's file manager.
     * 
     * @param file The file to be revealed.
     * @throws Exception If an error occurs while trying to reveal the file.
     */
    public static void revealInFileManager(File file) throws Exception {
        if (file == null) return;
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            if (file.isDirectory()) {
                new ProcessBuilder("explorer.exe", file.getAbsolutePath()).start();
            } else {
                String canonicalPath = file.getCanonicalFile().getAbsolutePath();
                new ProcessBuilder("explorer.exe", "/select,", canonicalPath).start();
            }
        } else if (os.contains("mac")) {
            startMac("open", "-R", file.getAbsolutePath());
        } else if (os.contains("nix") || os.contains("nux")) {
            new ProcessBuilder("xdg-open", file.getParentFile().getAbsolutePath()).start();
        } else {
            throw new UnsupportedOperationException("Unsupported system: " + os);
        }
    }

    /**
     * Opens the given file with the default application associated with its file type.
     * 
     * @param file The file to be opened.
     * @throws Exception If an error occurs while trying to open the file.
     */
    public static void openFile(File file) throws Exception {
        if (file == null) return;
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            String winPath = file.getAbsolutePath().replace("/", "\\");
            new ProcessBuilder("cmd.exe", "/c", "start", "", winPath).start();
        } else if (os.contains("mac")) {
            startMac("open", file.getAbsolutePath());
        } else if (os.contains("nix") || os.contains("nux")) {
            new ProcessBuilder("xdg-open", file.getAbsolutePath()).start();
        } else {
            throw new UnsupportedOperationException("Unsupported system: " + os);
        }
    }

    /**
     * Opens a folder in the system's file manager.
     *
     * @param folder The folder to open.
     * @throws Exception If opening fails.
     */
    public static void openFolder(File folder) throws Exception {
        if (folder == null) throw new IllegalArgumentException("folder == null");
        if (!folder.exists()) throw new IllegalArgumentException("Folder does not exist: " + folder.getAbsolutePath());
        if (!folder.isDirectory()) folder = folder.getParentFile();
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            String winPath = folder.getAbsolutePath().replace("/", "\\");
            new ProcessBuilder("explorer.exe", "\"" + winPath + "\"").start();
        } else if (os.contains("mac")) {
            startMac("open", folder.getAbsolutePath());
        } else if (os.contains("nix") || os.contains("nux")) {
            new ProcessBuilder("xdg-open", folder.getAbsolutePath()).start();
        } else {
            throw new UnsupportedOperationException("Unsupported system: " + os);
        }
    }
}