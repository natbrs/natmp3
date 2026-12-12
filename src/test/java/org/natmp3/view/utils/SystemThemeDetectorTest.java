package org.natmp3.view.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * Unit tests for the SystemThemeDetector class.
 */
public class SystemThemeDetectorTest {
    private SystemThemeDetector detector(String os, String desktop, Map<String, String> responses) {
        return new SystemThemeDetector(os, desktop, command -> {
            String result = responses.get(String.join(" ", command));
            if (result == null) throw new IOException("Command unavailable: " + command.get(0));
            return result;
        });
    }

    /**
     * Tests detection of Windows and Mac system theme settings.
     */
    @Test
    public void detectsWindowsAndMacSystemSettings() throws Exception {
        String reg = "reg query HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize /v AppsUseLightTheme";
        assertTrue(detector("Windows 11", "", Map.of(reg, "AppsUseLightTheme REG_DWORD 0x0")).isDark());
        assertFalse(detector("Windows 11", "", Map.of(reg, "AppsUseLightTheme REG_DWORD 0x1")).isDark());
        assertThrows(IOException.class, () -> detector("Windows 11", "", Map.of(reg, "unknown")).isDark());
        assertTrue(detector("Mac OS X", "", Map.of("defaults read -g", "{ AppleInterfaceStyle = Dark;\n}")).isDark());
        assertFalse(detector("Mac OS X", "", Map.of("defaults read -g", "{\n  Other = 1;\n}")).isDark());
    }

    /**
     * Tests detection of Linux system theme settings using portal and desktop fallbacks.
     */
    @Test
    public void detectsLinuxPortalAndDesktopFallbacks() throws Exception {
        String portal = String.join(" ", List.of("gdbus", "call", "--session", "--dest",
                "org.freedesktop.portal.Desktop", "--object-path", "/org/freedesktop/portal/desktop",
                "--method", "org.freedesktop.portal.Settings.Read", "org.freedesktop.appearance", "color-scheme"));
        String scheme = "gsettings get org.gnome.desktop.interface color-scheme";
        String gtk = "gsettings get org.gnome.desktop.interface gtk-theme";
        String kde = "kreadconfig6 --file kdeglobals --group General --key ColorScheme";
        assertTrue(detector("Linux", "GNOME", Map.of(portal, "(<uint32 1>,)")).isDark());
        assertFalse(detector("Linux", "GNOME", Map.of(portal, "(<uint32 2>,)", gtk, "'Adwaita-dark'")).isDark());
        assertTrue(detector("Linux", "GNOME", Map.of(scheme, "'default'", gtk, "'Adwaita-dark'")).isDark());
        assertFalse(detector("Linux", "GNOME", Map.of(scheme, "'prefer-light'", gtk, "'Adwaita-dark'")).isDark());
        assertTrue(detector("Linux", "KDE", Map.of(kde, "BreezeDark", gtk, "'Adwaita'")).isDark());
        assertThrows(IOException.class, () -> detector("Linux", "", Map.of()).isDark());
    }
}
