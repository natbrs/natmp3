package com.example.controller.services.metadata;

import com.example.controller.models.ConversionEntry;
import com.example.controller.services.media.MediaFileHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MetadataEdit {

    public void writeTagsOnly(String mediaPath, ConversionEntry entry) {
        if (mediaPath == null || entry == null) return;
        File in = new File(mediaPath);
        if (!in.exists() || !in.isFile()) return;

        String ext = MediaFileHelper.getFileExtension(mediaPath);
        if (ext == null) return;

        File outTmp = new File(in.getParentFile(), in.getName() + ".tmp_tags." + ext);

        List<String> meta = buildMetadataArgs(entry);
        List<String> cmd = new ArrayList<>();
        cmd.add("ffmpeg"); cmd.add("-y");
        cmd.add("-i"); cmd.add(in.getAbsolutePath());
        switch (ext) {
            case "mp3":
                cmd.add("-c:a"); cmd.add("copy");
                cmd.add("-c:v"); cmd.add("copy");
                cmd.add("-id3v2_version"); cmd.add("3");
                cmd.add("-write_id3v1"); cmd.add("1");
                break;
            case "m4a":
            case "mp4":
                cmd.add("-c"); cmd.add("copy");
                break;
            case "flac":
                cmd.add("-c:a"); cmd.add("copy");
                cmd.add("-c:v"); cmd.add("copy");
                break;
            case "wav":
                // WAV with ID3v2 (limited compatibility)
                cmd.add("-c:a"); cmd.add("copy");
                cmd.add("-c:v"); cmd.add("copy"); 
                cmd.add("-id3v2_version"); cmd.add("3");
                cmd.add("-write_id3v2"); cmd.add("1");
                break;
            default:
                cmd.add("-c"); cmd.add("copy");
        }
        cmd.add("-map_metadata"); cmd.add("0");
        cmd.addAll(meta);
        cmd.add(outTmp.getAbsolutePath());

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        java.lang.Process proc = null;
        try {
            proc = pb.start();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(proc.getInputStream()))) {
                while (r.readLine() != null) { /* consume */ }
            }
            int code = proc.waitFor();
            if (code == 0 && outTmp.exists() && outTmp.length() > 0) {
                java.nio.file.Path src = in.toPath();
                java.nio.file.Path tmp = outTmp.toPath();
                java.nio.file.Path backup = new File(in.getParentFile(), in.getName() + ".bak").toPath();
                try {
                    java.nio.file.Files.move(src, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    java.nio.file.Files.move(tmp, src, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    java.nio.file.Files.deleteIfExists(backup);
                } catch (Exception ex) {
                    try { java.nio.file.Files.move(backup, src, java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignore) {}
                }
            } else {
                try { outTmp.delete(); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {
        } finally {
            if (proc != null) {
                try { proc.getInputStream().close(); } catch (Exception ignored) {}
                try { proc.getOutputStream().close(); } catch (Exception ignored) {}
                try { proc.getErrorStream().close(); } catch (Exception ignored) {}
            }
        }
    }

    private List<String> buildMetadataArgs(ConversionEntry entry) {
        List<String> args = new ArrayList<>();
        put(args, "title",    MetadataProcessor.escapeMetadata(entry.getTitle()));
        put(args, "artist",   MetadataProcessor.escapeMetadata(entry.getArtist()));
        put(args, "album",    MetadataProcessor.escapeMetadata(entry.getAlbum()));
        put(args, "date",     MetadataProcessor.escapeMetadata(entry.getYear()));
        put(args, "genre",    MetadataProcessor.escapeMetadata(entry.getGenre()));
        put(args, "comment",  MetadataProcessor.escapeMetadata(entry.getComment()));
        return args;
    }

    private void put(List<String> list, String key, String value) {
        if (value != null && !value.isBlank()) {
            list.add("-metadata"); list.add(key + "=" + value);
        }
    }
}