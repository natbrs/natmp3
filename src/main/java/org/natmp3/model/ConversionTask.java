package org.natmp3.model;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.natmp3.controller.services.conversion.YtDlpService;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.UrlValidator;
import org.natmp3.controller.services.validation.QualityService;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.controller.storage.RunJournal;
import org.natmp3.view.dialogs.AuthDialog;
import org.natmp3.config.LanguageConfig;

/*
 * ConversionTask class to handle individual conversion tasks.
 */
public class ConversionTask {
    private static final AtomicLong LAST_RUN_TOKEN = new AtomicLong();
    private String youtubeUrl;
    private String outputPath;
    private String status;
    private String runToken;
    public Consumer<String> outputConsumer;
    @SuppressWarnings("unused") // reserved for future thumbnail embedding
    private String croppedThumbnailPath;

    @SuppressWarnings("unused") // legacy single-process reference; replaced by ffmpegProcesses
    private volatile Process ffmpegProcess = null;
    private final List<Process> ffmpegProcesses = new CopyOnWriteArrayList<>();
    private volatile Consumer<Process> processListener;
    private String lastOutputFile;
    private String audioFormat;
    private String quality;
    private String actualVideoQuality;
    private long startedAtMs = 0L;
    private String fixedOutputTemplate;
    private StringBuilder logBuilder = new StringBuilder();
    private volatile boolean cancelled = false;
    private volatile Process ytDlpProcess = null;
    private final YtDlpService ytDlpService;
    private final ToolPathService toolPathService;
    private String conversionFfprobePath;
    private final UrlValidator urlValidator = new UrlValidator();

    /**
     * ConversionTask constructor
     *
     * @param youtubeUrl           - YouTube video URL
     * @param outputPath           - Output directory path
     * @param audioFormat          - Target format (mp3, m4a, wav, mp4, etc)
     * @param quality              - Selected quality (Best, 320 kbps, 1080p, etc)
     * @param outputConsumer       - Callback for log/status lines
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
        this(youtubeUrl, outputPath, audioFormat, quality, outputConsumer, croppedThumbnailPath,
                fixedOutputTemplate, new ToolPathService());
    }

    public ConversionTask(String youtubeUrl, String outputPath, String audioFormat, String quality,
            Consumer<String> outputConsumer, String croppedThumbnailPath, String fixedOutputTemplate,
            ToolPathService toolPathService) {
        this.toolPathService = java.util.Objects.requireNonNull(toolPathService);
        this.ytDlpService = new YtDlpService(new PreferencesService(), new UrlValidator(), toolPathService);
        this.youtubeUrl = youtubeUrl;
        this.outputPath = Paths.get(outputPath).toString();
        this.audioFormat = audioFormat;
        this.quality = quality;
        this.status = "Pending";
        this.runToken = nextRunToken();
        this.outputConsumer = outputConsumer;
        this.croppedThumbnailPath = croppedThumbnailPath;
        this.fixedOutputTemplate = fixedOutputTemplate;
    }

    /**
     * Constructor defaulting quality to Best
     *
     * @param youtubeUrl           - YouTube video URL
     * @param outputPath           - Output directory path
     * @param audioFormat          - Target format
     * @param outputConsumer       - Callback for log/status lines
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
            if (cancelled) {
                status = "Cancelled";
                return;
            }
            if (success) {
                if (isVideoOutput()) {
                    reconcileVideoQuality();
                }
                status = "Completed";
                if (outputConsumer != null) {
                    outputConsumer.accept("SUCCESS: Conversion completed successfully.");
                }
            } else {
                status = "Failed";
                if (outputConsumer != null) {
                    outputConsumer.accept("ERROR: Failed to download media.");
                }
            }
        } catch (Exception e) {
            if (cancelled) {
                status = "Cancelled";
                return;
            }
            status = "Error";
            if (outputConsumer != null) {
                outputConsumer.accept("Error: " + e.getMessage());
            }
        }
    }

    /**
     * Checks if the output format is a video format.
     *
     * @return True if the output format is a video format, false otherwise
     */
    private boolean isVideoOutput() {
        return audioFormat != null && audioFormat.matches("(?i)mp4|mkv|avi|mov");
    }

    /**
     * Gets the actual video quality after conversion.
     *
     * @return The actual video quality label (e.g., "1080p") or null if unknown
     */
    public String getActualVideoQuality() {
        return actualVideoQuality;
    }

    /**
     * Reconciles the video quality by probing the output file and updating the filename.
     */
    private void reconcileVideoQuality() {
        Integer resolution = QualityService.probeFileResolution(conversionFfprobePath, lastOutputFile);
        actualVideoQuality = resolution == null ? null : QualityService.qualityLabelForHeight(resolution);
        String label = actualVideoQuality == null ? "Unknown" : actualVideoQuality;
        if (resolution == null) {
            System.err.println("[ConversionTask] Could not determine output video resolution: " + lastOutputFile);
        }
        try {
            lastOutputFile = QualityService.renameVideoOutput(lastOutputFile, quality, audioFormat, label);
        } catch (IOException e) {
            System.err.println("[ConversionTask] Could not update output quality in filename: " + e.getMessage());
        }
    }

    /**
     * Checks if the given path points to an executable file.
     *
     * @param path - The path to check
     * @return True if the path points to an executable file, false otherwise
     */
    private static boolean isExecutable(String path) {
        if (path == null || path.isBlank()) return false;
        File file = new File(path);
        return file.isFile() && file.canExecute();
    }

    /**
     * Prepares output directory.
     *
     * @throws IOException - Thrown if FS error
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
     * @throws IOException          - IO failure
     * @throws InterruptedException - Process interrupted
     * @return True if success
     */
    private boolean downloadWithYtDlp() throws IOException, InterruptedException {
        ProcessBuilder processBuilder;
        String ytDlpPath = toolPathService.getYtDlpPath();
        String ffmpegPath = toolPathService.getFfmpegPath();
        String ffprobePath = toolPathService.getFfprobePath(ffmpegPath);

        if (!isExecutable(ytDlpPath) || !isExecutable(ffmpegPath) || !isExecutable(ffprobePath)) {
            String message = "[ToolPathService] ERROR: yt-dlp, ffmpeg and its adjacent ffprobe must be executable.";
            System.err.println(message);
            if (outputConsumer != null) {
                outputConsumer.accept(message);
            }
            return false;
        }
        conversionFfprobePath = ffprobePath;
        boolean isTikTok = youtubeUrl != null && youtubeUrl.toLowerCase().contains("tiktok.com");
        boolean isVideoFormat = audioFormat.equalsIgnoreCase("mp4")
                || audioFormat.equalsIgnoreCase("mkv")
                || audioFormat.equalsIgnoreCase("avi")
                || audioFormat.equalsIgnoreCase("mov");

        if (isVideoFormat && outputConsumer != null) {
            outputConsumer.accept("[QualityService] Target quality: " + (quality != null ? quality : "Best")
                    + " (uses the closest available stream)");
        }

        String sanitizedQuality = (quality != null && !quality.isBlank())
                ? quality.replaceAll("[^a-zA-Z0-9]", "_")
                : "Best";

        if (this.runToken == null || this.runToken.isBlank()) {
            this.runToken = nextRunToken();
        }
        String runToken = this.runToken;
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
            List<String> args = new ArrayList<>();
            args.addAll(List.of(
                    ytDlpPath,
                    "--ffmpeg-location", ffmpegPath,
                    "--no-check-certificate",
                    "--no-playlist",
                    "--format", formatSelector,
                    "--write-info-json",
                    "--no-write-playlist-metafiles",
                    "--add-metadata",
                    "--force-overwrites",
                    "-o", outTemplate));
            addVideoResolutionSort(args);

            if (!isTikTok) {
                args.add("--add-metadata");
            } else {
                args.add("--no-check-formats");
            }

            ytDlpService.injectPlatformAuthArgs(youtubeUrl, args);
            ytDlpService.injectPlatformResilienceArgs(youtubeUrl, args);
            // Authenticated local thumbnail- remote URLs fail for private videos
            if (!args.contains("--write-thumbnail")) {
                args.add("--write-thumbnail");
                args.add("--convert-thumbnails");
                args.add("jpg");
            }

            if (audioFormat.equalsIgnoreCase("mkv")) {
                args.addAll(List.of("--merge-output-format", "mkv", "--remux-video", "mkv"));
            }
            if (audioFormat.equalsIgnoreCase("mp4")) {
                args.addAll(List.of("--merge-output-format", "mp4"));
            }
            if (audioFormat.equalsIgnoreCase("avi") || audioFormat.equalsIgnoreCase("mov")) {
                args.addAll(List.of("--remux-video", audioFormat.toLowerCase(), "--recode-video",
                        audioFormat.toLowerCase()));
                args.add("--postprocessor-args");
                args.add("VideoConvertor:-c:v mpeg4 -qscale:v 2");
            }

            args.add(youtubeUrl);

            processBuilder = new ProcessBuilder(args);
            int logStart = logBuilder.length();
            boolean success = executeProcess(processBuilder);

            if (!success && !cancelled && isTikTok) {
                List<String> anonymous = anonymousTikTokRetry(args, logBuilder.substring(logStart));
                if (anonymous != null) {
                    if (outputConsumer != null)
                        outputConsumer.accept("[TikTok] Retrying without cookies after HTTP 403.");
                    return executeProcess(new ProcessBuilder(anonymous));
                }
            }
            if (!success && !cancelled && !isTikTok) {
                List<String> argsFallback = new ArrayList<>();
                argsFallback.addAll(List.of(
                        ytDlpPath,
                        "--ffmpeg-location", ffmpegPath,
                        "--no-check-certificate",
                        "--no-playlist",
                        "--format", urlValidator.isYouTubeUrl(youtubeUrl)
                                ? getVideoFormatSelector(audioFormat)
                                : getVideoFormatSelectorWithQuality(audioFormat, quality),
                        "--write-info-json",
                        "--add-metadata",
                        "--force-overwrites",
                        "-o", outTemplate));
                addVideoResolutionSort(argsFallback);
                ytDlpService.injectPlatformAuthArgs(youtubeUrl, argsFallback);
                ytDlpService.injectPlatformResilienceArgs(youtubeUrl, argsFallback);
                if (audioFormat.equalsIgnoreCase("mkv")) {
                    argsFallback.addAll(List.of("--merge-output-format", "mkv", "--remux-video", "mkv"));
                }
                if (audioFormat.equalsIgnoreCase("mp4")) {
                    argsFallback.addAll(List.of("--merge-output-format", "mp4"));
                }
                if (audioFormat.equalsIgnoreCase("avi") || audioFormat.equalsIgnoreCase("mov")) {
                    argsFallback.addAll(List.of("--remux-video", audioFormat.toLowerCase(), "--recode-video",
                            audioFormat.toLowerCase()));
                    argsFallback.add("--postprocessor-args");
                    argsFallback.add("VideoConvertor:-c:v mpeg4 -qscale:v 2");
                }
                argsFallback.add(youtubeUrl);

                processBuilder = new ProcessBuilder(argsFallback);
                return executeProcess(processBuilder);
            }
            return success;
        } else {
            // Audio-only download
            List<String> args = new ArrayList<>();
            args.addAll(List.of(
                    ytDlpPath,
                    "--ffmpeg-location", ffmpegPath,
                    "--no-check-certificate",
                    "--no-playlist",
                    "-x",
                    "--audio-format", audioFormat,
                    "--write-info-json",
                    "--no-write-playlist-metafiles",
                    "--add-metadata",
                    "--force-overwrites",
                    "-o", outTemplate));
            if (!isTikTok) {
                args.add("--add-metadata");
            } else {
                args.add("--no-check-formats");
            }

            ytDlpService.injectPlatformAuthArgs(youtubeUrl, args);
            ytDlpService.injectPlatformResilienceArgs(youtubeUrl, args);

            if (!args.contains("--write-thumbnail")) {
                args.add("--write-thumbnail");
                args.add("--convert-thumbnails");
                args.add("jpg");
            }
            addAudioQualityArgs(args, audioFormat, quality);

            args.add(youtubeUrl);

            processBuilder = new ProcessBuilder(args);
            int logStart = logBuilder.length();
            boolean success = executeProcess(processBuilder);
            boolean postprocessFailed = logBuilder.toString().contains("Postprocessing: Conversion failed");
            if (!success && !cancelled && isTikTok) {
                List<String> anonymous = anonymousTikTokRetry(args, logBuilder.substring(logStart));
                if (anonymous != null) {
                    if (outputConsumer != null)
                        outputConsumer.accept("[TikTok] Retrying without cookies after HTTP 403.");
                    return executeProcess(new ProcessBuilder(anonymous));
                }
            }
            if (!success && !cancelled && !isTikTok && !postprocessFailed) {
                List<String> argsFallback = new ArrayList<>();
                argsFallback.addAll(List.of(
                        ytDlpPath,
                        "--ffmpeg-location", ffmpegPath,
                        "--no-check-certificate",
                        "--no-playlist",
                        "-x",
                        "--audio-format", audioFormat,
                        "--write-info-json",
                        "--add-metadata",
                        "--force-overwrites",
                        "-o", outTemplate));
                ytDlpService.injectPlatformAuthArgs(youtubeUrl, argsFallback);
                ytDlpService.injectPlatformResilienceArgs(youtubeUrl, argsFallback);
                addAudioQualityArgs(argsFallback, audioFormat, quality);

                argsFallback.add(youtubeUrl);

                processBuilder = new ProcessBuilder(argsFallback);
                return executeProcess(processBuilder);
            }

            return success;
        }
    }

    /**
     * Attempts to retry a TikTok download anonymously if a 403 HTTP error occurred.
     *
     * @param args   - The original command-line arguments
     * @param output - The output from the previous attempt
     * @return A modified argument list for retrying without cookies, or null if not
     *         applicable
     */
    static List<String> anonymousTikTokRetry(List<String> args, String output) {
        return YtDlpService.anonymousTikTokRetry(args, output);
    }

    /**
     * Builds video format selector honoring quality cap
     *
     * @param format  - Container or target format
     * @param quality - Requested quality string
     * @return yt-dlp format selector
     */
    private String getVideoFormatSelectorWithQuality(String format, String quality) {
        if (quality != null && quality.toLowerCase().contains("best")) {
            return getVideoFormatSelector(format);
        }
        if (!urlValidator.isYouTubeUrl(youtubeUrl)) {
            return getVideoFormatSelector(format);
        }
        int maxH = 0;
        if (quality != null) {
            String q = quality.toLowerCase();
            Matcher m = Pattern.compile("(\\d{3,4})\\s*p").matcher(q);
            if (m.find()) {
                maxH = Integer.parseInt(m.group(1));
            } else {
                if (q.contains("2160"))
                    maxH = 2160;
                else if (q.contains("1440"))
                    maxH = 1440;
                else if (q.contains("1080"))
                    maxH = 1080;
                else if (q.contains("720"))
                    maxH = 720;
                else if (q.contains("480"))
                    maxH = 480;
                else if (q.contains("360"))
                    maxH = 360;
                else if (q.contains("144"))
                    maxH = 144;
            }
        }
        if (maxH <= 0) {
            return getVideoFormatSelector(format);
        }
        return "bestvideo*[height<=" + maxH + "]+bestaudio/best[height<=" + maxH
                + "]/worstvideo*+bestaudio/worst";
    }

    /**
     * Adds video resolution sort arguments for yt-dlp if applicable.
     *
     * @param args - Argument list to mutate
     */
    private void addVideoResolutionSort(List<String> args) {
        if (!urlValidator.isYouTubeUrl(youtubeUrl)) {
            Integer target = QualityService.targetHeightFromQuality(quality);
            if (target != null) {
                args.add("--format-sort");
                args.add("res:" + target);
                args.add("--format-sort-force");
            }
        }
    }

    /**
     * Appends audio quality args (bitrate/compression)
     *
     * @param args        - Argument list to mutate
     * @param audioFormat - Target audio format
     * @param quality     - Requested quality string
     */
    private void addAudioQualityArgs(List<String> args, String audioFormat, String quality) {
        if (quality == null || quality.isBlank())
            return;
        String q = quality.trim().toLowerCase();

        // mp3/aac/m4a: map kbps to CBR with ffmpeg; “Best” -> VBR (q=0)
        if (audioFormat.equalsIgnoreCase("mp3")
                || audioFormat.equalsIgnoreCase("aac")
                || audioFormat.equalsIgnoreCase("m4a")) {

            Matcher m = Pattern.compile("(\\d+)\\s*kbps").matcher(q);
            if (m.find()) {
                String kb = m.group(1);
                args.add("--audio-quality");
                args.add(kb);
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
            args.add("--fixup");
            args.add("never");
            if (q.contains("24")) {
                args.add("--postprocessor-args");
                args.add("ExtractAudio:-c:a pcm_s24le");
            } else if (q.contains("16")) {
                args.add("--postprocessor-args");
                args.add("ExtractAudio:-c:a pcm_s16le");
            }
        }
    }

    /**
     * Executes external process and parses output
     *
     * @param processBuilder - Prepared builder
     * @return True if exit code 0 and not cancelled
     * @throws IOException          - Start/read failure
     * @throws InterruptedException - Wait interrupted
     */
    private boolean executeProcess(ProcessBuilder processBuilder) throws IOException, InterruptedException {
        org.natmp3.config.UserDirs.applyUserEnvironment(processBuilder);
        processBuilder.redirectErrorStream(true);
        processBuilder.environment().put("PYTHONIOENCODING", "utf-8");
        processBuilder.environment().put("PYTHONUTF8", "1");
        Process process = processBuilder.start();
        ytDlpProcess = process;
        Consumer<Process> listener = processListener;
        if (listener != null) {
            listener.accept(process);
        }
        boolean unavailable = false;

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (cancelled) {
                    killTree(process);
                    ytDlpProcess = null;
                    return false;
                }
                logBuilder.append(line).append("\n");
                System.out.println("[ConversionTask] yt-dlp output: " + line);
                if (outputConsumer != null)
                    outputConsumer.accept(line);

                AuthDialog.notifyAuthIssueIfNeeded(line, youtubeUrl, urlValidator);

                String lowerLine = line.toLowerCase();
                if (lowerLine.contains("video is unavailable") || lowerLine.contains("video has been removed") ||
                        lowerLine.contains("video is private") || lowerLine.contains("not available in your country") ||
                        lowerLine.contains("http error 404") || lowerLine.contains("error:[youtube]")) {
                    unavailable = true;
                }

                // Capture output file path from yt-dlp logs
                if (line.contains("[download] Destination:")) {
                    String dest = line.substring(line.indexOf("[download] Destination:") + 23).trim();
                    lastOutputFile = dest;
                } else if (line.contains("[ExtractAudio] Destination:")) {
                    lastOutputFile = line.substring(line.indexOf("[ExtractAudio] Destination:")
                            + "[ExtractAudio] Destination:".length()).trim();
                } else if (line.contains("Writing video metadata as JSON to:")) {
                    String jsonPath = line.substring(line.indexOf("Writing video metadata as JSON to:") + 34).trim();
                    // Replace .info.json with the final chosen video/audio extension
                    String mediaPath = jsonPath.replaceAll("\\.info\\.json$", "." + audioFormat.toLowerCase());
                    lastOutputFile = mediaPath;
                } else if (line.contains("Merging formats into")) {
                    int q1 = line.indexOf('"');
                    int q2 = line.lastIndexOf('"');
                    if (q1 != -1 && q2 > q1) {
                        lastOutputFile = line.substring(q1 + 1, q2);
                    }
                } else if (line.contains("[Metadata] Adding metadata to")) {
                    int q1 = line.indexOf('"');
                    int q2 = line.lastIndexOf('"');
                    if (q1 != -1 && q2 > q1) {
                        lastOutputFile = line.substring(q1 + 1, q2);
                    }
                }
            }
        }

        int exitCode = process.waitFor();
        ytDlpProcess = null;

        if (cancelled || unavailable)
            return false;

        if (exitCode != 0) {
            if (outputConsumer != null) {
                outputConsumer.accept("[ConversionTask] ERROR: yt-dlp exited with code " + exitCode);
            }
            return false;
        }

        return completeSuccessfulProcess();
    }

    /**
     * Completes the process successfully if a usable output file is found.
     *
     * @return true if the process completed successfully, false otherwise.
     */
    boolean completeSuccessfulProcess() {
        File usable = findUsableOutputCandidate();
        if (usable != null) {
            lastOutputFile = usable.getAbsolutePath();
            MediaFileHelper.cleanupTempSidecarsOnly(lastOutputFile);
            MediaFileHelper.cleanupTempRunTokenArtifacts(this.runToken);
            return true;
        }

        String message = "ERROR: yt-dlp completed without producing a usable output file for this conversion.";
        logBuilder.append(message).append("\n");
        System.err.println("[ConversionTask] " + message);
        return false;
    }

    /**
     * Finds a usable output file belonging to this run.
     *
     * @return A usable output file if found, null otherwise.
     */
    private File findUsableOutputCandidate() {
        try {
            String ext = (audioFormat != null) ? audioFormat.trim().toLowerCase() : null;
            if (ext == null || ext.isBlank())
                return null;

            // Prefer lastOutputFile only when it is this run's FINAL file: requested
            // extension,
            // not an intermediate stream (e.g. the downloaded .mp4 when audio extraction
            // failed)
            if (lastOutputFile != null && !lastOutputFile.isBlank()) {
                File f = new File(lastOutputFile);
                String lowerName = f.getName().toLowerCase();
                boolean rightExtension = matchesOutputExtension(lowerName, ext);
                boolean intermediate = lowerName.matches(".*\\.f\\d+\\..+");
                if (rightExtension && !intermediate && isUsableOutputFile(f) && belongsToThisRun(f))
                    return f;
            }

            File dir = new File(outputPath);
            if (!dir.exists() || !dir.isDirectory())
                return null;

            File[] files = dir.listFiles((d, name) -> {
                if (name == null)
                    return false;
                String lower = name.toLowerCase();
                if (lower.endsWith(".info.json") || lower.endsWith(".part") || lower.endsWith(".ytdl"))
                    return false;
                if (lower.matches(".*\\.f\\d+\\..+"))
                    return false;
                return matchesOutputExtension(lower, ext);
            });
            if (files == null || files.length == 0)
                return null;

            return Arrays.stream(files)
                    .filter(this::isUsableOutputFile)
                    .filter(this::belongsToThisRun)
                    .max(Comparator.comparingLong(File::lastModified))
                    .orElse(null);
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Checks if the given file name matches the expected output extension for the
     * specified format.
     *
     * @param lowerName - The lowercased file name to check.
     * @param format    - The desired output format.
     * @return true if the file name matches the expected extension, false
     *         otherwise.
     */
    private static boolean matchesOutputExtension(String lowerName, String format) {
        return lowerName.endsWith("." + format)
                || ("aac".equals(format) && lowerName.endsWith(".m4a"));
    }

    /**
     * Only files produced by this conversion may count as its output; without this,
     * a file left
     * by an earlier conversion in the same folder made a failed run look
     * successful.
     * 
     * @param f - The file to check if it belongs to this conversion run.
     */
    private boolean belongsToThisRun(File f) {
        if (f == null)
            return false;
        boolean customTemplate = fixedOutputTemplate != null && !fixedOutputTemplate.isBlank();
        if (!customTemplate) {
            return runToken != null && f.getName().contains("_" + runToken + ".");
        }
        String stem = getFixedOutputStem();
        return stem != null && f.getName().startsWith(stem + ".")
                && (startedAtMs <= 0 || f.lastModified() >= startedAtMs - 2000L);
    }

    /**
     * Generates the next unique run token.
     *
     * @return A string representing the next run token.
     */
    private static String nextRunToken() {
        return Long
                .toString(LAST_RUN_TOKEN.updateAndGet(previous -> Math.max(System.currentTimeMillis(), previous + 1)));
    }

    /**
     * Checks if a file is a usable output file.
     *
     * @param f - The file to check.
     * @return true if the file is usable, false otherwise.
     */
    private boolean isUsableOutputFile(File f) {
        try {
            // Aceita arquivos válidos maiores que 1 KB (1024 bytes)
            return f != null && f.exists() && f.isFile() && f.length() > 1024;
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
            return "bestvideo*+bestaudio/best";
        }
        return "bestvideo*+bestaudio/best";
    }

    /**
     * Cancels conversion and cleans temps
     */
    public void cancel() {
        cancelled = true;

        String cancelMessage = LanguageConfig.getInstance().getString("error.cancelled");
        if (outputConsumer != null) {
            outputConsumer.accept(cancelMessage != null && !cancelMessage.isBlank() ? cancelMessage
                    : "Error: Conversion cancelled by user.");
        }
        new Thread(this::terminateAndClean, "conversion-cancel").start();
    }

    /**
     * Cancels the conversion and waits for the cleanup to complete.
     */
    public void cancelAndWait() {
        cancelled = true;
        terminateAndClean();
    }

    /**
     * Terminates all associated processes and cleans up temporary files.
     */
    private void terminateAndClean() {
        killTree(ytDlpProcess);
        for (Process p : ffmpegProcesses) {
            killTree(p);
        }
        ffmpegProcesses.clear();
        deleteRunFiles();
    }

    /**
     * Cleans up run files after a failed conversion.
     */
    public void cleanupArtifactsAfterFailure() {
        deleteRunFiles();
    }

    /**
     * Deletes the run files associated with this conversion task.
     *
     * @return True if the run files were successfully deleted, false otherwise.
     */
    public boolean deleteRunFiles() {
        return RunJournal.deleteRunFiles(outputPath, runToken, getFixedOutputStem());
    }

    /**
     * Kills the given process and all its descendants.
     *
     * @param process - The root process to kill
     */
    public static void killTree(Process process) {
        if (process == null)
            return;
        try {
            ProcessHandle root = process.toHandle();
            root.descendants().forEach(ProcessHandle::destroyForcibly);
            root.destroyForcibly();
            process.waitFor(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
        }
    }

    /**
     * Returns the fixed output stem derived from the fixed output template.
     *
     * @return The fixed output stem, or null if unavailable.
     */
    public String getFixedOutputStem() {
        if (fixedOutputTemplate == null || fixedOutputTemplate.isBlank())
            return null;
        String name = new File(fixedOutputTemplate).getName();
        int idx = name.indexOf(".%(ext)s");
        return idx > 0 ? name.substring(0, idx) : null;
    }

    /**
     * Sets the process listener for this conversion task.
     *
     * @param processListener - The consumer to handle process events
     */
    public void setProcessListener(Consumer<Process> processListener) {
        this.processListener = processListener;
    }

    /**
     * Safely deletes a file with retries if initial delete fails.
     *
     * @param f - File to delete
     */
    public static void safeDelete(File f) {
        try {
            if (f != null && f.exists()) {
                if (!f.delete()) {
                    retryDelete(f, 3, 500);
                }
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Retry delete single file
     *
     * @param file      - Target file
     * @param triesLeft - Attempts left
     * @param delayMs   - Delay ms
     */
    private static void retryDelete(File file, int triesLeft, int delayMs) {
        if (triesLeft <= 0)
            return;
        new Thread(() -> {
            try {
                Thread.sleep(delayMs);
                if (file.exists() && !file.delete()) {
                    retryDelete(file, triesLeft - 1, delayMs);
                }
            } catch (InterruptedException ignored) {
            }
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
     * Returns the unique run token for this task.
     * 
     * @return the run token string
     */
    public String getRunToken() {
        return runToken;
    }

    /**
     * Gets the output directory path for this conversion task.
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
        if (proc != null)
            ffmpegProcesses.add(proc);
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