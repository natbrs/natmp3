package org.natmp3.view.utils;

import java.io.IOException;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects the system theme (light or dark) for macOS, Windows, and Linux.
 * 
 * - Supports GNOME and KDE desktops on Linux.
 * - Uses system commands to query the current theme setting.
 * - Throws IOException if the theme cannot be determined.
 */
final class SystemThemeDetector {

    /**
     * Functional interface for running system commands.
     */
    @FunctionalInterface
    interface CommandRunner {
        String run(List<String> command) throws IOException, InterruptedException;
    }

    /**
     * The operating system name in lowercase.
     */
    private final String os;
    private final String desktop;
    private final CommandRunner commands;

    /**
     * Constructs a SystemThemeDetector with the default OS and desktop environment.
     */
    SystemThemeDetector() {
        this(System.getProperty("os.name", ""), System.getenv("XDG_CURRENT_DESKTOP"), SystemThemeDetector::runCommand);
    }

    /**
     * Constructs a SystemThemeDetector with the specified OS, desktop environment,
     * and command runner.
     * 
     * @param os       - The operating system name
     * @param desktop  - The desktop environment name
     * @param commands - The command runner to execute system commands
     */
    SystemThemeDetector(String os, String desktop, CommandRunner commands) {
        this.os = os.toLowerCase(Locale.ROOT);
        this.desktop = desktop == null ? "" : desktop.toLowerCase(Locale.ROOT);
        this.commands = commands;
    }

    /**
     * Determines if the system theme is dark.
     * 
     * @return true if the system theme is dark, false otherwise
     * @throws IOException          if the system theme cannot be determined
     * @throws InterruptedException if the command execution is interrupted
     */
    boolean isDark() throws IOException, InterruptedException {
        if (os.contains("mac") || os.contains("darwin")) {
            String settings = commands.run(List.of("defaults", "read", "-g"));
            Matcher style = Pattern.compile("\\bAppleInterfaceStyle\\s*=\\s*\"?([^\";]+)\"?\\s*;")
                    .matcher(settings);
            if (!style.find()) {
                return false;
            }
            String value = style.group(1).trim();
            if ("dark".equalsIgnoreCase(value)) {
                return true;
            }
            if ("light".equalsIgnoreCase(value)) {
                return false;
            }
            throw new IOException("Unrecognized macOS appearance");
        }
        if (os.contains("windows")) {
            String output = commands.run(List.of("reg", "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                    "/v", "AppsUseLightTheme"));
            Matcher value = Pattern.compile("(?i)\\bAppsUseLightTheme\\s+REG_DWORD\\s+0x([01])\\b")
                    .matcher(output);
            if (!value.find()) {
                throw new IOException("Windows application theme setting is unavailable");
            }
            return "0".equals(value.group(1));
        }
        if (os.contains("linux")) {
            return linuxTheme();
        }
        throw new IOException("System theme detection is not supported on " + os);
    }

    /**
     * Determines if the Linux system theme is dark.
     * 
     * @return true if the Linux system theme is dark, false otherwise
     * @throws IOException          if the Linux system theme cannot be determined
     * @throws InterruptedException if the command execution is interrupted
     */
    private boolean linuxTheme() throws IOException, InterruptedException {
        IOException failure;
        try {
            String output = commands.run(List.of("gdbus", "call", "--session", "--dest",
                    "org.freedesktop.portal.Desktop", "--object-path", "/org/freedesktop/portal/desktop",
                    "--method", "org.freedesktop.portal.Settings.Read",
                    "org.freedesktop.appearance", "color-scheme"));
            Matcher scheme = Pattern.compile("\\buint32\\s+([012])\\b").matcher(output);
            if (!scheme.find()) {
                throw new IOException("Invalid desktop appearance response");
            }
            if ("1".equals(scheme.group(1)))
                return true;
            if ("2".equals(scheme.group(1)))
                return false;
            failure = new IOException("Desktop appearance portal has no preference");
        } catch (IOException e) {
            failure = e;
        }
        if (desktop.contains("kde") || desktop.contains("plasma")) {
            try {
                return kdeTheme();
            } catch (IOException e) {
                failure.addSuppressed(e);
            }
        }
        try {
            String scheme = commands.run(List.of("gsettings", "get", "org.gnome.desktop.interface", "color-scheme"))
                    .toLowerCase(Locale.ROOT);
            if (scheme.contains("prefer-dark"))
                return true;
            if (scheme.contains("prefer-light"))
                return false;
            if (!scheme.contains("default"))
                throw new IOException("Unrecognized GNOME color scheme");
        } catch (IOException e) {
            failure.addSuppressed(e);
        }
        try {
            String theme = commands.run(List.of("gsettings", "get", "org.gnome.desktop.interface", "gtk-theme"))
                    .trim().toLowerCase(Locale.ROOT);
            if (theme.isEmpty())
                throw new IOException("Empty GTK theme");
            return theme.contains("dark");
        } catch (IOException e) {
            failure.addSuppressed(e);
        }
        try {
            return kdeTheme();
        } catch (IOException e) {
            failure.addSuppressed(e);
        }
        throw new IOException("Unable to determine Linux desktop theme", failure);
    }

    /**
     * Determines if the KDE system theme is dark.
     *
     * @return true if the KDE system theme is dark, false otherwise
     * @throws IOException          if the KDE system theme cannot be determined
     * @throws InterruptedException if the command execution is interrupted
     */
    private boolean kdeTheme() throws IOException, InterruptedException {
        IOException failure = new IOException("Unable to determine KDE color scheme");
        for (String command : List.of("kreadconfig6", "kreadconfig5")) {
            try {
                String theme = commands.run(List.of(command, "--file", "kdeglobals", "--group", "General",
                        "--key", "ColorScheme")).trim().toLowerCase(Locale.ROOT);
                if (theme.isEmpty())
                    throw new IOException("Empty KDE color scheme");
                return theme.contains("dark");
            } catch (IOException e) {
                failure.addSuppressed(e);
            }
        }
        throw failure;
    }

    /**
     * Runs a system command and returns its output as a string.
     *
     * @param command - The command to run
     * @return the output of the command
     * @throws IOException          if the command fails or times out
     * @throws InterruptedException if the command execution is interrupted
     */
    private static String runCommand(List<String> command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        try {
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                throw new IOException("Theme detection timed out: " + command.get(0));
            }
            byte[] output = process.getInputStream().readNBytes(16385);
            if (process.exitValue() != 0 || output.length > 16384) {
                throw new IOException("Theme detection failed: " + command.get(0));
            }
            return new String(output, Charset.defaultCharset());
        } finally {
            if (process.isAlive())
                process.destroyForcibly();
        }
    }
}
