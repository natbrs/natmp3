package org.natmp3.controller.services.media;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

import org.natmp3.controller.models.AudioMetadata;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.metadata.MetadataEdit;
import org.natmp3.controller.services.metadata.MetadataProcessor;
import org.natmp3.controller.services.validation.UrlValidator;
import org.natmp3.controller.storage.HistoryManager;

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
     * @param thumbnailManager  - Service to manage thumbnail fetching and
     *                          processing
     * @param metadataProcessor - Service to process audio metadata
     * @param urlValidator      - Service to validate and extract information from
     *                          URLs
     * @param historyListView   - ListView to display conversion history
     * @param conversionHistory - ObservableList to manage conversion history
     * @param executor          - ExecutorService for asynchronous tasks
     * @param historyManager    - Service to manage conversion history
     * @param metadataEdit      - Service to edit metadata
     */
    public CoverArtService(ThumbnailManager thumbnailManager,
            MetadataProcessor metadataProcessor,
            UrlValidator urlValidator,
            ListView<ConversionEntry> historyListView,
            ObservableList<ConversionEntry> conversionHistory,
            ExecutorService executor,
            HistoryManager historyManager,
            MetadataEdit metadataEdit) {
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
     * @param entry         - ConversionEntry object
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
        if (videoId == null || videoId.isBlank())
            videoId = "vid";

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
            if (entry.getThumbnail() != null && !entry.getThumbnail().isBlank()) {
                return entry.getThumbnail();
            }

            String filePath = entry.getFilePath();
            String thumbLocal = null;

            if (filePath != null && !filePath.isBlank()) {
                File mediaFile = new File(filePath);
                String baseName = mediaFile.getName().replaceAll("\\.[^.]+$", "");

                // Possible thumbnail candidates based on yt-dlp's naming conventions
                File[] candidates = {
                        new File(mediaFile.getParent(), baseName + ".jpg"),
                        new File(mediaFile.getParent(), baseName + ".webp"),
                        new File(mediaFile.getParent(), baseName + ".png")
                };

                for (File localThumb : candidates) {
                    if (localThumb.exists() && localThumb.length() > 0) {
                        System.out.println(
                                "[CoverArtService] Using local thumbnail: " + localThumb.getAbsolutePath());
                        thumbLocal = cropLocalThumbnailSafely(localThumb, entry);
                        if (thumbLocal != null) {
                            cleanupYtDlpThumbnail(localThumb);
                            break;
                        }
                    }
                }
            }

            // If no local thumbnail found, check for a .info.json file to extract thumbnail
            if (thumbLocal == null && filePath != null) {
                String infoJsonPath = filePath.replaceAll("\\.[^.]+$", ".info.json");
                File infoJson = new File(infoJsonPath);

                if (infoJson.exists()) {
                    AudioMetadata md = metadataProcessor.extractMetadataFromJson(infoJsonPath);
                    if (md != null) {
                        metadataProcessor.updateEntryWithMetadata(entry, md);

                        if (md.getThumbnailUrl() != null && !md.getThumbnailUrl().isBlank()) {
                            String baseName = buildThumbBase(entry, md.getTitle());
                            thumbLocal = thumbnailManager.cropAndSaveThumbnail(
                                    md.getThumbnailUrl(), "thumbs", baseName, entry.getQuality());
                        }
                    }
                }
            }

            if (thumbLocal == null) {
                String vid = urlValidator.extractVideoId(entry.getYoutubeUrl());
                if (vid != null) {
                    String[] candidates = {
                            "https://img.youtube.com/vi/" + vid + "/maxresdefault.jpg",
                            "https://img.youtube.com/vi/" + vid + "/hqdefault.jpg"
                    };
                    String baseName = buildThumbBase(entry, null);
                    for (String url : candidates) {
                        try {
                            String p = thumbnailManager.cropAndSaveThumbnail(url, "thumbs", baseName,
                                    entry.getQuality());
                            if (p != null) {
                                thumbLocal = p;
                                break;
                            }
                        } catch (IOException ignored) {
                        }
                    }
                }
            }

            if (thumbLocal != null) {
                entry.setThumbnail(thumbLocal);
            }
            return thumbLocal;

        } catch (Exception e) {
            System.out.println("[CoverArtService] fetchAndCropThumbnail error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Embeds cover art into audio file associated with the ConversionEntry
     * 
     * @param entry - ConversionEntry object
     */
    public void postProcessAudioWithCover(ConversionEntry entry) {
        if (entry == null)
            return;

        try {
            // First fetch and crop the thumbnail if not already present
            String thumbLocal = entry.getThumbnail();
            if (thumbLocal == null || thumbLocal.isBlank()) {
                thumbLocal = fetchAndCropThumbnail(entry);
            }

            // If we have a valid thumbnail and a valid audio file path
            if (thumbLocal != null && entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
                embedThumbnailIntoAudio(entry.getFilePath(), thumbLocal, entry);

                Platform.runLater(() -> {
                    if (historyListView != null)
                        historyListView.refresh();
                });
            }
        } catch (Exception e) {
            System.out.println("Error in postProcessAudioWithCover: " + e.getMessage());
        }
    }

    /**
     * Cleans up temporary thumbnail files generated by yt-dlp in the download directory.
     * 
     * @param sourceThumb - Temporary thumbnail file to be cleaned up
     */
    private void cleanupYtDlpThumbnail(File sourceThumb) {
        if (sourceThumb == null || !sourceThumb.exists())
            return;
        try {
            String name = sourceThumb.getName().toLowerCase();
            if (!(name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp") || name.endsWith(".png"))) {
                return;
            }
            if (sourceThumb.delete()) {
                System.out.println(
                        "[CoverArtService] Removed temp thumbnail from downloads: " + sourceThumb.getAbsolutePath());
            } else {
                final File toDelete = sourceThumb;
                new Thread(() -> {
                    try {
                        Thread.sleep(800);
                        if (toDelete.exists() && toDelete.delete()) {
                            System.out.println(
                                    "[CoverArtService] Removed temp thumbnail (retry): " + toDelete.getAbsolutePath());
                        }
                    } catch (Exception ignored) {
                    }
                }).start();
            }
        } catch (Exception e) {
            System.out.println("[CoverArtService] Failed to cleanup temp thumbnail: " + e.getMessage());
        }
    }

    /**
     * Processes thumbnail for given metadata
     *
     * @param metadata          - AudioMetadata object containing thumbnail information
     * @param downloadDirectory - Directory to save the processed thumbnail
     * @return Path to the processed thumbnail
     */
    public String processThumbnailForEntry(AudioMetadata metadata, String downloadDirectory, ConversionEntry entry) {
        try {
            if (entry.getThumbnail() != null && !entry.getThumbnail().isBlank()) {
                return entry.getThumbnail();
            }

            String filePath = entry.getFilePath();
            File sourceThumb = null;

            if (filePath != null && !filePath.isBlank()) {
                File mediaFile = new File(filePath);
                String baseName = mediaFile.getName().replaceAll("\\.[^.]+$", "");
                File parent = mediaFile.getParentFile();

                // Try to find a local thumbnail in the same directory as the audio file
                File localJpg = new File(parent, baseName + ".jpg");
                if (localJpg.exists() && localJpg.length() > 0) {
                    sourceThumb = localJpg;
                    System.out.println("[CoverArtService] Found local thumb (exact): " + localJpg.getAbsolutePath());
                }

                // If not found, look for any .jpg files in the same directory and pick the newest one
                if (sourceThumb == null && parent != null && parent.exists()) {
                    String videoId = urlValidator.extractVideoId(entry.getYoutubeUrl());
                    File[] jpgFiles = parent
                            .listFiles((dir, name) -> name != null && name.toLowerCase().endsWith(".jpg"));

                    if (jpgFiles != null && jpgFiles.length > 0) {
                        if (videoId != null && !videoId.isBlank()) {
                            for (File f : jpgFiles) {
                                if (f.getName().contains(videoId) && f.length() > 0) {
                                    sourceThumb = f;
                                    System.out.println(
                                            "[CoverArtService] Found local thumb (by videoId): " + f.getAbsolutePath());
                                    break;
                                }
                            }
                        }

                        if (sourceThumb == null) {
                            long now = System.currentTimeMillis();
                            File newest = null;
                            for (File f : jpgFiles) {
                                if (f.lastModified() > now - 30_000 && f.length() > 0) {
                                    if (newest == null || f.lastModified() > newest.lastModified()) {
                                        newest = f;
                                    }
                                }
                            }
                            if (newest != null) {
                                sourceThumb = newest;
                                System.out.println(
                                        "[CoverArtService] Found local thumb (newest): " + newest.getAbsolutePath());
                            }
                        }
                    }
                }
            }

            // If we found a local thumbnail, crop and save it
            if (sourceThumb != null) {
                String saved = cropLocalThumbnailSafely(sourceThumb, entry);
                if (saved != null) {
                    cleanupYtDlpThumbnail(sourceThumb);
                    return saved;
                }
            }

            // URL from metadata
            String thumbnailUrl = metadata.getThumbnailUrl();
            if (thumbnailUrl != null && !thumbnailUrl.isEmpty()) {
                String jpgThumbnailUrl = thumbnailUrl.replace("vi_webp", "vi").replace(".webp", ".jpg");
                String baseName = buildThumbBase(entry, metadata.getTitle());
                return thumbnailManager.cropAndSaveThumbnail(jpgThumbnailUrl, downloadDirectory, baseName,
                        entry.getQuality());
            }
        } catch (Exception e) {
            System.out.println("[CoverArtService] Error processing thumbnail: " + e.getMessage());
        }
        return thumbnailManager.getDefaultThumbnailPath();
    }


    /**
     * Crops a local thumbnail file safely and saves it to the appropriate location.
     * 
     * @param sourceThumb - The source thumbnail file
     * @param entry - The conversion entry containing metadata
     * @return the path to the saved cropped thumbnail, or null if an error occurred
     */
    private String cropLocalThumbnailSafely(File sourceThumb, ConversionEntry entry) {
        File tempCopy = null;
        try {
            // Create a temporary copy of the source thumbnail to ensure safe cropping
            tempCopy = File.createTempFile("natmp3_thumb_", ".jpg");
            Files.copy(
                    sourceThumb.toPath(),
                    tempCopy.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);

            String saved = thumbnailManager.cropAndSaveThumbnailFromFile(
                    tempCopy,
                    entry.getTitle() != null ? entry.getTitle() : "cover",
                    entry.getQuality());

            if (saved != null) {
                System.out.println("[CoverArtService] Cropped thumb saved to: " + saved);
            } else {
                System.out.println("[CoverArtService] cropAndSaveThumbnailFromFile returned null");
            }
            return saved;

        } catch (Exception e) {
            System.out.println("[CoverArtService] cropLocalThumbnailSafely error: " + e.getMessage());
            return null;
        } finally {
            if (tempCopy != null && tempCopy.exists()) {
                tempCopy.delete();
            }
        }
    }

    /**
     * Builds FFmpeg metadata arguments from ConversionEntry
     * 
     * @param entry - ConversionEntry object
     * @return List of FFmpeg metadata arguments
     */
    private List<String> buildMetadataArgs(ConversionEntry entry) {
        List<String> args = new ArrayList<>();
        if (entry == null)
            return args;

        String title = MetadataProcessor.escapeMetadata(entry.getTitle());
        String artist = MetadataProcessor.escapeMetadata(entry.getArtist());
        String album = MetadataProcessor.escapeMetadata(entry.getAlbum());
        String year = MetadataProcessor.escapeMetadata(entry.getYear());
        String genre = MetadataProcessor.escapeMetadata(entry.getGenre());
        String comment = MetadataProcessor.escapeMetadata(entry.getComment());

        if (title != null && !title.isBlank()) {
            args.add("-metadata");
            args.add("title=" + title);
        }
        if (artist != null && !artist.isBlank()) {
            args.add("-metadata");
            args.add("artist=" + artist);
        }
        if (album != null && !album.isBlank()) {
            args.add("-metadata");
            args.add("album=" + album);
        }
        if (year != null && !year.isBlank()) {
            args.add("-metadata");
            args.add("date=" + year);
        }
        if (genre != null && !genre.isBlank()) {
            args.add("-metadata");
            args.add("genre=" + genre);
        }
        if (comment != null && !comment.isBlank()) {
            args.add("-metadata");
            args.add("comment=" + comment);
        }
        return args;
    }

    /**
     * Embeds thumbnail into audio file
     * 
     * @param audioPath - Path to the audio file
     * @param coverPath - Path to the cover image
     * @param entry     - ConversionEntry object containing metadata
     */
    public void embedThumbnailIntoAudio(String audioPath, String coverPath, ConversionEntry entry) {
        if (audioPath == null || coverPath == null)
            return;

        // If the path points to a webm/part file mistakenly because it was triggered
        // too early
        if (audioPath.toLowerCase().endsWith(".webm") || audioPath.toLowerCase().endsWith(".part")) {
            String targetExt = (entry.getFormat() != null) ? entry.getFormat().toLowerCase() : "mp3";
            audioPath = audioPath.replaceAll("\\.[^.]+$", "." + targetExt);
        }

        File audioFile = new File(audioPath);
        File coverFile = new File(coverPath);
        String videoId = urlValidator.extractVideoId(entry.getYoutubeUrl());

        // Wait up to 5 seconds for yt-dlp/ffmpeg to finish writing and releasing the file
        int maxAttempts = 25;
        int delayMs = 200;
        boolean fileReady = false;

        // System.out.println("[CoverArtService] Waiting for audio file stabilization: " + audioFile.getName());

        for (int i = 0; i < maxAttempts; i++) {
            // If direct file doesn't exist, try to locate it using fallbacks/Video ID immediately
            if (!audioFile.exists()) {
                File resolved = resolvePhysicalFile(audioFile, videoId, entry);
                if (resolved != null && resolved.exists()) {
                    audioFile = resolved;
                }
            }

            // Check if file exists, has content, and is NOT locked by another process
            if (audioFile.exists() && audioFile.length() > 0) {
                // Try to rename it to itself temporarily to check if Windows released the lock
                try (RandomAccessFile raf = new RandomAccessFile(audioFile, "rw")) {
                    fileReady = true;
                    break;
                } catch (IOException e) {
                }
            }

            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }

        if (!fileReady || !audioFile.exists() || !coverFile.exists()) {
            System.out
                    .println("[CoverArtService] Target file is missing or still locked by Windows. Aborting embed for: "
                            + audioPath);
            return;
        }
        synchronized (MediaFileHelper.getMediaMutationLock(audioFile.getAbsolutePath())) {
            String ext = MediaFileHelper.getFileExtension(audioFile.getAbsolutePath());
            if (ext == null)
                return;

            File outTmp = new File(audioFile.getParentFile(), audioFile.getName() + ".tmp_embed." + ext);
            List<String> meta = buildMetadataArgs(entry);
            List<String> cmd = new ArrayList<>();

            cmd.add(org.natmp3.config.BinaryExtractor.getExtractedBinaryPath("ffmpeg"));
            cmd.add("-y");
            cmd.add("-i");
            cmd.add(audioFile.getAbsolutePath());
            cmd.add("-i");
            cmd.add(coverFile.getAbsolutePath());
            cmd.add("-map");
            cmd.add("0:a");
            cmd.add("-map");
            cmd.add("1:v");

            switch (ext) {
                case "mp3" -> {
                    cmd.add("-c:a");
                    cmd.add("copy");
                    cmd.add("-c:v");
                    cmd.add("copy");
                    cmd.add("-id3v2_version");
                    cmd.add("3");
                    cmd.add("-write_id3v1");
                    cmd.add("1");
                    cmd.add("-metadata:s:v");
                    cmd.add("title=Album cover");
                    cmd.add("-metadata:s:v");
                    cmd.add("comment=Cover (front)");
                }
                case "flac" -> {
                    cmd.add("-c:a");
                    cmd.add("copy");
                    cmd.add("-c:v");
                    cmd.add("mjpeg");
                    cmd.add("-metadata:s:v");
                    cmd.add("title=Album cover");
                    cmd.add("-metadata:s:v");
                    cmd.add("comment=Cover (front)");
                }
                case "m4a", "aac", "wav" -> {
                    cmd.add("-c:a");
                    cmd.add("copy");
                    cmd.add("-c:v");
                    cmd.add("copy");
                }
                default -> {
                    return;
                }
            }

            cmd.add("-disposition:v");
            cmd.add("attached_pic");
            cmd.addAll(meta);
            cmd.add(outTmp.getAbsolutePath());

            try {
                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.redirectErrorStream(true);
                Process p = pb.start();

                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    while (r.readLine() != null) {
                    }
                }

                int code = p.waitFor();
                if (code == 0 && outTmp.exists() && outTmp.length() > 0) {
                    Path tempPath = outTmp.toPath();
                    Path targetPath = audioFile.toPath();

                    moveWithRetry(tempPath, targetPath);

                    entry.setThumbnail(coverPath);
                    System.out.println("[CoverArtService] Cover successfully embedded in: " + audioFile.getName());
                } else {
                    if (outTmp.exists())
                        outTmp.delete();
                }
            } catch (Exception e) {
                if (outTmp.exists())
                    outTmp.delete();
                System.out.println("[CoverArtService] Embed cover error on Windows: " + e.getMessage());
                e.printStackTrace();
            }
        }
    }

    /**
     * Replaces target audio with embed output, retrying to survive transient
     * Windows file locks.
     * 
     * @param source - Path to the temporary output file
     * @param target - Path to the original audio file to replace
     * @throws IOException          - If the move operation fails after retries
     * @throws InterruptedException - If the thread is interrupted during sleep
     */
    private void moveWithRetry(Path source, Path target) throws IOException, InterruptedException {
        MediaFileHelper.replaceFileWithRetry(source, target, 20, 200);
    }

    /**
     * Helper method to search and resolve the actual file on disk when encoding
     * mismatches happen.
     * 
     * @param audioFile - The original audio file reference
     * @param videoId   - The YouTube video ID associated with the entry
     * @param entry     - The ConversionEntry object
     * @return The resolved File if found, otherwise null
     */
    private File resolvePhysicalFile(File audioFile, String videoId, ConversionEntry entry) {
        File parentDir = audioFile.getParentFile();
        if (parentDir == null || !parentDir.exists())
            return null;

        String fileName = audioFile.getName();
        String brokenExt = fileName.contains(".") ? fileName.substring(fileName.lastIndexOf('.')).toLowerCase()
                : ".mp3";
        String baseName = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
        String nameWithoutQuality = baseName.replaceAll("(?i)[_-]?\\d+\\s*kbps", "");
        String cleanTarget = normalizeForMatch(nameWithoutQuality);
        String titleTarget = entry != null ? normalizeForMatch(entry.getTitle()) : "";

        if (cleanTarget.isBlank() && !titleTarget.isBlank()) {
            cleanTarget = titleTarget;
        }

        boolean hasStrongTarget = cleanTarget.length() >= 3 || titleTarget.length() >= 3;
        if (!hasStrongTarget && (videoId == null || videoId.isBlank())) {
            return null;
        }

        File[] filesInDir = parentDir.listFiles();
        if (filesInDir != null) {
            for (File diskFile : filesInDir) {
                if (!diskFile.isFile() || !diskFile.getName().toLowerCase().endsWith(brokenExt))
                    continue;

                String diskNameLower = diskFile.getName().toLowerCase();

                // Secure Match by Video ID
                if (videoId != null && !videoId.isBlank() && diskNameLower.contains(videoId.toLowerCase())) {
                    return diskFile;
                }

                String baseDiskName = diskNameLower.contains(".")
                        ? diskNameLower.substring(0, diskNameLower.lastIndexOf('.'))
                        : diskNameLower;
                String diskWithoutQuality = baseDiskName.replaceAll("(?i)[_-]?\\d+\\s*kbps", "");
                String cleanDiskName = normalizeForMatch(diskWithoutQuality);

                if (matchesFileStem(cleanDiskName, cleanTarget) || matchesFileStem(cleanDiskName, titleTarget)) {
                    return diskFile;
                } else if ((cleanTarget.isBlank() || titleTarget.isBlank())
                        && (diskWithoutQuality.contains("video") || diskWithoutQuality.trim().equals("-"))) {
                    String targetTail = nameWithoutQuality.trim()
                            .substring(Math.max(0, nameWithoutQuality.length() - 10));
                    String diskTail = diskWithoutQuality.trim()
                            .substring(Math.max(0, diskWithoutQuality.length() - 10));
                    if (targetTail.equals(diskTail))
                        return diskFile;
                }

                if ((cleanTarget.length() >= 5 && cleanDiskName.length() >= 5
                        && MediaFileHelper.calculateJaccardSimilarity(cleanTarget, cleanDiskName) > 0.82)
                        || (titleTarget.length() >= 5 && cleanDiskName.length() >= 5
                                && MediaFileHelper.calculateJaccardSimilarity(titleTarget, cleanDiskName) > 0.82)) {
                    return diskFile;
                }
            }
        }
        return null;
    }

    /**
     * Normalizes a filename or title for comparison.
     *
     * @param input - Raw text to normalize
     * @return Normalized comparison key
     */
    private String normalizeForMatch(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        return input.replaceAll("(?i)[_-]?\\d+\\s*kbps", "")
                .replaceAll("[^\\p{L}\\p{N}]", "")
                .toLowerCase();
    }

    /**
     * Checks whether two normalized names are close enough to be considered the
     * same file stem.
     *
     * @param candidate - Disk file stem
     * @param target    - Expected stem
     * @return true when the stems appear to refer to the same track
     */
    private boolean matchesFileStem(String candidate, String target) {
        if (candidate == null || target == null || candidate.isBlank() || target.isBlank()) {
            return false;
        }

        if (target.length() > 4) {
            return candidate.contains(target) || target.contains(candidate);
        }
        return candidate.equals(target);
    }

    /**
     * Updates the cover art for a conversion entry and optionally embeds it into
     * the audio file.
     * 
     * @param entry        - ConversionEntry to update
     * @param newImagePath - Path to the new cover image
     * @param embed        - Whether to embed the cover art into the audio file
     */
    public void updateCoverArt(ConversionEntry entry, String newImagePath, boolean embed) {
        if (entry == null || newImagePath == null || newImagePath.isBlank())
            return;
        entry.setThumbnail(newImagePath);

        Platform.runLater(() -> {
            if (historyListView != null)
                historyListView.refresh();
        });

        if (embed && entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
            executor.submit(() -> {
                try {
                    String ext = MediaFileHelper.getFileExtension(entry.getFilePath());
                    if (ext != null && (ext.equals("mp3") || ext.equals("m4a") || ext.equals("aac")
                            || ext.equals("flac") || ext.equals("wav"))) {
                        embedThumbnailIntoAudio(entry.getFilePath(), newImagePath, entry);
                    }
                } catch (Exception ignored) {
                }
                Platform.runLater(() -> {
                    if (historyListView != null)
                        historyListView.refresh();
                });
            });
        }

        try {
            historyManager.saveConversionHistory(conversionHistory);
        } catch (Exception ignored) {
        }
    }
}