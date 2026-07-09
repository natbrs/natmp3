package org.natmp3.model;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;

import org.natmp3.config.BinaryExtractor;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Arrays;

/*
 * ConversionTask class to handle individual conversion tasks.
 */
public class  ConversionTask {
    private String youtubeUrl;
    private String outputPath;
    private String status;
    public Consumer<String> outputConsumer;
    @SuppressWarnings("unused") // reserved for future thumbnail embedding
    private String croppedThumbnailPath;

    @SuppressWarnings("unused") // legacy single-process reference; replaced by ffmpegProcesses
    private volatile Process ffmpegProcess = null;
    private final List<Process> ffmpegProcesses = new CopyOnWriteArrayList<>();
    private String lastOutputFile;
    private String audioFormat;
    private String quality;
    private long startedAtMs = 0L;
    private String sanitizedQualityToken;
    private String fixedOutputTemplate;
    private StringBuilder logBuilder = new StringBuilder();
    private volatile boolean cancelled = false;
    private volatile Process ytDlpProcess = null;

    /**
     * ConversionTask constructor
     *
     * @param youtubeUrl - YouTube video URL
     * @param outputPath - Output directory path
     * @param audioFormat - Target format (mp3, m4a, wav, mp4, etc)
     * @param quality - Selected quality (Best, 320 kbps, 1080p, etc)
     * @param outputConsumer - Callback for log/status lines
     * @param croppedThumbnailPath - Optional pre-cropped thumbnail path
     */
    public ConversionTask(String youtubeUrl, String outputPath, String audioFormat, String quality,
        Consumer<String> outputConsumer, String croppedThumbnailPath) {
        this(youtubeUrl, outputPath, audioFormat, quality, outputConsumer, croppedThumbnailPath, null);
    }

    /**
     * ConversionTask constructor with optional fixed output template.
     */
    public ConversionTask(String youtubeUrl, String outputPath, String audioFormat, String quality,
        Consumer<String> outputConsumer, String croppedThumbnailPath, String fixedOutputTemplate) {
        this.youtubeUrl = youtubeUrl;
        this.outputPath = Paths.get(outputPath).toString();
        this.audioFormat = audioFormat;
        this.quality = quality;
        this.status = "Pending";
        this.outputConsumer = outputConsumer;
        this.croppedThumbnailPath = croppedThumbnailPath;
        this.fixedOutputTemplate = fixedOutputTemplate;
        this.sanitizedQualityToken = (quality != null && !quality.isBlank())
            ? quality.replaceAll("[^a-zA-Z0-9]", "_")
            : "Best";
    }

    /**
     * Constructor defaulting quality to Best
     *
     * @param youtubeUrl - YouTube video URL
     * @param outputPath - Output directory path
     * @param audioFormat - Target format
     * @param outputConsumer - Callback for log/status lines
     * @param croppedThumbnailPath - Optional thumbnail path
     */
    public ConversionTask(String youtubeUrl, String outputPath, String audioFormat,
        Consumer<String> outputConsumer, String croppedThumbnailPath) {
        this(youtubeUrl, outputPath, audioFormat, "Best", outputConsumer, croppedThumbnailPath);
    }

    /**
     * Starts conversion workflow
     */
    public void startConversion() {
        try {
            startedAtMs = System.currentTimeMillis();
            prepareOutputDirectory();
            boolean success = downloadWithYtDlp();
            status = success ? "Conversion completed successfully." : "Failed to download MP3.";
            if (outputConsumer != null) {
                outputConsumer.accept("Status: " + status);
            }
        } catch (Exception e) {
            if (outputConsumer != null) {
                outputConsumer.accept("Error: " + e.getMessage());
            }
            status = "Error: " + e.getMessage();
        }
    }

    /**
     * Prepares output directory
     *
     * @param IOException - Thrown if FS error
     */
    private void prepareOutputDirectory() throws IOException {
        Path directory = Paths.get(outputPath);
        if (Files.exists(directory)) {
            if (!Files.isDirectory(directory)) {
                Path backup = Paths.get(outputPath + ".bak");
                Files.move(directory, backup);
                if (outputConsumer != null) {
                    outputConsumer.accept("Existing file renamed to: " + backup);
                }
                Files.createDirectories(directory);
            }
        } else {
            Files.createDirectories(directory);
        }
    }

    /**
     * Runs yt-dlp download (audio or video)
     *
     * @throws IOException - IO failure
     * @throws InterruptedException - Process interrupted
     * @return True if success
     */
    private boolean downloadWithYtDlp() throws IOException, InterruptedException {
        ProcessBuilder processBuilder;

        String ytDlpPath = BinaryExtractor.getExtractedBinaryPath("yt-dlp");
        String ffmpegPath = BinaryExtractor.getExtractedBinaryPath("ffmpeg");
        String ffprobePath = BinaryExtractor.getExtractedBinaryPath("ffprobe");
         
        // If any of the binaries are not found, log an error and return false
        if (ytDlpPath == null || ffmpegPath == null || ffprobePath == null) {
            if (outputConsumer != null) {
                outputConsumer.accept("ERROR: Not all dependencies (yt-dlp/ffmpeg/ffprobe) could be loaded.");
            }
            return false;
        }

        String tempBinFolder = new File(ffmpegPath).getParentFile().getAbsolutePath();
        
        boolean isVideoFormat = audioFormat.equalsIgnoreCase("mp4")
                || audioFormat.equalsIgnoreCase("mkv")
                || audioFormat.equalsIgnoreCase("avi")
                || audioFormat.equalsIgnoreCase("mov");

        String sanitizedQuality = (quality != null && !quality.isBlank())
            ? quality.replaceAll("[^a-zA-Z0-9]", "_")
            : "Best";
        String runToken = String.valueOf(startedAtMs > 0 ? startedAtMs : System.currentTimeMillis());

        // avoids collision between mp4 vs mkv etc (same URL + same quality)
        String fmtTag = (audioFormat != null && !audioFormat.isBlank())
            ? audioFormat.trim().toLowerCase()
            : "out";
        String outTemplate = isVideoFormat
            ? (outputPath + "/%(title)s_" + sanitizedQuality + "_%(id)s_" + fmtTag + "_" + runToken + ".%(ext)s")
            : (outputPath + "/%(title)s_" + sanitizedQuality + "_%(id)s_" + runToken + ".%(ext)s");
        if (fixedOutputTemplate != null && !fixedOutputTemplate.isBlank()) {
            outTemplate = fixedOutputTemplate;
        }

        if (isVideoFormat) {
            String formatSelector = getVideoFormatSelectorWithQuality(audioFormat, quality);
            java.util.List<String> args = new java.util.ArrayList<>();
            args.addAll(java.util.List.of(
                ytDlpPath,                           
                "--ffmpeg-location", tempBinFolder,   
                "--no-check-certificate",
                "--no-playlist",
                "--format", formatSelector,
                "--write-info-json",
                "--add-metadata",
                "--force-overwrites",
                "--cookies", "cookies.txt",
                "-o", outTemplate,
                youtubeUrl
            ));

            if (audioFormat.equalsIgnoreCase("mkv")) {
                args.addAll(java.util.List.of("--merge-output-format", "mkv"));
                args.addAll(java.util.List.of("--remux-video", "mkv"));
            }
            if (audioFormat.equalsIgnoreCase("mp4")) {
                args.addAll(java.util.List.of("--merge-output-format", "mp4"));
            }
            if (audioFormat.equalsIgnoreCase("avi") || audioFormat.equalsIgnoreCase("mov")) {
                args.addAll(java.util.List.of("--remux-video", audioFormat.toLowerCase()));
                args.addAll(java.util.List.of("--recode-video", audioFormat.toLowerCase()));
                String ppArgs = "VideoConvertor:-c:v mpeg4 -qscale:v 2";
                args.add("--postprocessor-args");
                args.add(ppArgs);
            }

            processBuilder = new ProcessBuilder(args);
            boolean success = executeProcess(processBuilder);

            if (!success && !cancelled) {
                java.util.List<String> argsFallback = new java.util.ArrayList<>();
                argsFallback.addAll(java.util.List.of(
                    ytDlpPath,                       
                    "--ffmpeg-location", tempBinFolder, 
                    "--no-check-certificate",
                    "--no-playlist",
                    "--format", getVideoFormatSelector(audioFormat),
                    "--write-info-json",
                    "--add-metadata",
                    "--force-overwrites",
                    "--cookies", "cookies.txt",
                    "-o", outTemplate,
                    youtubeUrl
                ));
                if (audioFormat.equalsIgnoreCase("mkv")) {
                    argsFallback.addAll(java.util.List.of("--merge-output-format", "mkv"));
                    argsFallback.addAll(java.util.List.of("--remux-video", "mkv"));
                }
                if (audioFormat.equalsIgnoreCase("mp4")) {
                    argsFallback.addAll(java.util.List.of("--merge-output-format", "mp4"));
                }
                if (audioFormat.equalsIgnoreCase("avi") || audioFormat.equalsIgnoreCase("mov")) {
                    argsFallback.addAll(java.util.List.of("--remux-video", audioFormat.toLowerCase()));
                    argsFallback.addAll(java.util.List.of("--recode-video", audioFormat.toLowerCase()));
                    String ppArgs = "VideoConvertor:-c:v mpeg4 -qscale:v 2";
                    argsFallback.add("--postprocessor-args");
                    argsFallback.add(ppArgs);
                }

                processBuilder = new ProcessBuilder(argsFallback);
                return executeProcess(processBuilder);
            }

            return success;
        } else {
            java.util.List<String> args = new java.util.ArrayList<>();
            args.addAll(java.util.List.of(
                ytDlpPath,                          
                "--ffmpeg-location", tempBinFolder,     
                "--no-check-certificate",
                "--no-playlist",
                "-x",
                "--audio-format", audioFormat,
                "--write-info-json",
                "--add-metadata",
                "--force-overwrites",
                "--cookies", "cookies.txt",
                "-o", outTemplate,
                youtubeUrl
            ));
            addAudioQualityArgs(args, audioFormat, quality);
            processBuilder = new ProcessBuilder(args);
            boolean success = executeProcess(processBuilder);
            if (!success && !cancelled) {
                java.util.List<String> argsFallback = new java.util.ArrayList<>();
                argsFallback.addAll(java.util.List.of(
                    ytDlpPath,                     
                    "--ffmpeg-location", ffmpegPath, 
                    "--no-check-certificate",
                    "--no-playlist",
                    "-x",
                    "--audio-format", audioFormat,
                    "--write-info-json",
                    "--add-metadata",
                    "--force-overwrites",
                    "--cookies", "cookies.txt",
                    "-o", outTemplate,
                    youtubeUrl
                ));
                addAudioQualityArgs(argsFallback, audioFormat, quality);
                processBuilder = new ProcessBuilder(argsFallback);
                return executeProcess(processBuilder);
            }
            return success;
        }
    }

    /**
     * Builds video format selector honoring quality cap
     *
     * @param format - Container or target format
     * @param quality - Requested quality string
     * @return yt-dlp format selector
     */
    private String getVideoFormatSelectorWithQuality(String format, String quality) {
        if (quality != null && quality.toLowerCase().contains("best")) {
            return getVideoFormatSelector(format);
        }
        int maxH = 0;
        if (quality != null) {
            String q = quality.toLowerCase();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{3,4})\\s*p").matcher(q);
            if (m.find()) {
                maxH = Integer.parseInt(m.group(1));
            } else {
                if (q.contains("2160")) maxH = 2160;
                else if (q.contains("1440")) maxH = 1440;
                else if (q.contains("1080")) maxH = 1080;
                else if (q.contains("720"))  maxH = 720;
                else if (q.contains("480"))  maxH = 480;
                else if (q.contains("360"))  maxH = 360;
                else if (q.contains("144"))  maxH = 144;
            }
        }
        if (maxH <= 0) {
            return getVideoFormatSelector(format);
        }
        return "bestvideo[height<=" + maxH + "]+bestaudio/best[height<=" + maxH + "]";
    }

    /**
     * Appends audio quality args (bitrate/compression)
     *
     * @param args - Argument list to mutate
     * @param audioFormat - Target audio format
     * @param quality - Requested quality string
     */
    private void addAudioQualityArgs(java.util.List<String> args, String audioFormat, String quality) {
        if (quality == null || quality.isBlank()) return;
        String q = quality.trim().toLowerCase();

        // mp3/aac/m4a: map kbps to CBR with ffmpeg; “Best” -> VBR (q=0)
        if (audioFormat.equalsIgnoreCase("mp3")
                || audioFormat.equalsIgnoreCase("aac")
                || audioFormat.equalsIgnoreCase("m4a")) {

            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*kbps").matcher(q);
            if (m.find()) {
                String kb = m.group(1);
                args.add("--postprocessor-args");
                args.add("ffmpeg:-b:a " + kb + "k");
            } else if (q.startsWith("best")) {
                args.add("--audio-quality");
                args.add("0");
            }
            return;
        }

        // FLAC: compression levels
        if (audioFormat.equalsIgnoreCase("flac")) {
            if (q.contains("level 8")) {
                args.add("--postprocessor-args");
                args.add("ffmpeg:-compression_level 8");
            } else if (q.contains("level 5")) {
                args.add("--postprocessor-args");
                args.add("ffmpeg:-compression_level 5");
            }
            return;
        }

        // WAV: PCM 16/24-bit
        if (audioFormat.equalsIgnoreCase("wav")) {
            if (q.contains("24")) {
                args.add("--postprocessor-args");
                args.add("ffmpeg:-c:a pcm_s24le");
            } else if (q.contains("16")) {
                args.add("--postprocessor-args");
                args.add("ffmpeg:-c:a pcm_s16le");
            }
        }
    }

    
    /**
     * Executes external process and parses output
     *
     * @param processBuilder - Prepared builder
     * @return True if exit code 0 and not cancelled
     * @throws IOException - Start/read failure
     * @throws InterruptedException - Wait interrupted
     */
    private boolean executeProcess(ProcessBuilder processBuilder) throws IOException, InterruptedException {
        processBuilder.redirectErrorStream(true);
        Process process = processBuilder.start();
        ytDlpProcess = process;
        boolean unavailable = false;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (cancelled) {
                    process.destroyForcibly();
                    ytDlpProcess = null;
                    return false;
                }
                logBuilder.append(line).append("\n");
                System.out.println("yt-dlp output: " + line);
                if (outputConsumer != null) outputConsumer.accept(line);

                String lowerLine = line.toLowerCase();
                if (lowerLine.contains("video is unavailable") ||
                    lowerLine.contains("video has been removed") ||
                    lowerLine.contains("video is private") ||
                    lowerLine.contains("not available in your country") ||
                    lowerLine.contains("http error 404") ||
                    lowerLine.contains("video unavailable") ||
                    lowerLine.contains("this video is no longer available") ||
                    lowerLine.contains("error: [youtube]") ||
                    lowerLine.contains("error: unable to download video data")) {
                    unavailable = true;
                    if (outputConsumer != null) outputConsumer.accept("ERROR: Video unavailable or removed.");
                }
                // Capture destinations
                if (line.contains("Destination:")) {
                    int idx = line.lastIndexOf("Destination:");
                    String dest = line.substring(idx + "Destination:".length()).trim();
                    lastOutputFile = dest;
                    if (outputConsumer != null) outputConsumer.accept("Destination: " + dest);
                } else if (line.startsWith("Destination: ")) {
                    String dest = line.substring("Destination: ".length()).trim();
                    lastOutputFile = dest;
                    if (outputConsumer != null) outputConsumer.accept("Destination: " + dest);
                } else if (line.contains("Merging formats into")) {
                    int q1 = line.indexOf('"');
                    int q2 = line.lastIndexOf('"');
                    if (q1 != -1 && q2 != -1 && q2 > q1) {
                        String dest = line.substring(q1 + 1, q2);
                        lastOutputFile = dest; 
                        if (outputConsumer != null) outputConsumer.accept("Destination: " + dest);
                    } else {
                        // fallback simple (after ':')
                        int idx = line.indexOf(':');
                        if (idx != -1 && idx + 1 < line.length()) {
                            String dest = line.substring(idx + 1).trim();
                            if (!dest.isEmpty()) {
                                lastOutputFile = dest;
                                if (outputConsumer != null) outputConsumer.accept("Destination: " + dest);
                            }
                        }
                    }
                }
            }
        }

        int exitCode = process.waitFor();
        ytDlpProcess = null;

        if (cancelled) return false;
        if (unavailable) return false;

        // if yt-dlp returned an error but a usable final file exists, consider it a success
        if (exitCode != 0) {
            File usable = findUsableOutputCandidate();
            if (usable != null) {
                lastOutputFile = usable.getAbsolutePath();
                status = "Conversion completed successfully.";
                // Do not emit "ERROR: yt-dlp exited..." to avoid marking the entry as failed in the ConversionService
                return true;
            }

            if (outputConsumer != null) {
                outputConsumer.accept("ERROR: yt-dlp exited with code " + exitCode + ". See log for details.");
            }
            return false;
        }

        boolean isVideoFormat = audioFormat.equals("mp4") || audioFormat.equals("mkv") || 
                                audioFormat.equals("avi") || audioFormat.equals("mov");
        if (isVideoFormat && outputConsumer != null) {
            // noop placeholder
        }

        return true;
    }

    /**
     * Finds a usable output file candidate in case yt-dlp exited with an error but a valid file exists.
     * 
     * @return A usable output file if found, null otherwise.
     */
    private File findUsableOutputCandidate() {
        try {
            // Prefer lastOutputFile if it exists.
            if (lastOutputFile != null && !lastOutputFile.isBlank()) {
                File f = new File(lastOutputFile);
                if (isUsableOutputFile(f)) return f;
            }

            // Search for recent files matching expected format in output directory
            String ext = (audioFormat != null) ? audioFormat.trim().toLowerCase() : null;
            if (ext == null || ext.isBlank()) return null;

            File dir = new File(outputPath);
            if (!dir.exists() || !dir.isDirectory()) return null;

            File[] files = dir.listFiles((d, name) -> name != null && name.toLowerCase().endsWith("." + ext));
            if (files == null || files.length == 0) return null;

            return Arrays.stream(files)
                .filter(this::isUsableOutputFile)
                .max((a, b) -> Long.compare(a.lastModified(), b.lastModified()))
                .orElse(null);
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Checks if a file is a usable output file.
     *
     * @param f - The file to check.
     * @return true if the file is usable, false otherwise.
     */
    private boolean isUsableOutputFile(File f) {
        try {
            return f != null && f.exists() && f.isFile() && f.length() > 20 * 1024;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Returns base video selector fallback
     *
     * @param format - Desired container
     * @return yt-dlp selector string
     */
    private String getVideoFormatSelector(String format) {
        if ("mp4".equalsIgnoreCase(format)) {
            return "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/bestvideo*+bestaudio/best";
        }
        return "bestvideo*+bestaudio/best";
    }

    /**
     * Cancels conversion and cleans temps
     */
    public void cancel() {
        cancelled = true;

        if (outputConsumer != null) {
            outputConsumer.accept("ERROR: Conversion cancelled by user.");
        }

        // terminate yt-dlp/ffmpeg
        try {
            Process p = ytDlpProcess;
            if (p != null) p.destroyForcibly();
        } catch (Exception ignored) {}
        for (Process p : ffmpegProcesses) {
            try { p.destroyForcibly(); } catch (Exception ignored) {}
        }
        ffmpegProcesses.clear();
        deleteArtifactsOnCancel();

        new Thread(() -> {
            try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
            deleteArtifactsOnCancel();
        }).start();
    }

    /**
     * Deletes temp files associated with the current task.
     */
    private void deleteArtifactsOnCancel() {
        try {
            File dir = new File(outputPath);
            if (!dir.exists() || !dir.isDirectory()) return;

            String baseNoExt = null;
            if (lastOutputFile != null && !lastOutputFile.isBlank()) {
                File out = new File(lastOutputFile);
                baseNoExt = lastOutputFile.replaceAll("\\.[^.]+$", "");
                safeDelete(out);
                safeDelete(new File(baseNoExt + ".info.json"));
                safeDelete(new File(baseNoExt + ".ytdl"));
                safeDelete(new File(baseNoExt + ".part"));
            }

            File[] files = dir.listFiles();
            if (files == null) return;

            long started = (startedAtMs > 0 ? startedAtMs : System.currentTimeMillis() - 6 * 60 * 60 * 1000L);
            for (File f : files) {
                String name = f.getName().toLowerCase();
                if (!f.isFile()) continue;

                boolean isTempExt =
                    name.endsWith(".part") ||
                    name.endsWith(".ytdl") ||
                    name.endsWith(".info.json") ||
                    name.endsWith(".webm") ||
                    name.endsWith(".m4a") ||
                    name.contains(".temp.") ||
                    name.contains(".tmp.") ||
                    name.contains(".fragment");

                boolean matchesBase = false;
                if (baseNoExt != null) {
                    String baseName = new File(baseNoExt).getName().toLowerCase();
                    String justName = f.getName().toLowerCase();
                    matchesBase = justName.startsWith(baseName);
                }

                boolean matchesQuality = false;
                if (sanitizedQualityToken != null && !sanitizedQualityToken.isBlank()) {
                    matchesQuality = name.contains(sanitizedQualityToken.toLowerCase());
                }

                boolean isRecent = f.lastModified() >= started;

                // Rule: always delete temp files; associated files by base/quality and recent ones too
                if (isTempExt || (isRecent && (matchesBase || matchesQuality))) {
                    safeDelete(f);
                }
            }
        } catch (Exception ignored) {}
    }

    /**
     * Cleans files produced by a failed conversion attempt.
     *
     * This reuses the same deletion strategy from cancellation to remove
     * temporary and associated recent artifacts (.info.json, partial media, etc).
     */
    public void cleanupArtifactsAfterFailure() {
        deleteArtifactsOnCancel();
        new Thread(() -> {
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            deleteArtifactsOnCancel();
        }).start();
    }

    /**
     * Safely deletes a file with retries if initial delete fails.
     * 
     * @param f - File to delete
     */
    private void safeDelete(File f) {
        try {
            if (f != null && f.exists()) {
                if (!f.delete()) {
                    retryDelete(f, 3, 500);
                }
            }
        } catch (Exception ignored) {}
    }

    /**
     * Retry delete single file
     *
     * @param file - Target file
     * @param triesLeft - Attempts left
     * @param delayMs - Delay ms
     */
    private void retryDelete(File file, int triesLeft, int delayMs) {
        if (triesLeft <= 0) return;
        new Thread(() -> {
            try {
                Thread.sleep(delayMs);
                if (file.exists() && !file.delete()) {
                    retryDelete(file, triesLeft - 1, delayMs);
                }
            } catch (InterruptedException ignored) {}
        }).start();
    }

    /**
     * Gets current status text
     *
     * @return Status string
     */
    public String getStatus() {
        return status;
    }

    /**
     * Gets output directory path
     *
     * @return Output path string
     */
    public String getOutputPath() {
        return outputPath;
    }

    /**
      * Returns the last output file path generated by yt-dlp.
      *
      * @return Path to the last output file, or null if none was generated.
    */
    public String getLastOutputFile() {
        return lastOutputFile;
    }

    /**
     * Full accumulated log
     *
     * @return Log text
     */
    public String getLog() {
        return logBuilder.toString();
    }

    /**
     * Registers an FFmpeg process
     *
     * @param proc - Process instance
     */
    public void addFfmpegProcess(Process proc) {
        if (proc!=null) ffmpegProcesses.add(proc);
    }
    
    /**
     * Clears tracked FFmpeg processes
     */
    public void clearFfmpegProcesses() {
        ffmpegProcesses.clear();
    }

    /**
     * Checks cancellation flag
     *
     * @return True if cancelled
     */
    public boolean isCancelled() {
        return cancelled;
    }
}