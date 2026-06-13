package com.example.controller.services.validation;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.time.LocalDate;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.io.File; // <-- add

/*
 * ToolPathService class loads and validates paths for ffmpeg and yt-dlp.
 */
public class ToolPathService {

    private String ffmpegPath;
    private String ytDlpPath;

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
        try {
            File f = new File(ffmpegCmd);
            if (f.isAbsolute() || ffmpegCmd.contains(File.separator)) {
                File dir = f.getParentFile();
                if (dir != null) {
                    File sib = new File(dir, sibling);
                    if (sib.exists()) return sib.getAbsolutePath();
                }
            }
        } catch (Exception ignored) {}
        return sibling;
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
     * Attempts to detect the full path of an executable by running "which" (Unix) or "where" (Windows).
     * 
     * @param exeName - The name of the executable to find
     * @return the detected path, or null if not found
     */
    private String detectExecutablePath(String exeName) {
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            String[] cmd;
            if (os.contains("win")) {
                cmd = new String[]{ "where", exeName };
            } else {
                cmd = new String[]{ "which", exeName };
            }
            String line = runAndReadFirstLine(cmd);
            return (line != null && !line.isBlank()) ? line.trim() : null;
        } catch (Exception ignored) {
            return null;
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
                p.waitFor();
                return line;
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Getters and setters for tool paths, along with status check methods.
     * 
     * @return the current paths and their validation status for ffmpeg and yt-dlp.
     */
    public String getFfmpegPath() {
        if (ffmpegPath != null && !ffmpegPath.isBlank()) {
            return ffmpegPath;
        }
        String detected = detectExecutablePath("ffmpeg");
        return detected != null ? detected : "ffmpeg";
    }

    /**
     * Returns the path for yt-dlp, either from the property or by detecting it in the system.
     * 
     * @return the path to yt-dlp
     */
    public String getYtDlpPath() {
        if (ytDlpPath != null && !ytDlpPath.isBlank()) {
            return ytDlpPath;
        }
        String detected = detectExecutablePath("yt-dlp");
        return detected != null ? detected : "yt-dlp";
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
     * Checks the status of ffmpeg and yt-dlp based on their paths and versions.
     * 
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    public ToolStatus getFfmpegStatus() {
        return checkFfmpegStatus(ffmpegPath);
    }

    /**
     * Checks the status of yt-dlp based on its path and version.
     * 
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    public ToolStatus getYtDlpStatus() {
        return checkYtDlpStatus(ytDlpPath);
    }
}