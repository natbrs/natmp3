package org.natmp3.controller.services.validation;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.natmp3.config.BinaryExtractor;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * ToolPathService class loads and validates paths for ffmpeg and yt-dlp.
 */
public class ToolPathService {

    /**
     * Indicates if the current operating system is Windows or MacOs.
     */
    private static final boolean IS_WINDOWS = System.getProperty("os.name", "")
            .toLowerCase()
            .contains("win");
    private static final boolean IS_MAC = System.getProperty("os.name", "")
            .toLowerCase()
            .contains("mac");

    private volatile String ffmpegPath;
    private volatile String ytDlpPath;
    private volatile String denoPath;

    /**
     * Constructor that loads tool paths from application.properties or uses defaults if not specified.
     */
    public ToolPathService() {
        Properties props = new Properties();
        try (InputStream in = ToolPathService.class.getResourceAsStream("/application.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (Exception ignored) {}

        String ffProp = props.getProperty("ffmpeg.path");
        this.ffmpegPath = (ffProp != null && !ffProp.isBlank()) ? ffProp.trim() : null;

        String ytProp = props.getProperty("yt-dlp.path");
        this.ytDlpPath = (ytProp != null && !ytProp.isBlank()) ? ytProp.trim() : null;

        String denoProp = props.getProperty("deno.path");
        this.denoPath = (denoProp != null && !denoProp.isBlank()) ? denoProp.trim() : null;
    }

    /**
     * Returns the active path for a tool: explicit config → system detection → bundled binary
     * 
     * @param toolName - The name of the tool (e.g., "ffmpeg" or "yt-dlp")
     * @return the resolved path to the tool, or null if not found
     */ 
    private String resolveEffectivePath(String toolName) {
        String explicit;
        if (toolName.startsWith("ffmpeg") || toolName.equals("ffprobe")) {
            explicit = ffmpegPath;
        } else if (toolName.equals("deno")) {
            explicit = denoPath;
        } else {
            explicit = ytDlpPath;
        }

        if (explicit != null && !explicit.isBlank()) {
            File f = new File(explicit);
            if (f.exists() && f.isFile() && f.canExecute()) return explicit;
        }
        String detected = detectExecutablePath(toolName);
        if (detected != null) return detected;
        String bundled = BinaryExtractor.getExtractedBinaryPath(toolName);
        if (bundled != null && toolName.equals("ffmpeg")) {
            BinaryExtractor.getExtractedBinaryPath("ffprobe");
        }
        if (bundled != null && new File(bundled).canExecute()) return bundled;
        return null;
    }

    /**
     * Checks the status of ffmpeg by trying to execute it and parsing the version from the output.
     * 
     * @param explicitPath - The specific path
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    private ToolStatus checkFfmpegStatus(String explicitPath) {
        String cmd = (explicitPath != null && !explicitPath.isBlank()) ? explicitPath : "ffmpeg";

        String firstLine = runAndReadFirstLine(new String[]{ cmd, "-version" });
        if (firstLine == null) return ToolStatus.NOT_FOUND;

        String ffprobeCmd = resolveSiblingTool(cmd, "ffprobe");
        String ffprobeLine = runAndReadFirstLine(new String[]{ ffprobeCmd, "-version" });
        if (ffprobeLine == null) return ToolStatus.NOT_FOUND;

        Matcher m = Pattern.compile("ffmpeg\\s+version\\s+([0-9]+)\\.(\\d+)").matcher(firstLine.toLowerCase());
        if (m.find()) {
            try {
                int major = Integer.parseInt(m.group(1));
                if (major < 5) return ToolStatus.OUTDATED;
            } catch (NumberFormatException ignored) {}
        }
        return ToolStatus.OK;
    }

    /**
     * Resolves the path of a sibling tool located in the same directory as the given ffmpeg command.
     * 
     * @param ffmpegCmd - The path to the ffmpeg executable
     * @param sibling - The name of the sibling tool (e.g., "ffprobe")
     * @return the absolute path to the sibling tool if found, otherwise the original sibling name
     */
    private String resolveSiblingTool(String ffmpegCmd, String sibling) {
        File f = new File(ffmpegCmd);
        if (f.isAbsolute() || ffmpegCmd.contains(File.separator)) {
            File dir = f.getParentFile();
            if (dir != null) {
                if (f.getName().contains("ffmpeg")) {
                    File matching = new File(dir, f.getName().replace("ffmpeg", sibling));
                    if (matching.isFile()) return matching.getAbsolutePath();
                }
                return new File(dir, IS_WINDOWS ? sibling + ".exe" : sibling).getAbsolutePath();
            }
        }
        return sibling;
    }

    /**
     * Returns the ffprobe path, located next to the effective ffmpeg when possible.
     *
     * @return the path to ffprobe
     */
    public String getFfprobePath() {
        return getFfprobePath(getFfmpegPath());
    }

    /**
     * Returns the ffprobe path based on the given ffmpeg path.
     *
     * @param ffmpegPath - The path to the ffmpeg executable
     * @return the path to ffprobe
     */
    public String getFfprobePath(String ffmpegPath) {
        return resolveSiblingTool(ffmpegPath, "ffprobe");
    }

    /**
     * Checks that ffprobe can be executed.
     *
     * @return OK or NOT_FOUND
     */
    public ToolStatus getFfprobeStatus() {
        return runAndReadFirstLine(new String[]{ getFfprobePath(), "-version" }) == null
                ? ToolStatus.NOT_FOUND : ToolStatus.OK;
    }

    /**
     * Checks the status of yt-dlp by trying to execute it and parsing the version date from the output.
     * 
     * @param explicitPath - The specific path
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    private ToolStatus checkYtDlpStatus(String explicitPath) {
        String cmd = (explicitPath != null && !explicitPath.isBlank()) ? explicitPath : "yt-dlp";

        String firstLine = runAndReadFirstLine(new String[]{ cmd, "--version" });
        if (firstLine == null) return ToolStatus.NOT_FOUND;

        Matcher m = Pattern.compile("(\\d{4}\\.\\d{2}\\.\\d{2})").matcher(firstLine.trim());
        if (m.find()) {
            try {
                String versionStr = m.group(1);
                LocalDate versionDate = LocalDate.parse(versionStr.replace('.', '-'));
                LocalDate minDate = LocalDate.of(2023, 1, 1);
                if (versionDate.isBefore(minDate)) {
                    return ToolStatus.OUTDATED;
                }
            } catch (Exception ignored) {}
        }
        return ToolStatus.OK;
    }

    /**
     * Checks the status of Deno by trying to execute it and parsing the version from the output.
     * 
     * @param explicitPath - The specific path
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    private ToolStatus checkDenoStatus(String explicitPath) {
        String cmd = (explicitPath != null && !explicitPath.isBlank()) ? explicitPath : "deno";

        String firstLine = runAndReadFirstLine(new String[]{ cmd, "--version" });
        if (firstLine == null) return ToolStatus.NOT_FOUND;

        // Check for version number in the format "deno 1.34.0" or similar
        Matcher m = Pattern.compile("deno\\s+([0-9]+)\\.").matcher(firstLine.toLowerCase());
        if (m.find()) {
            try {
                int major = Integer.parseInt(m.group(1));
                if (major < 1) return ToolStatus.OUTDATED;
            } catch (NumberFormatException ignored) {}
        }
        return ToolStatus.OK;
    }

    /**
     * Attempts to detect the full path of an executable by running "which"/"where" or searching in known directories.
     * 
     * @param exeName - The name of the executable to find (e.g. "yt-dlp")
     * @return the detected path, or null if not found
     */
    private String detectExecutablePath(String exeName) {
        String fullName = IS_WINDOWS ? exeName + ".exe" : exeName;

        try {
            String[] cmd = IS_WINDOWS ? new String[]{ "where", exeName } : new String[]{ "which", exeName };
            String line = runAndReadFirstLine(cmd);
            if (line != null && !line.isBlank()) {
                File foundFile = new File(line.trim());
                if (foundFile.exists() && foundFile.isFile()) {
                    return foundFile.getAbsolutePath();
                }
            }
        } catch (Exception ignored) {}

        List<Path> knownLocations = getKnownLocations(fullName);
        for (Path candidate : knownLocations) {
            File file = candidate.toFile();
            if (file.exists() && file.isFile() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }

        return null;
    }

    /**
     * Return a list of known locations for the given executable based on OS and common installation paths.
     * 
     * @param executableName - The name of the executable (e.g., "yt-dlp" or "ffmpeg")
     * @return List of Paths where the executable might be located
     */
    private List<Path> getKnownLocations(String executableName) {
        List<Path> locations = new ArrayList<>();
        String userHome = System.getProperty("user.home", "");

        if (IS_MAC) {
            locations.add(Paths.get("/opt/homebrew/bin", executableName));
            locations.add(Paths.get("/usr/local/bin", executableName));

            Path pythonBase = Paths.get(userHome, "Library", "Python");
            addPythonSubfolderExecutables(pythonBase, "bin", executableName, locations);

            locations.add(Paths.get(userHome, ".local", "bin", executableName));
            locations.add(Paths.get(userHome, ".deno", "bin", executableName));

            locations.add(Paths.get(userHome, "miniforge3", "bin", executableName));
            locations.add(Paths.get(userHome, "miniconda3", "bin", executableName));
            locations.add(Paths.get(userHome, "anaconda3", "bin", executableName));
            locations.add(Paths.get(userHome, "opt", "miniforge3", "bin", executableName));
            locations.add(Paths.get(userHome, "opt", "anaconda3", "bin", executableName));
        } else if (IS_WINDOWS) {
            String appData = System.getenv("APPDATA");
            if (appData != null) {
                Path pythonAppData = Paths.get(appData, "Python");
                addPythonSubfolderExecutables(pythonAppData, "Scripts", executableName, locations);
            }

            String localAppData = System.getenv("LOCALAPPDATA");
            if (localAppData != null) {
                Path pythonLocalAppData = Paths.get(localAppData, "Programs", "Python");
                addPythonSubfolderExecutables(pythonLocalAppData, "Scripts", executableName, locations);
                locations.add(Paths.get(localAppData, "Microsoft", "WinGet", "Links", executableName));
            }
            locations.add(Paths.get(userHome, ".deno", "bin", executableName)); 
        } else {
            locations.add(Paths.get("/usr/bin", executableName));
            locations.add(Paths.get("/usr/local/bin", executableName));

            locations.add(Paths.get(userHome, ".local", "bin", executableName));
            locations.add(Paths.get(userHome, ".deno", "bin", executableName));

            Path pythonLinuxLib = Paths.get(userHome, ".local", "lib");
            addPythonSubfolderExecutables(pythonLinuxLib, "bin", executableName, locations);

            locations.add(Paths.get("/var/lib/flatpak/exports/bin", executableName));
            locations.add(Paths.get(userHome, ".local", "share", "flatpak", "exports", "bin", executableName));
            locations.add(Paths.get("/snap/bin", executableName));

            locations.add(Paths.get(userHome, "miniforge3", "bin", executableName));
            locations.add(Paths.get(userHome, "miniconda3", "bin", executableName));
            locations.add(Paths.get(userHome, "anaconda3", "bin", executableName));
        }

        return locations;
    }

    /**
     * Dynamically scans Python version subfolders (e.g., Python/3.9/bin or Python/Python311/Scripts)
     * 
     * @param basePythonDir - The base directory where Python versions are installed
     * @param binSubfolder - The subfolder name where executables are located (e.g., "bin" or "Scripts")
     * @param executableName - The name of the executable to look for (e.g., "yt-dlp" or "ffmpeg")
     * @param locations - The list to which found executable paths should be added
     */
    private void addPythonSubfolderExecutables(Path basePythonDir, String binSubfolder, String executableName, List<Path> locations) {
        File baseDir = basePythonDir.toFile();
        if (baseDir.exists() && baseDir.isDirectory()) {
            File[] versionDirs = baseDir.listFiles();
            if (versionDirs != null) {
                for (File dir : versionDirs) {
                    if (dir.isDirectory()) {
                        locations.add(dir.toPath().resolve(binSubfolder).resolve(executableName));
                    }
                }
            }
        }
    }

    /**
     * Utility method to run a command and read the first line of its output.
     * 
     * @param cmd - The command to execute
     * @return the first line of output, or null if execution fails
     */
    private String runAndReadFirstLine(String[] cmd) {
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line = r.readLine();
                while (r.readLine() != null) { }
                return p.waitFor() == 0 ? line : null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /**
     * Getters and setters for tool paths, along with status check methods.
     * 
     * @return the current paths and their validation status for ffmpeg and yt-dlp.
     */
    public String getFfmpegPath() {
        String path = resolveEffectivePath("ffmpeg");
        return path != null ? path : "ffmpeg";
    }

    /**
     * Returns the path for yt-dlp, either from the property or by detecting it in the system.
     * 
     * @return the path to yt-dlp
     */
    public String getYtDlpPath() {
        String path = resolveEffectivePath("yt-dlp");
        return path != null ? path : "yt-dlp";
    }

    /**
     * Returns the path for Deno, either from the property or by detecting it in the system.
     * 
     * @return the path to Deno
     */
    public String getDenoPath() {
        String path = resolveEffectivePath("deno");
        return path != null ? path : "deno";
    }

    /**
     * Sets the path for ffmpeg.
     * 
     * @param path - The specific path to ffmpeg, or null/blank to use default detection
     */
    public void setFfmpegPath(String path) {
        this.ffmpegPath = (path != null && !path.isBlank()) ? path.trim() : null;
    }

    /**
     * Sets the path for yt-dlp.
     * 
     * @param path - The specific path to yt-dlp, or null/blank to use default detection
     */
    public void setYtDlpPath(String path) {
        this.ytDlpPath = (path != null && !path.isBlank()) ? path.trim() : null;
    }



    /**
     * Sets the path for Deno.
     * 
     * @param path - The specific path to Deno, or null/blank to use default detection
     */
    public void setDenoPath(String path) {
        this.denoPath = (path != null && !path.isBlank()) ? path.trim() : null;
    }

    /**
     * Checks the status of ffmpeg and yt-dlp based on their paths and versions.
     * 
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    public ToolStatus getFfmpegStatus() {
        return checkFfmpegStatus(resolveEffectivePath("ffmpeg"));
    }

    /**
     * Checks the status of yt-dlp based on its path and version.
     * 
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    public ToolStatus getYtDlpStatus() {
        return checkYtDlpStatus(resolveEffectivePath("yt-dlp"));
    }

    /**
     * Checks the status of Deno based on its path and version.
     * 
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    public ToolStatus getDenoStatus() {
        return checkDenoStatus(resolveEffectivePath("deno"));
    }
}