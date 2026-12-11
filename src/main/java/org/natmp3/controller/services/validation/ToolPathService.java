package org.natmp3.controller.services.validation;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;

import org.natmp3.config.BinaryExtractor;
import java.time.LocalDate;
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
    private volatile String ffmpegPath;
    private volatile String ytDlpPath;
    private volatile String denoPath;

    /**
     * Constructor using bundled tools unless explicitly overridden.
     */
    public ToolPathService() {
    }

    /**
     * Returns the manually selected path or the bundled binary.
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

        if (explicit != null)
            return explicit;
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
        if (explicitPath == null || explicitPath.isBlank()) return ToolStatus.NOT_FOUND;
        String cmd = explicitPath;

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
     * @return the absolute path to the sibling tool next to ffmpeg
     */
    private String resolveSiblingTool(String ffmpegCmd, String sibling) {
        if (ffmpegCmd == null || ffmpegCmd.isBlank()) return null;
        File f = new File(ffmpegCmd).getAbsoluteFile();
        File dir = f.getParentFile();
        if (f.getName().contains("ffmpeg")) {
            File matching = new File(dir, f.getName().replace("ffmpeg", sibling));
            if (matching.isFile()) return matching.getAbsolutePath();
        }
        return new File(dir, IS_WINDOWS ? sibling + ".exe" : sibling).getAbsolutePath();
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
        String path = getFfprobePath();
        return path == null || runAndReadFirstLine(new String[]{ path, "-version" }) == null
                ? ToolStatus.NOT_FOUND : ToolStatus.OK;
    }

    /**
     * Checks the status of yt-dlp by trying to execute it and parsing the version date from the output.
     * 
     * @param explicitPath - The specific path
     * @return the status of the tool (OK, OUTDATED, NOT_FOUND)
     */
    private ToolStatus checkYtDlpStatus(String explicitPath) {
        if (explicitPath == null || explicitPath.isBlank()) return ToolStatus.NOT_FOUND;
        String cmd = explicitPath;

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
        if (explicitPath == null || explicitPath.isBlank()) return ToolStatus.NOT_FOUND;
        String cmd = explicitPath;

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
        return resolveEffectivePath("ffmpeg");
    }

    /**
     * Returns the manually selected or bundled path for yt-dlp.
     * 
     * @return the path to yt-dlp
     */
    public String getYtDlpPath() {
        return resolveEffectivePath("yt-dlp");
    }

    /**
     * Returns the manually selected or bundled path for Deno.
     * 
     * @return the path to Deno
     */
    public String getDenoPath() {
        return resolveEffectivePath("deno");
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