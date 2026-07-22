package org.natmp3.controller.services.media;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import javax.imageio.ImageIO;

/*
 * ThumbnailManager handles downloading, cropping, and saving thumbnail images.
 */
public class ThumbnailManager {
    
    /**
     * Crop and save thumbnail from a given URL
     *
     * @param imageUrl - URL of the thumbnail image
     * @param outputDir - Directory to save the cropped thumbnail
     * @param title - Title for naming the thumbnail file
     * @return Path to the saved thumbnail or null if failed
     */
    public String cropAndSaveThumbnail(String imageUrl, String outputDir, String title, String quality) throws IOException {
        BufferedImage originalImg = downloadThumbnail(imageUrl);
        if (originalImg == null) {
            return null;
        }
        BufferedImage cropped = cropToSquare(originalImg);
        return saveThumbnail(cropped, title, quality);
    }
    
    /**
     * Returns the default thumbnail path
     * 
     * @return Default thumbnail path
     */
    public String getDefaultThumbnailPath() {
        URL resource = ThumbnailManager.class.getResource("/default_cover.jpg");
        return resource != null ? resource.toExternalForm() : null;
    }
    
    /**
     * Downloads thumbnail from URL
     * 
     * @param imageUrl - URL of the thumbnail image
     * @return BufferedImage or null if failed
     */
    private BufferedImage downloadThumbnail(String imageUrl) {
        File tempFile = null;
        try {
            tempFile = File.createTempFile("ytthumb", ".jpg");
            try (InputStream in = new URL(imageUrl).openStream()) {
                Files.copy(in, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            BufferedImage originalImg = ImageIO.read(tempFile);
            if (originalImg == null) {
                System.out.println("Thumb load error!");
                return null;
            }
            return originalImg;
        } catch (Exception e) {
            System.out.println("Thumbnail error: " + e.getMessage());
            return null;
        } finally {
            if (tempFile != null) {
                tempFile.delete();
            }
        }
    }
    
    /**
     * Crops image to center square
     * 
     * @param original - Original BufferedImage
     * @return Cropped square BufferedImage
     */
    private BufferedImage cropToSquare(BufferedImage original) {
        int size = Math.min(original.getWidth(), original.getHeight());
        int x = (original.getWidth() - size) / 2;
        int y = (original.getHeight() - size) / 2;
        return original.getSubimage(x, y, size, size);
    }
    
    /**
     * Saves the cropped thumbnail to disk
     * 
     * @param cropped - Cropped BufferedImage
     * @param title - Title for naming the file
     * @return Path to saved thumbnail
     */
    private String saveThumbnail(BufferedImage cropped, String title, String quality) throws IOException {
        String userHome = System.getProperty("user.home", System.getProperty("java.io.tmpdir"));
        File thumbsDir = new File(userHome, "thumbs");
        if (!thumbsDir.exists()) {
            thumbsDir.mkdirs();
        }
        String sanitizedTitle = title.replaceAll("[^a-zA-Z0-9]", "_");
        String sanitizedQuality = (quality != null && !quality.isBlank()) ? quality.replaceAll("[^a-zA-Z0-9]", "_") : "Best";
        File outputFile = new File(thumbsDir, sanitizedTitle + "_" + sanitizedQuality + "_thumb.jpg");
        ImageIO.write(cropped, "jpg", outputFile);
        System.out.println("Cropped thumb saved: " + outputFile.getAbsolutePath() + " (" + outputFile.length() + " bytes)");
        return outputFile.getAbsolutePath();
    }
}