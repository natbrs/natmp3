package com.example.controller.services.media;

import com.example.controller.models.AudioMetadata;
import com.example.controller.models.ConversionEntry;
import com.example.controller.services.metadata.MetadataProcessor;
import com.example.controller.services.metadata.MetadataEdit;
import com.example.controller.services.validation.UrlValidator;
import com.example.controller.storage.HistoryManager;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

/*
 * CoverArtService handles fetching, cropping, and embedding cover art into audio files.
 */
public class CoverArtService {

    private final ThumbnailManager thumbnailManager;
    private final MetadataProcessor metadataProcessor;
    private final UrlValidator urlValidator;
    private final ListView<ConversionEntry> historyListView;
    private final ObservableList<ConversionEntry> conversionHistory;
    private final ExecutorService executor;
    private final HistoryManager historyManager;

    /**
     * Constructor for CoverArtService
     * 
     * @param thumbnailManager - Service to manage thumbnail fetching and processing
     * @param metadataProcessor - Service to process audio metadata
     * @param urlValidator - Service to validate and extract information from URLs
     * @param historyListView - ListView to display conversion history
     * @param conversionHistory - ObservableList to manage conversion history
     * @param executor - ExecutorService for asynchronous tasks
     * @param historyManager - Service to manage conversion history
     * @param metadataEdit - Service to edit metadata
     */
    public CoverArtService(ThumbnailManager thumbnailManager,
        MetadataProcessor metadataProcessor,
        UrlValidator urlValidator,
        ListView<ConversionEntry> historyListView,
        ObservableList<ConversionEntry> conversionHistory,
        ExecutorService executor,
        HistoryManager historyManager,
        MetadataEdit metadataEdit
    ) {
        this.thumbnailManager = thumbnailManager;
        this.metadataProcessor = metadataProcessor;
        this.urlValidator = urlValidator;
        this.historyListView = historyListView;
        this.conversionHistory = conversionHistory;
        this.executor = executor;
        this.historyManager = historyManager;
    }

    /**
     * Builds a base name for the thumbnail file.
     * 
     * @param entry - ConversionEntry object
     * @param fallbackTitle - Fallback title if entry title is not available
     * @return Base name for the thumbnail file
     */
    private String buildThumbBase(ConversionEntry entry, String fallbackTitle) {
        String title = (fallbackTitle != null && !fallbackTitle.isBlank())
            ? fallbackTitle
            : MediaFileHelper.extractTitleFromFilename(entry.getFilePath());
        String fmt = (entry != null && entry.getFormat() != null && !entry.getFormat().isBlank())
            ? entry.getFormat().toLowerCase()
            : "audio";
        String videoId = urlValidator.extractVideoId(entry.getYoutubeUrl());
        if (videoId == null || videoId.isBlank()) videoId = "vid";

        return String.format("%s_%s_%s", (title != null ? title : "cover"), videoId, fmt);
    }

    /**
     * Searches, fetches, crops and saves thumbnail for the given conversion entry
     * 
     * @param entry - ConversionEntry object
     * @return thumbLocal - Path to the saved thumbnail or null if failed
     * @return null - if no thumbnail found
     */
    public String fetchAndCropThumbnail(ConversionEntry entry) {
        try {
            // If entry already has a thumbnail, return it
            if (entry.getThumbnail() != null && !entry.getThumbnail().isBlank()) {
                return entry.getThumbnail();
            }

            String filePath = entry.getFilePath();
            String thumbLocal = null;

            if (filePath != null) {
                String infoJsonPath = filePath.replaceAll("\\.[^.]+$", ".info.json");
                File infoJson = new File(infoJsonPath);
                if (infoJson.exists()) {
                    AudioMetadata md = metadataProcessor.extractMetadataFromJson(infoJsonPath);
                    if (md != null) {
                        metadataProcessor.updateEntryWithMetadata(entry, md);
                        if (md.getThumbnailUrl() != null && !md.getThumbnailUrl().isBlank()) {
                            String baseName = buildThumbBase(entry, md.getTitle());
                            thumbLocal = thumbnailManager.cropAndSaveThumbnail(md.getThumbnailUrl(), "thumbs", baseName, entry.getQuality());
                        }
                    }
                }
            }
            if (thumbLocal == null) {
                String vid = urlValidator.extractVideoId(entry.getYoutubeUrl());
                if (vid != null) {
                    String[] candidates = new String[] {
                        "https://img.youtube.com/vi/" + vid + "/maxresdefault.jpg",
                        "https://img.youtube.com/vi/" + vid + "/hqdefault.jpg"
                    };
                    String baseName = buildThumbBase(entry, null);
                    for (String url : candidates) {
                        try {
                            String p = thumbnailManager.cropAndSaveThumbnail(url, "thumbs", baseName, entry.getQuality());
                            if (p != null) { thumbLocal = p; break; }
                        } catch (IOException ignored) {}
                    }
                }
            }
            if (thumbLocal != null) {
                entry.setThumbnail(thumbLocal);
            }
            return thumbLocal;
        } catch (Exception e) {
            System.out.println("fetchAndCropThumbnail error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Embeds cover art into audio file associated with the ConversionEntry
     * 
     * @param entry - ConversionEntry object
     */
    public void postProcessAudioWithCover(ConversionEntry entry) {
        if (entry == null) return;
        if (entry.getThumbnail() != null && !entry.getThumbnail().isBlank()) return;
        try {
            String thumbLocal = fetchAndCropThumbnail(entry);
            if (thumbLocal != null) {
                entry.setThumbnail(thumbLocal);
                Platform.runLater(() -> {
                    if (historyListView != null) historyListView.refresh();
                });
            }
        } catch (Exception ignored) {}
    }

    /**
     * Processes thumbnail for given metadata
     *
     * @param metadata - AudioMetadata object containing thumbnail information
     * @param downloadDirectory - Directory to save the processed thumbnail
     * @return Path to the processed thumbnail
     */
    public String processThumbnailForEntry(AudioMetadata metadata, String downloadDirectory, ConversionEntry entry) {
        try {
            if (entry.getThumbnail() != null && !entry.getThumbnail().isBlank()) {
                return entry.getThumbnail();
            }

            String thumbnailUrl = metadata.getThumbnailUrl();
            if (thumbnailUrl != null && !thumbnailUrl.isEmpty()) {
                String jpgThumbnailUrl = thumbnailUrl.replace("vi_webp", "vi").replace(".webp", ".jpg");
                String baseName = buildThumbBase(entry, metadata.getTitle());
                return thumbnailManager.cropAndSaveThumbnail(jpgThumbnailUrl, downloadDirectory, baseName, entry.getQuality());
            }
        } catch (Exception e) {
            System.out.println("Error processing thumbnail: " + e.getMessage());
        }
        return thumbnailManager.getDefaultThumbnailPath();
    }

    /**
     * Builds FFmpeg metadata arguments from ConversionEntry
     * 
     * @param entry - ConversionEntry object
     * @return List of FFmpeg metadata arguments
     */
    private List<String> buildMetadataArgs(ConversionEntry entry) {
        List<String> args = new ArrayList<>();
        if (entry == null) return args;

        String title  = MetadataProcessor.escapeMetadata(entry.getTitle());
        String artist = MetadataProcessor.escapeMetadata(entry.getArtist());
        String album  = MetadataProcessor.escapeMetadata(entry.getAlbum());
        String year   = MetadataProcessor.escapeMetadata(entry.getYear());
        String genre  = MetadataProcessor.escapeMetadata(entry.getGenre());
        String comment= MetadataProcessor.escapeMetadata(entry.getComment());

        if (title != null && !title.isBlank())   { args.add("-metadata"); args.add("title=" + title); }
        if (artist != null && !artist.isBlank()) { args.add("-metadata"); args.add("artist=" + artist); }
        if (album != null && !album.isBlank())   { args.add("-metadata"); args.add("album=" + album); }
        if (year != null && !year.isBlank())     { args.add("-metadata"); args.add("date=" + year); }
        if (genre != null && !genre.isBlank())   { args.add("-metadata"); args.add("genre=" + genre); }
        if (comment != null && !comment.isBlank()){ args.add("-metadata"); args.add("comment=" + comment); }
        return args;
    }

    /**
     * Embeds thumbnail into audio file
     * 
     * @param audioPath - Path to the audio file
     * @param coverPath - Path to the cover image
     * @param entry - ConversionEntry object containing metadata
     */
    public void embedThumbnailIntoAudio(String audioPath, String coverPath, ConversionEntry entry) {
        if (audioPath == null || coverPath == null) return;
        File audioFile = new File(audioPath);
        File coverFile = new File(coverPath);
        if (!audioFile.exists() || !coverFile.exists()) return;

        String ext = MediaFileHelper.getFileExtension(audioPath);
        if (ext == null) return;
        File outTmp = new File(audioFile.getParentFile(), audioFile.getName() + ".tmp_embed." + ext);
        List<String> meta = buildMetadataArgs(entry);
        List<String> cmd = new ArrayList<>();

        // Build FFmpeg command
        cmd.add("ffmpeg"); cmd.add("-y");
        cmd.add("-i"); cmd.add(audioFile.getAbsolutePath());
        cmd.add("-i"); cmd.add(coverFile.getAbsolutePath());
        
        // Map audio and video streams
        cmd.add("-map"); cmd.add("0:a");
        cmd.add("-map"); cmd.add("1:v");

        switch (ext) {
            case "mp3" -> {
                cmd.add("-c:a"); cmd.add("copy");
                cmd.add("-c:v"); cmd.add("copy");
                cmd.add("-id3v2_version"); cmd.add("3");
                cmd.add("-write_id3v1"); cmd.add("1");
            }
            case "flac" -> {
                cmd.add("-c:a"); cmd.add("copy");
                cmd.add("-c:v"); cmd.add("copy");
            }
            case "m4a", "aac" -> {
                cmd.add("-c:a"); cmd.add("copy");
                cmd.add("-c:v"); cmd.add("copy");
            }
            case "wav" -> {
                cmd.add("-c:a"); cmd.add("copy");
                cmd.add("-c:v"); cmd.add("copy");
            }
            default -> { return; }
        }
        // Set cover art metadata
        cmd.add("-metadata:s:v"); cmd.add("title=Album cover");
        cmd.add("-metadata:s:v"); cmd.add("comment=Cover (front)");
        cmd.add("-disposition:v"); cmd.add("attached_pic");
        cmd.addAll(meta);
        cmd.add(outTmp.getAbsolutePath());

        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (BufferedReader r = new BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                while (r.readLine() != null) { }
            }
            int code = p.waitFor();
            if (code == 0 && outTmp.exists() && outTmp.length() > 0) {
                File bak = new File(audioFile.getParentFile(), audioFile.getName() + ".bak");
                boolean renamed = audioFile.renameTo(bak);
                if (renamed) {
                    if (outTmp.renameTo(audioFile)) {
                        bak.delete();
                        // update confirmed thumbnail
                        entry.setThumbnail(coverPath);
                    } else {
                        bak.renameTo(audioFile);
                        outTmp.delete();
                    }
                }
            } else {
                outTmp.delete();
            }
        } catch (Exception e) {
            outTmp.delete();
            System.out.println("Embed cover error: " + e.getMessage());
        }
    }

    /**
     * Updates the cover art for a conversion entry and optionally embeds it into the audio file.
     * 
     * @param entry - ConversionEntry to update
     * @param newImagePath - Path to the new cover image
     * @param embed - Whether to embed the cover art into the audio file
     */
    public void updateCoverArt(ConversionEntry entry, String newImagePath, boolean embed) {
        if (entry == null || newImagePath == null || newImagePath.isBlank()) return;
        entry.setThumbnail(newImagePath);

        Platform.runLater(() -> {
            if (historyListView != null) historyListView.refresh();
        });

        if (embed && entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
            executor.submit(() -> {
                try {
                    String ext = MediaFileHelper.getFileExtension(entry.getFilePath());
                    if (ext != null && (ext.equals("mp3") || ext.equals("m4a") || ext.equals("aac")
                            || ext.equals("flac") || ext.equals("wav"))) {
                        embedThumbnailIntoAudio(entry.getFilePath(), newImagePath, entry);
                    }
                } catch (Exception ignored) {}
                Platform.runLater(() -> {
                    if (historyListView != null) historyListView.refresh();
                });
            });
        }

        try { historyManager.saveConversionHistory(conversionHistory); } catch (Exception ignored) {}
    }
}