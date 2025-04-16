package com.example.controller;

public class ConversionEntry {
    private String youtubeUrl;
    private String title;
    private String artist;
    private String album;
    private String thumbnail;
    private double progress;
    private boolean isCompleted;
    private String filePath;

    public ConversionEntry(String youtubeUrl) {
        this.youtubeUrl = youtubeUrl;
        this.title = null;
        this.artist = null;
        this.album = null;
        this.thumbnail = null;
        this.progress = 0.0;
        this.isCompleted = false;
    }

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
    public boolean isCompleted() { return isCompleted; }
    public void setCompleted(boolean isCompleted) { this.isCompleted = isCompleted; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
}