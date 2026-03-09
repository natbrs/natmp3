package com.example.controller.models;

/*
 * Class representing metadata for an audio track.
 */
public class AudioMetadata {
    private final String title;
    private final String artist;
    private final String album;
    private final String thumbnailUrl;
    private final String year;
    private final String genre;
    private final int durationSeconds;
    private final String comment;

    /**
     * Constructor to initialize all fields of AudioMetadata
     *
     * @param title - The title of the audio track
     * @param artist - The artist of the audio track
     * @param album - The album of the audio track
     * @param thumbnailUrl - The URL of the thumbnail image
     * @param year - The release year of the audio track
     * @param genre - The genre of the audio track
     * @param durationSeconds The duration of the audio track in seconds
     * @param comment - The comment of the audio track
     */
    public AudioMetadata(String title, String artist, String album, String thumbnailUrl,
                        String year, String genre, int durationSeconds, String comment) {
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.thumbnailUrl = thumbnailUrl;
        this.year = year;
        this.genre = genre;
        this.durationSeconds = durationSeconds;
        this.comment = comment;
    }

    // Getters
    public String getTitle() { return title; }
    public String getArtist() { return artist; }
    public String getAlbum() { return album; }
    public String getThumbnailUrl() { return thumbnailUrl; }
    public String getYear() { return year; }
    public String getGenre() { return genre; }
    public int getDurationSeconds() { return durationSeconds; }
    public String getComment() { return comment; }
}