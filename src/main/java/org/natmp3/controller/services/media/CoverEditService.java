package org.natmp3.controller.services.media;

import javax.imageio.ImageIO;

import org.natmp3.controller.models.ConversionEntry;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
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
     * @param entry  - The conversion entry for naming purposes.
     * @return The path to the cropped thumbnail image, or null if an error
     *         occurred.
     */
    public String importAndCrop(File source, ConversionEntry entry) {
        if (source == null || !source.exists())
            return null;
        try {
            BufferedImage original = ImageIO.read(source);
            if (original == null)
                return null;
            int size = Math.min(original.getWidth(), original.getHeight());
            int x = (original.getWidth() - size) / 2;
            int y = (original.getHeight() - size) / 2;
            BufferedImage cropped = original.getSubimage(x, y, size, size);

            File out = ThumbnailManager.newThumbFile(
                    entry != null ? entry.getTitle() : null, entry != null ? entry.getQuality() : null);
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
     * @param entry   - The conversion entry for naming the output file.
     * @return The absolute path to the saved image file, or null if an error
     *         occurred.
     */
    public String saveFxImage(Image fxImage, ConversionEntry entry) {
        try {
            if (fxImage == null)
                return null;
            BufferedImage src = SwingFXUtils.fromFXImage(fxImage, null);
            if (src == null)
                return null;
            BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(src, 0, 0, null);
            g.dispose();

            File out = ThumbnailManager.newThumbFile(
                    entry != null ? entry.getTitle() : null, entry != null ? entry.getQuality() : null);
            ImageIO.write(rgb, "jpg", out);
            return out.getAbsolutePath();
        } catch (Exception e) {
            System.out.println("Cover save error: " + e.getMessage());
            return null;
        }
    }
}