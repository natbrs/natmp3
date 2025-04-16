package com.example.model;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;

public class ConversionTask {
    private String youtubeUrl;
    private String outputPath;
    private String status;
    private Consumer<String> outputConsumer;

    public ConversionTask(String youtubeUrl, String outputPath, Consumer<String> outputConsumer) {
        this.youtubeUrl = youtubeUrl;
        this.outputPath = Paths.get(outputPath).toString();
        this.status = "Pending";
        this.outputConsumer = outputConsumer;
    }

    public void startConversion() {
        try {
            prepareOutputDirectory();
            boolean success = downloadWithYtDlp();
            status = success ? "Conversion completed successfully." : "Failed to download MP3.";
            if (outputConsumer != null) outputConsumer.accept("Status: " + status);
        } catch (Exception e) {
            if (outputConsumer != null) outputConsumer.accept("Error: " + e.getMessage());
            status = "Error: " + e.getMessage();
        }
    }

    private void prepareOutputDirectory() throws IOException {
        Path directory = Paths.get(outputPath);
        if (Files.exists(directory)) {
            if (!Files.isDirectory(directory)) {
                Path backup = Paths.get(outputPath + ".bak");
                Files.move(directory, backup);
                if (outputConsumer != null) outputConsumer.accept("Existing file renamed to: " + backup);
                Files.createDirectories(directory);
            }
        } else {
            Files.createDirectories(directory);
        }
    }

    private boolean downloadWithYtDlp() throws IOException, InterruptedException {
        ProcessBuilder processBuilder = new ProcessBuilder(
            "yt-dlp",
            "--extract-audio",
            "--audio-format", "mp3",
            "--embed-metadata",
            "--embed-thumbnail",
            "--write-info-json",
            "--force-overwrites",
            "--cookies-from-browser", "firefox",
            "--force-generic-extractor",
            "-o", outputPath + "/%(title)s.%(ext)s",
            youtubeUrl
        );

        processBuilder.redirectErrorStream(true);
        Process process = processBuilder.start();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println("yt-dlp output: " + line);
                if (outputConsumer != null) outputConsumer.accept(line);
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            if (outputConsumer != null) outputConsumer.accept("yt-dlp exited with code: " + exitCode);
            return false;
        }
        return true;
    }

    public String getStatus() {
        return status;
    }

    public String getOutputPath() {
        return outputPath;
    }
}