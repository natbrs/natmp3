package com.example.view.utils;

import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URL;

/*
 * Utility class for image processing in JavaFX.
 */
public final class ImageFx {
    private ImageFx() {}

    /**
     * Crops the center square of an image from a file path or URL.
     * 
     * @param imagePath - The image file path or URL.
     * @return a JavaFX Image of the cropped center square, or null on error.
     */
    public static Image cropCenterSquare(String imagePath) {
        try {
            BufferedImage originalImg = null;

            if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) {
                try {
                    originalImg = ImageIO.read(new URL(imagePath));
                } catch (Exception ignored) {}
            } else {
                File localFile = new File(imagePath);
                if (localFile.exists()) {
                    originalImg = ImageIO.read(localFile);
                } else if (imagePath.contains("http")) {
                    try {
                        originalImg = ImageIO.read(new URL(imagePath));
                    } catch (Exception ignored) {}
                }
            }
            if (originalImg == null) return null;

            int width = originalImg.getWidth();
            int height = originalImg.getHeight();
            int size = Math.min(width, height);
            int x = (width - size) / 2;
            int y = (height - size) / 2;

            BufferedImage croppedImage = originalImg.getSubimage(x, y, size, size);
            WritableImage fxImage = new WritableImage(size, size);
            for (int i = 0; i < size; i++) {
                for (int j = 0; j < size; j++) {
                    fxImage.getPixelWriter().setArgb(i, j, croppedImage.getRGB(i, j));
                }
            }
            return fxImage;
        } catch (Exception e) {
            return null;
        }
    }
}