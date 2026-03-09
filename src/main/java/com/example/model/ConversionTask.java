package com.example.model;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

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
    // NEW: sessão e token
    private long startedAtMs = 0L;
    private String sanitizedQualityToken;
    private StringBuilder logBuilder = new StringBuilder();
    private volatile boolean cancelled = false;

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
        this.youtubeUrl = youtubeUrl;
        this.outputPath = Paths.get(outputPath).toString();
        this.audioFormat = audioFormat;
        this.quality = quality;
        this.status = "Pending";
        this.outputConsumer = outputConsumer;
        this.croppedThumbnailPath = croppedThumbnailPath;
        // NEW: cache do token de qualidade (mesmo padrão do -o)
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
            // NEW: marca início da sessão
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

        boolean isVideoFormat = audioFormat.equalsIgnoreCase("mp4")
                || audioFormat.equalsIgnoreCase("mkv")
                || audioFormat.equalsIgnoreCase("avi")
                || audioFormat.equalsIgnoreCase("mov");

        String sanitizedQuality = (quality != null && !quality.isBlank())
            ? quality.replaceAll("[^a-zA-Z0-9]", "_")
            : "Best";
        if (isVideoFormat) {
            String formatSelector = getVideoFormatSelectorWithQuality(audioFormat, quality);
            java.util.List<String> args = new java.util.ArrayList<>();
            args.addAll(java.util.List.of(
                "yt-dlp",
                "--no-check-certificate",
                "--no-playlist",
                "--format", formatSelector,
                "--write-info-json",
                "--add-metadata",
                "--force-overwrites",
                "--cookies", "cookies.txt",
                "-o", outputPath + "/%(title)s_" + sanitizedQuality + ".%(ext)s",
                youtubeUrl
            ));
            if (audioFormat.equalsIgnoreCase("mkv")) args.addAll(java.util.List.of("--merge-output-format", "mkv"));
            if (audioFormat.equalsIgnoreCase("mp4")) args.addAll(java.util.List.of("--merge-output-format", "mp4"));
            if (audioFormat.equalsIgnoreCase("avi") || audioFormat.equalsIgnoreCase("mov"))
                args.addAll(java.util.List.of("--recode-video", audioFormat.toLowerCase()));
            processBuilder = new ProcessBuilder(args);
            boolean success = executeProcess(processBuilder);
            if (!success && !cancelled) {
                java.util.List<String> argsFallback = new java.util.ArrayList<>();
                argsFallback.addAll(java.util.List.of(
                    "yt-dlp",
                    "--no-check-certificate",
                    "--no-playlist",
                    "--format", getVideoFormatSelector(audioFormat),
                    "--write-info-json",
                    "--add-metadata",
                    "--force-overwrites",
                    "--cookies", "cookies.txt",
                    "-o", outputPath + "/%(title)s.%(ext)s",
                    youtubeUrl
                ));
                if (audioFormat.equalsIgnoreCase("mkv")) argsFallback.addAll(java.util.List.of("--merge-output-format", "mkv"));
                if (audioFormat.equalsIgnoreCase("mp4")) argsFallback.addAll(java.util.List.of("--merge-output-format", "mp4"));
                if (audioFormat.equalsIgnoreCase("avi") || audioFormat.equalsIgnoreCase("mov"))
                    argsFallback.addAll(java.util.List.of("--recode-video", audioFormat.toLowerCase()));
                processBuilder = new ProcessBuilder(argsFallback);
                return executeProcess(processBuilder);
            }
            return success;
        } else {
            java.util.List<String> args = new java.util.ArrayList<>();
            args.addAll(java.util.List.of(
                "yt-dlp",
                "--no-check-certificate",
                "--no-playlist",
                "-x",
                "--audio-format", audioFormat,
                "--write-info-json",
                "--add-metadata",
                "--force-overwrites",
                "--cookies", "cookies.txt",
                "-o", outputPath + "/%(title)s_" + sanitizedQuality + ".%(ext)s",
                youtubeUrl
            ));
            addAudioQualityArgs(args, audioFormat, quality);
            processBuilder = new ProcessBuilder(args);
            boolean success = executeProcess(processBuilder);
            if (!success && !cancelled) {
                java.util.List<String> argsFallback = new java.util.ArrayList<>();
                argsFallback.addAll(java.util.List.of(
                    "yt-dlp",
                    "--no-check-certificate",
                    "--no-playlist",
                    "-x",
                    "--audio-format", audioFormat,
                    "--write-info-json",
                    "--add-metadata",
                    "--force-overwrites",
                    "--cookies", "cookies.txt",
                    "-o", outputPath + "/%(title)s.%(ext)s",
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
    private volatile Process ytDlpProcess = null;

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
                    if (outputConsumer != null) outputConsumer.accept("Error: Video unavailable or removed.");
                }

                // Captura destinos (várias formas emitidas pelo yt-dlp)
                if (line.contains("] Destination: ")) {
                    String dest = line.substring(line.indexOf("] Destination: ") + 15).trim();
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
                        // fallback simples (após ':')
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
        if (exitCode != 0) {
            if (outputConsumer != null) outputConsumer.accept("Error: yt-dlp exited with code " + exitCode + ". See log for details.");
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
     * Full accumulated log
     *
     * @return Log text
     */
    public String getLog() {
        return logBuilder.toString();
    }

    /**
     * Cancels conversion and cleans temps
     */
    public void cancel() {
        cancelled = true;
        if (outputConsumer != null) {
            outputConsumer.accept("Error: Conversion cancelled by user.");
        }
        // encerra yt-dlp/ffmpeg
        try {
            Process p = ytDlpProcess;
            if (p != null) p.destroyForcibly();
        } catch (Exception ignored) {}
        for (Process p : ffmpegProcesses) {
            try { p.destroyForcibly(); } catch (Exception ignored) {}
        }
        ffmpegProcesses.clear();

        // NEW: limpeza agressiva imediata
        deleteArtifactsOnCancel();

        // NEW: segunda passada após 2s (locks)
        new Thread(() -> {
            try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
            deleteArtifactsOnCancel();
        }).start();
    }

    // NEW: limpeza de todos os artefatos desta conversão
    private void deleteArtifactsOnCancel() {
        try {
            File dir = new File(outputPath);
            if (!dir.exists() || !dir.isDirectory()) return;

            String baseNoExt = null;
            if (lastOutputFile != null && !lastOutputFile.isBlank()) {
                File out = new File(lastOutputFile);
                baseNoExt = lastOutputFile.replaceAll("\\.[^.]+$", "");
                // remove destino parcial se existir
                safeDelete(out);
                // remove json e ytdl do mesmo base
                safeDelete(new File(baseNoExt + ".info.json"));
                safeDelete(new File(baseNoExt + ".ytdl"));
                // às vezes yt-dlp usa .temp extensões próximas ao base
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

                // Regra: temp sempre apaga; arquivos associados por base/qualidade e recentes também
                if (isTempExt || (isRecent && (matchesBase || matchesQuality))) {
                    safeDelete(f);
                }
            }
        } catch (Exception ignored) {}
    }

    // NEW: delete com retry leve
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
     * Deletes temp files with retry
     *
     * @param outputPath - Directory path
     * @param youtubeUrl - Source URL
     * @param maxTries - Remaining attempts
     * @param delayMs - Delay between retries
     */
    private void tryDeleteTempFilesWithRetry(String outputPath, String youtubeUrl, int maxTries, int delayMs) {
        try {
            File dir = new File(outputPath);
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        String name = f.getName();
                        // Del any .webm made in last 3h
                        if (name.endsWith(".webm") && f.lastModified() > System.currentTimeMillis() - 3 * 60 * 60 * 1000) {
                            if (!f.delete()) {
                                retryDelete(f, maxTries - 1, delayMs);
                            }
                        }
                        // Del recent .mp3, .part, .info.json files
                        if ((name.endsWith(".mp3") || name.endsWith(".part") || name.endsWith(".info.json"))
                            && f.lastModified() > System.currentTimeMillis() - 60 * 60 * 1000) {
                            if (!f.delete()) {
                                retryDelete(f, maxTries - 1, delayMs);
                            }
                        }
                    }
                }
            }
        } catch (Exception ex) {
            System.out.println("Error while trying to delete temporary files: " + ex.getMessage());
        }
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

    /**
     * Resolves target height
     *
     * @param q - Quality string
     * @return Height or 0
     */
    private int targetHeight(String q) {
        String s = q.toLowerCase();
        if (s.contains("2160")) return 2160; // 4K
        if (s.contains("1440")) return 1440; // 2K
        return 0;
    }

    /**
     * Upscales video via FFmpeg
     *
     * @param in - Input file
     * @param out - Output file
     * @param targetH - Target height
     * @throws IOException - FFmpeg start failure
     * @throws InterruptedException - FFmpeg wait interrupted
     */
    private void upscaleWithFfmpeg(String in, String out, int targetH) throws IOException, InterruptedException {
        String enc = pickBestVideoEncoder();
        if (enc == null) {
            if (outputConsumer != null) {
                outputConsumer.accept("Warning: No H.264/HEVC encoder found in FFmpeg. Skipping upscale.");
            }
            return;
        }

        java.util.List<String> args = new java.util.ArrayList<>();
        args.add("ffmpeg"); args.add("-y");
        args.add("-i"); args.add(in);
        args.add("-vf"); args.add("scale=-2:" + targetH + ":flags=lanczos");
        args.add("-pix_fmt"); args.add("yuv420p");
        args.add("-c:v"); args.add(enc);

        if ("libx264".equals(enc)) {
            args.add("-crf"); args.add("18");
            args.add("-preset"); args.add("slow");
        } else if ("libx265".equals(enc)) {
            args.add("-crf"); args.add("20");
            args.add("-preset"); args.add("slow");
        }
        args.add("-c:a"); args.add("copy");
        args.add(out);

        ProcessBuilder pb = new ProcessBuilder(args);
        executeProcess(pb);
    }

    /**
     * Picks best available video encoder
     *
     * @return Encoder name or null
     */
    private String pickBestVideoEncoder() {
        java.util.List<String> encoders = listFfmpegEncoders();

        String os = System.getProperty("os.name", "").toLowerCase();
        java.util.List<String> order = new java.util.ArrayList<>();

        if (os.contains("mac")) {
            order.add("h264_videotoolbox");
            order.add("hevc_videotoolbox");
        } else if (os.contains("win")) {
            order.add("h264_nvenc");
            order.add("hevc_nvenc");
            order.add("h264_qsv");
        } else {
            order.add("h264_nvenc");
            order.add("hevc_nvenc");
            order.add("h264_vaapi");
            order.add("hevc_vaapi");
            order.add("h264_qsv");
        }
        order.add("libx264");
        order.add("libx265");

        for (String cand : order) {
            if (hasEncoder(encoders, cand)) return cand;
        }
        return null;
    }

    /**
     * Checks if encoder is present
     *
     * @param encList - Encoder lines
     * @param name - Encoder name
     * @return True if found
     */
    private boolean hasEncoder(java.util.List<String> encList, String name) {
        if (encList == null || encList.isEmpty()) return false;
        for (String line : encList) {
            if (line.contains(" " + name + " ") || line.endsWith(" " + name) || line.startsWith(" " + name + " ")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Lists FFmpeg encoders
     *
     * @return Lines output from ffmpeg -encoders
     */
    private java.util.List<String> listFfmpegEncoders() {
        try {
            ProcessBuilder pb = new ProcessBuilder("ffmpeg", "-hide_banner", "-encoders");
            pb.redirectErrorStream(true);
            Process p = pb.start();
            java.util.List<String> lines = new java.util.ArrayList<>();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) {
                    lines.add(line);
                }
            }
            p.waitFor();
            return lines;
        } catch (Exception e) {
            if (outputConsumer != null) outputConsumer.accept("Warning: Unable to list FFmpeg encoders: " + e.getMessage());
            return java.util.Collections.emptyList();
        }
    }
}