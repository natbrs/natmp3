package org.natmp3.controller.models;

public class ConversionEntry{
    private String youtubeUrl;
    private String title;
    private String artist;
    private String album;
    private String thumbnail;
    private double progress;
    private String stageKey;
    private String downloadSpeed;
    private String eta;
    private boolean isCompleted;
    private String filePath;
    private String year;
    private String genre;
    private String comment;
    private String runToken;
    private String outputDir;
    private EntryError errorCode;
    private String errorLog;
    private String errorLogPath;
    private String duration; // format "mm:ss" or "hh:mm:ss"
    private String quality;
    private String format;
    private String sizeDisplay;

    /**
     * Constructor for ConversionEntry
     *
     * @param youtubeUrl - YouTube video URL
     */
    public ConversionEntry(String youtubeUrl) {
        this.youtubeUrl = youtubeUrl;
        this.title = null;
        this.artist = null;
        this.album = null;
        this.thumbnail = null;
        this.progress = 0.0;
        this.isCompleted = false;
    }

    // Getters and Setters
    public String getYoutubeUrl() { return youtubeUrl; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getArtist() { return artist; }
    public void setArtist(String artist) { this.artist = artist; }
    public String getAlbum() { return album; }
    public void setAlbum(String album) { this.album = album; }
    public String getThumbnail() { return thumbnail; }
    public void setThumbnail(String thumbnail) { this.thumbnail = thumbnail; }
    public double getProgress() { return progress; }
    public void setProgress(double progress) { this.progress = progress; }
    public String getDownloadSpeed() { return downloadSpeed; }
    public void setDownloadSpeed(String downloadSpeed) { this.downloadSpeed = downloadSpeed; }
    public String getEta() { return eta; }
    public void setEta(String eta) { this.eta = eta; }
    public String getStageKey() { return stageKey; } 
    public void setStageKey(String stageKey) { this.stageKey = stageKey; }
    public void clearStageState() { this.stageKey = null; this.downloadSpeed = null; this.eta = null; }
    public boolean isCompleted() { return isCompleted; }
    public void setCompleted(boolean completed) { isCompleted = completed; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getYear() { return year; }
    public void setYear(String year) { this.year = year; }
    public String getGenre() { return genre; }
    public void setGenre(String genre) { this.genre = genre; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public String getRunToken() { return runToken; }
    public void setRunToken(String runToken) { this.runToken = runToken; }
    public String getOutputDir() { return outputDir; }
    public void setOutputDir(String outputDir) { this.outputDir = outputDir; }
    public EntryError getErrorCode() { return errorCode; }
    public void setErrorCode(EntryError errorCode) { this.errorCode = errorCode; }
    public boolean hasError() { return errorCode != null; }
    public void clearError() { this.errorCode = null; this.errorLog = null; this.errorLogPath = null; }
    public String getErrorLog() { return errorLog; }
    public void setErrorLog(String errorLog) { this.errorLog = errorLog; }
    public String getErrorLogPath() { return errorLogPath; }
    public void setErrorLogPath(String errorLogPath) { this.errorLogPath = errorLogPath; }
    public String getDuration() { return duration; }
    public void setDuration(String duration) { this.duration = duration; }
    public String getQuality() { return quality; }          
    public void setQuality(String quality) { this.quality = quality; } 
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public String getSizeDisplay() { return sizeDisplay; }
    public void setSizeDisplay(String sizeDisplay) { this.sizeDisplay = sizeDisplay; }

    /*
     * Print FFmpeg metadata details
     */
    public void printFFmpegDetails() {
        System.out.println("FFmpeg title: " + title);
        System.out.println("FFmpeg artist: " + artist);
        System.out.println("FFmpeg album: " + album);
        System.out.println("Quality: " + quality); 
    }
}