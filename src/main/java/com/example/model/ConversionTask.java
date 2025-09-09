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
import javafx.application.Platform;

public class ConversionTask {
    private String youtubeUrl;
    private String outputPath;
    private String status;
    private Consumer<String> outputConsumer;
    private String croppedThumbnailPath;
    private String audioFormat;
    private StringBuilder logBuilder = new StringBuilder();
    private volatile boolean cancelled = false;
    private volatile Process ffmpegProcess = null;
    private final List<Process> ffmpegProcesses = new CopyOnWriteArrayList<>();

    public ConversionTask(String youtubeUrl, String outputPath, String audioFormat, Consumer<String> outputConsumer, String croppedThumbnailPath) {
        this.youtubeUrl = youtubeUrl;
        this.outputPath = Paths.get(outputPath).toString();
        this.audioFormat = audioFormat;
        this.status = "Pending";
        this.outputConsumer = outputConsumer;
        this.croppedThumbnailPath = croppedThumbnailPath;
    }

    public void startConversion(){
        try {
            prepareOutputDirectory();
            boolean success=downloadWithYtDlp();
            status=success ? "Conversion completed successfully." : "Failed to download MP3.";
            if (outputConsumer != null) outputConsumer.accept("Status: " + status);
        } catch (Exception e) {
            if (outputConsumer != null) outputConsumer.accept("Error: " + e.getMessage());
            status = "Error: " + e.getMessage();
        }
    }

    private void prepareOutputDirectory() throws IOException{
        Path directory=Paths.get(outputPath);
        if(Files.exists(directory)){
            if(!Files.isDirectory(directory)){
                Path backup = Paths.get(outputPath + ".bak");
                Files.move(directory, backup);
                if (outputConsumer != null) outputConsumer.accept("Existing file renamed to: " + backup);
                Files.createDirectories(directory);
            }
        } else {
            Files.createDirectories(directory);
        }
    }

    private boolean downloadWithYtDlp() throws IOException, InterruptedException{
        ProcessBuilder processBuilder = new ProcessBuilder(
            "yt-dlp",
            "--no-check-certificate",
            "--no-playlist",
            "--extract-audio",
            "--audio-format", audioFormat,
            "--write-info-json",
            "--force-overwrites",
            "--cookies", "cookies.txt",
            "--add-metadata",
            "-o", outputPath + "/%(title)s.%(ext)s",
            youtubeUrl
        );

        processBuilder.redirectErrorStream(true);
        Process ytDlpProcess = processBuilder.start();
        Process process = ytDlpProcess;

        StringBuilder ytDlpOutput = new StringBuilder();
        boolean unavailable = false;
        String unavailableReason = null;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(process.getInputStream()))){
            String line;
            while((line=reader.readLine())!=null){
                if (cancelled) {
                    process.destroyForcibly(); // Mata o yt-dlp imediatamente
                    break;
                }
                logBuilder.append(line).append("\n");
                System.out.println("yt-dlp output: " + line);
                if (outputConsumer != null) outputConsumer.accept(line);

                // Detect unavailable/removed/private video
                if (line.toLowerCase().contains("video is unavailable") ||
                    line.toLowerCase().contains("video has been removed") ||
                    line.toLowerCase().contains("video is private") ||
                    line.toLowerCase().contains("not available in your country") ||
                    line.toLowerCase().contains("http error 404") ||
                    line.toLowerCase().contains("video unavailable") ||
                    line.toLowerCase().contains("this video is no longer available") ||
                    line.toLowerCase().contains("error: [youtube]") ||
                    line.toLowerCase().contains("error: unable to download video data")) {
                    unavailable = true;
                    unavailableReason = line.trim();
                }

                if (line.startsWith("Error:")) {
                    // Só atualiza se não for cancelado
                    if (!"Error: Conversion cancelled by user.".equals(line)) {
                        status = line;
                        if (outputConsumer != null) outputConsumer.accept(line);
                        logBuilder.append(line).append("\n");
                    }
                }
            }
        }

        int exitCode = process.waitFor();
        if (cancelled) {
            // Não envie erro extra se foi cancelado
            return false;
        }
        if (unavailable) {
            if (outputConsumer != null) outputConsumer.accept("Error: Video unavailable or removed.");
            return false;
        }
        if (exitCode != 0) {
            if (outputConsumer != null) outputConsumer.accept("Error: yt-dlp exited with code " + exitCode + ". See log for details.");
            return false;
        }

        return true;
    }
    public String getStatus(){
        return status;
    }
    public String getOutputPath(){
        return outputPath;
    }

    public String getLog() {
        return logBuilder.toString();
    }

    public void cancel(){
        cancelled=true;
        if(outputConsumer!=null){
            outputConsumer.accept("Error: Conversion cancelled by user.");
        }
        // Mata todos os FFmpeg
        for (Process p : ffmpegProcesses) {
            try { p.destroyForcibly(); } catch (Exception ignored) {}
        }
        ffmpegProcesses.clear();
        tryDeleteTempFilesWithRetry(outputPath, youtubeUrl, 5, 1500);
        // Tenta novamente após 2 segundos
        new Thread(() -> {
            try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
            tryDeleteTempFilesWithRetry(outputPath, youtubeUrl, 3, 1000);
        }).start();
    }

    /**
     * Try to delete temporary files created by yt-dlp with retries.
     * 
     * @param outputPath - path where the temporary files are located  
     * @param youtubeUrl - YouTube URL to match against the file names
     * @param maxTries - maximum number of retry attempts
     * @param delayMs - delay in milliseconds between retries
     */ 
    private void tryDeleteTempFilesWithRetry(String outputPath, String youtubeUrl, int maxTries, int delayMs){
        try {
            File dir = new File(outputPath);
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        String name = f.getName();
                        // Apaga qualquer .webm criado nas últimas 3 horas
                        if (name.endsWith(".webm") && f.lastModified() > System.currentTimeMillis() - 3 * 60 * 60 * 1000) {
                            if (!f.delete()) {
                                retryDelete(f, maxTries - 1, delayMs);
                            }
                        }
                        // Apaga arquivos .mp3, .part, .info.json recentes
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
            System.out.println("Erro ao tentar excluir arquivos temporários: " + ex.getMessage());
        }
    }

    /**
     * Retry delete a file with a delay and a maximum number of attempts.
     * 
     * @param file - the file to delete
     * @param triesLeft - number of attempts left
     * @param delayMs - delay in milliseconds before retrying
     */
    private void retryDelete(File file, int triesLeft, int delayMs){
        if(triesLeft<=0) return;
        new Thread(()->{
            try{
                Thread.sleep(delayMs);
                if(file.exists() && !file.delete()){
                    retryDelete(file, triesLeft-1, delayMs);}
            } catch (InterruptedException ignored) {}
        }).start();
    }

    public void addFfmpegProcess(Process proc){
        if (proc!=null) ffmpegProcesses.add(proc);
    }
    
    public void clearFfmpegProcesses() {
        ffmpegProcesses.clear();
    }

    public boolean isCancelled() {
        return cancelled;
    }

    // Adicione este método auxiliar:
    private String getSafeTitleFromUrl(String url) {
        // Extrai o ID do vídeo ou parte do título da URL
        int idx = url.indexOf("v=");
        if (idx != -1) {
            String id = url.substring(idx + 2);
            int amp = id.indexOf('&');
            if (amp != -1) id = id.substring(0, amp);
            return id;
        }
        return "";
    }
}