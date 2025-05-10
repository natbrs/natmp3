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
    private String croppedThumbnailPath;
    private String audioFormat;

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
        Process process = processBuilder.start();

        StringBuilder ytDlpOutput = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                ytDlpOutput.append(line).append("\n");
                System.out.println("yt-dlp output: " + line);
                if (outputConsumer != null) outputConsumer.accept(line);
                if (line.contains("[info]")) {
                    System.out.println("Metadata info: " + line);
                }
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            if (outputConsumer != null) outputConsumer.accept("yt-dlp exited with code: " + exitCode);
            System.out.println("yt-dlp error output:\n" + ytDlpOutput.toString());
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
}