package org.natmp3.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PortableShortcutTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    /**
     * Verifies that the portable shortcut installation works correctly for paths containing special characters.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void installsShortcutWithSpecialChars() throws Exception {
        Assume.assumeFalse(System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win"));
        Path app = folder.getRoot().toPath().resolve("NatMP3 % \" $ ` \\");
        Files.createDirectories(app.resolve("bin"));
        Files.createDirectories(app.resolve("lib"));
        Path launcher = app.resolve("bin").resolve("NatMP3");
        Files.writeString(launcher, "#!/bin/sh\nexit 0\n");
        Files.setPosixFilePermissions(launcher, Set.of(PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        Path icon = app.resolve("lib").resolve("NatMP3.png");
        Files.writeString(icon, "icon");
        Path script = app.resolve("install-shortcut.sh");
        Files.copy(Path.of(".github", "scripts", "install-portable-shortcut.sh"), script,
                StandardCopyOption.REPLACE_EXISTING);
        Path appLink = folder.getRoot().toPath().resolve("app-link");
        Files.createSymbolicLink(appLink, app.toAbsolutePath());
        Path data = folder.getRoot().toPath().resolve("data");
        ProcessBuilder builder = new ProcessBuilder("sh", appLink.resolve("install-shortcut.sh").toString())
                .redirectErrorStream(true);
        builder.environment().put("XDG_DATA_HOME", data.toString());
        Process process = builder.start();
        assertTrue("shortcut installation timed out", process.waitFor(20, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(output, 0, process.exitValue());
        String desktop = Files.readString(data.resolve("applications").resolve("org.natmp3.NatMP3.desktop"));
        String escapedLauncher = launcher.toRealPath().toString().replace("\\", "\\\\\\\\")
                .replace("\"", "\\\\\"").replace("$", "\\\\$").replace("`", "\\\\`").replace("%", "%%");
        assertTrue(desktop, desktop.contains("Exec=\"" + escapedLauncher + "\"\n"));
        assertTrue(desktop, desktop.contains("Icon=" + icon.toRealPath().toString().replace("\\", "\\\\") + "\n"));
        assertTrue(desktop, desktop.contains("Categories=AudioVideo;Audio;\n"));
    }
}
