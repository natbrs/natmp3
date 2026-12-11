package org.natmp3.controller.services.metadata;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.controller.services.validation.ToolPathService;

/**
 * MetadataEdit handles writing metadata tags to media files using ffmpeg.
 */
public class MetadataEdit {
    private final ToolPathService toolPathService;

    /**
     * Default constructor that initializes MetadataEdit with a new ToolPathService
     * instance.
     */
    public MetadataEdit() {
        this(new ToolPathService());
    }

    /**
     * Constructor that initializes MetadataEdit with the provided ToolPathService
     * instance.
     * 
     * @param toolPathService
     */
    public MetadataEdit(ToolPathService toolPathService) {
        this.toolPathService = java.util.Objects.requireNonNull(toolPathService);
    }

    /**
     * Writes metadata tags to the specified media file based on the provided
     * ConversionEntry.
     * 
     * @param mediaPath - The path to the media file to update
     * @param entry     - The ConversionEntry containing metadata information to
     *                  write
     */
    public void writeTagsOnly(String mediaPath, ConversionEntry entry) {
        if (mediaPath == null || entry == null)
            return;
        File in = new File(mediaPath);
        if (!in.exists() || !in.isFile()) {
            File resolved = MediaFileHelper.resolveRealFile(in, entry.getTitle());
            if (resolved != null) {
                in = resolved;
            }
        }
        if (!in.exists() || !in.isFile())
            return;

        String ext = MediaFileHelper.getFileExtension(mediaPath);
        if (ext == null)
            return;

        synchronized (MediaFileHelper.getMediaMutationLock(in.getAbsolutePath())) {
            File outTmp = new File(in.getParentFile(), in.getName() + ".tmp_tags." + ext);
            List<String> meta = buildMetadataArgs(entry);
            List<String> cmd = new ArrayList<>();
            String ffmpegPath = toolPathService.getFfmpegPath();
            if (ffmpegPath == null || ffmpegPath.isBlank()) {
                System.err.println("[MetadataEdit] FFmpeg is unavailable.");
                return;
            }
            cmd.add(ffmpegPath);
            cmd.add("-y");
            cmd.add("-i");
            cmd.add(in.getAbsolutePath());
            switch (ext) {
                case "mp3":
                    cmd.add("-c:a");
                    cmd.add("copy");
                    cmd.add("-c:v");
                    cmd.add("copy");
                    cmd.add("-id3v2_version");
                    cmd.add("3");
                    cmd.add("-write_id3v1");
                    cmd.add("1");
                    break;
                case "m4a":
                case "mp4":
                    cmd.add("-c");
                    cmd.add("copy");
                    break;
                case "flac":
                    cmd.add("-c:a");
                    cmd.add("copy");
                    cmd.add("-c:v");
                    cmd.add("copy");
                    break;
                case "wav":
                    cmd.add("-c:a");
                    cmd.add("copy");
                    cmd.add("-c:v");
                    cmd.add("copy");
                    cmd.add("-id3v2_version");
                    cmd.add("3");
                    cmd.add("-write_id3v2");
                    cmd.add("1");
                    break;
                default:
                    cmd.add("-c");
                    cmd.add("copy");
            }
            cmd.add("-map_metadata");
            cmd.add("0");
            cmd.addAll(meta);
            cmd.add(outTmp.getAbsolutePath());

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            Process proc = null;
            try {
                if (!MediaFileHelper.waitUntilWritable(in, 40, 150)) {
                    System.out.println(
                            "[MetadataEdit] Source file is still locked. Skipping tag write for: " + in.getName());
                    return;
                }

                proc = pb.start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                    while (r.readLine() != null) {
                        /* consume */ }
                }

                int code = proc.waitFor();
                if (code == 0 && outTmp.exists() && outTmp.length() > 0) {
                    Path src = in.toPath();
                    Path tmp = outTmp.toPath();
                    MediaFileHelper.replaceFileWithRetry(tmp, src, 20, 200);
                } else {
                    try {
                        Files.deleteIfExists(outTmp.toPath());
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception e) {
                try {
                    Files.deleteIfExists(outTmp.toPath());
                } catch (Exception ignored) {
                }
                System.out.println("[MetadataEdit] Failed to persist tags: " + e.getMessage());
            } finally {
                if (proc != null) {
                    try {
                        proc.getInputStream().close();
                    } catch (Exception ignored) { }
                    try {
                        proc.getOutputStream().close();
                    } catch (Exception ignored) { }
                    try {
                        proc.getErrorStream().close();
                    } catch (Exception ignored) { }
                }
            }
        }
    }

    /**
     * Builds the list of ffmpeg metadata arguments based on the ConversionEntry
     * fields.
     * 
     * @param entry - The ConversionEntry containing metadata information
     * @return List of ffmpeg arguments for metadata
     */
    private List<String> buildMetadataArgs(ConversionEntry entry) {
        List<String> args = new ArrayList<>();
        put(args, "title", MetadataProcessor.escapeMetadata(entry.getTitle()));
        put(args, "artist", MetadataProcessor.escapeMetadata(entry.getArtist()));
        put(args, "album", MetadataProcessor.escapeMetadata(entry.getAlbum()));
        put(args, "date", MetadataProcessor.escapeMetadata(entry.getYear()));
        put(args, "genre", MetadataProcessor.escapeMetadata(entry.getGenre()));
        put(args, "comment", MetadataProcessor.escapeMetadata(entry.getComment()));
        return args;
    }

    /**
     * Helper method to add metadata arguments to the list if the value is not null
     * or blank.
     * 
     * @param list  - The list to add arguments to
     * @param key   - The metadata key (e.g., "title", "artist")
     * @param value - The metadata value to set for the key
     */
    private void put(List<String> list, String key, String value) {
        if (value != null && !value.isBlank()) {
            list.add("-metadata");
            list.add(key + "=" + value);
        }
    }
}