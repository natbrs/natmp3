package org.natmp3.controller.services.media;

import javax.imageio.ImageIO;

import org.natmp3.controller.models.ConversionEntry;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.UUID;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;

/*
 * CoverEditService imports and crops (center square) a local image to be used as a new cover.
 */
public class CoverEditService {
    /**
     * Imports and crops the given image file to a square thumbnail.
     * 
     * @param source - The source image file.
     * @param entry - The conversion entry for naming purposes.
     * @return The path to the cropped thumbnail image, or null if an error occurred.
     */
    public String importAndCrop(File source, ConversionEntry entry) {
        if (source == null || !source.exists()) return null;
        try {
            BufferedImage original = ImageIO.read(source);
            if (original == null) return null;
            int size = Math.min(original.getWidth(), original.getHeight());
            int x = (original.getWidth() - size) / 2;
            int y = (original.getHeight() - size) / 2;
            BufferedImage cropped = original.getSubimage(x, y, size, size);

            File thumbsDir = new File("thumbs");
            if (!thumbsDir.exists()) thumbsDir.mkdirs();
            String base = safe(entry != null ? entry.getTitle() : "cover");
            if (base.isBlank()) base = "cover";
            String sanitizedQuality = (entry != null && entry.getQuality() != null && !entry.getQuality().isBlank())
                ? entry.getQuality().replaceAll("[^a-zA-Z0-9]", "_")
                : "Best";
            String fileName = base.replaceAll("[^a-zA-Z0-9]", "_")
                + "_" + sanitizedQuality
                + "_" + UUID.randomUUID().toString().substring(0,8) + "_thumb.jpg";
            File out = new File(thumbsDir, fileName);
            ImageIO.write(cropped, "jpg", out);
            return out.getAbsolutePath();
        } catch (Exception e) {
            System.out.println("Cover import error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Saves a JavaFX Image (cropped) as a JPG in the "thumbs" folder.
     * 
     * @param fxImage - The JavaFX Image to be saved.
     * @param entry - The conversion entry for naming the output file.
     * @return The absolute path to the saved image file, or null if an error occurred.
     */
    public String saveFxImage(Image fxImage, ConversionEntry entry) {
        try {
            if (fxImage == null) return null;
            BufferedImage src = SwingFXUtils.fromFXImage(fxImage, null);
            if (src == null) return null;

            BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(src, 0, 0, null);
            g.dispose();

            File thumbsDir = new File("thumbs");
            if (!thumbsDir.exists()) thumbsDir.mkdirs();
            String base = safe(entry != null ? entry.getTitle() : "cover");
            if (base.isBlank()) base = "cover";
            String sanitizedQuality = (entry != null && entry.getQuality() != null && !entry.getQuality().isBlank())
                ? entry.getQuality().replaceAll("[^a-zA-Z0-9]", "_")
                : "Best";
            String fileName = base.replaceAll("[^a-zA-Z0-9]", "_")
                + "_" + sanitizedQuality
                + "_" + UUID.randomUUID().toString().substring(0, 8) + "_thumb.jpg";
            File out = new File(thumbsDir, fileName);
            ImageIO.write(rgb, "jpg", out);
            return out.getAbsolutePath();
        } catch (Exception e) {
            System.out.println("Cover save error: " + e.getMessage());
            return null;
        }
    }

    /**
     * Returns a safe trimmed string or empty if null.
     *
     * @param v - The input string to be sanitized
     */
    private String safe(String v){ return v==null? "" : v.trim(); }
}