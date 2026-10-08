package org.natmp3.controller.services.media;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.natmp3.config.AppConfig;

/*
 * ThumbnailManager handles downloading, cropping, and saving thumbnail images.
 */
public class ThumbnailManager {

    /**
     * Crop and save thumbnail from a given URL
     *
     * @param imageUrl  - URL of the thumbnail image
     * @param outputDir - Directory to save the cropped thumbnail
     * @param title     - Title for naming the thumbnail file
     * @return Path to the saved thumbnail or null if failed
     */
    public String cropAndSaveThumbnail(String imageUrl, String outputDir, String title, String quality)
            throws IOException {
        BufferedImage originalImg = downloadThumbnail(imageUrl);
        if (originalImg == null) {
            return null;
        }
        BufferedImage cropped = cropToSquare(originalImg);
        return saveThumbnail(cropped, title, quality);
    }

    /**
     * Crops and saves a thumbnail from a local image file
     * 
     * @param imageFile - Local image file
     * @param title     - Title for naming the thumbnail file
     * @param quality   - Quality descriptor for naming the thumbnail file
     * @return Path to the saved thumbnail or null if failed
     * 
     * @throws IOException
     */
    public String cropAndSaveThumbnailFromFile(File imageFile, String title, String quality) throws IOException {
        if (imageFile == null || !imageFile.exists() || !imageFile.isFile()) {
            return null;
        }
        BufferedImage originalImg = ImageIO.read(imageFile);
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
            URL url = new URL(imageUrl);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();

            // Config connection properties to mimic a browser request
            connection.setRequestProperty("User-Agent","Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36");
            connection.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");

            String host = url.getHost().toLowerCase();
            if (host.contains("tiktok") || host.contains("byteoversea") || host.contains("ibytedtos")
                    || host.contains("tiktokcdn")) {
                connection.setRequestProperty("Referer", "https://www.tiktok.com/");
                connection.setRequestProperty("Origin", "https://www.tiktok.com");
            } else if (host.contains("youtube") || host.contains("ytimg")) {
                connection.setRequestProperty("Referer", "https://www.youtube.com/");
                connection.setRequestProperty("Origin", "https://www.youtube.com");
            } else if (host.contains("vimeo")) {
                connection.setRequestProperty("Referer", "https://vimeo.com/");
                connection.setRequestProperty("Origin", "https://vimeo.com");
            }

            String cookieHeader = buildCookieHeader(url);
            if (cookieHeader != null && !cookieHeader.isBlank()) {
                connection.setRequestProperty("Cookie", cookieHeader);
            }
            connection.setInstanceFollowRedirects(true);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);

            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_OK) {
                try (InputStream in = connection.getInputStream()) {
                    Files.copy(in, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                return ImageIO.read(tempFile);
            }

            System.err.println("[ThumbnailManager] Error: Server returned HTTP response code: " + connection.getResponseCode());
            return null;
        } catch (Exception e) {
            System.out.println("[ThumbnailManager] Thumbnail error: " + e.getMessage());
            return null;
        } finally {
            if (tempFile != null && tempFile.exists()) {
                tempFile.delete();
            }
        }
    }

    /**
     * Crops the center square of an image from a file path or URL.
     * 
     * @param url - The URL of the image for which to build the cookie header.
     * @return The cookie header string, or null if no cookies are applicable.
     */
    private String buildCookieHeader(URL url) {
        if (url == null || url.getHost() == null || url.getHost().isBlank()) {
            return null;
        }

        Set<String> cookieValues = new LinkedHashSet<>();
        for (Path candidate : resolveCookieFiles()) {
            try {
                if (!Files.isRegularFile(candidate)) {
                    continue;
                }
                List<String> lines = Files.readAllLines(candidate, StandardCharsets.UTF_8);
                for (String rawLine : lines) {
                    String line = rawLine == null ? "" : rawLine.trim();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    String[] fields = line.split("\t");
                    if (fields.length < 7) {
                        continue;
                    }

                    String domain = fields[0];
                    String flag = fields[1];
                    String path = fields[2];
                    String name = fields[5];
                    String value = fields[6];

                    if (!domainMatches(domain, url.getHost())) {
                        continue;
                    }
                    if (!pathMatches(path, url.getPath())) {
                        continue;
                    }
                    if ("TRUE".equalsIgnoreCase(flag) && !url.getProtocol().equalsIgnoreCase("https")) {
                        continue;
                    }
                    if (name != null && !name.isBlank() && value != null) {
                        cookieValues.add(name + "=" + value);
                    }
                }
            } catch (IOException ignored) {
                // Ignore unreadable cookie files and keep trying the rest.
            }
        }

        return cookieValues.isEmpty() ? null : String.join("; ", cookieValues);
    }

    /**
     * Crops the center square of an image
     * 
     * @param domain - The domain from the cookie file
     * @param host   - The host from the URL
     * @return true if the domain matches the host, false otherwise
     */
    private boolean domainMatches(String domain, String host) {
        if (domain == null || host == null) {
            return false;
        }
        String normalizedDomain = domain.startsWith(".")
                ? domain.substring(1).toLowerCase(Locale.ROOT)
                : domain.toLowerCase(Locale.ROOT);
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        return normalizedHost.equals(normalizedDomain)
                || normalizedHost.endsWith("." + normalizedDomain)
                || normalizedHost.endsWith(normalizedDomain);
    }

    /**
     * Checks if the given path from the cookie file matches the request path from
     * the URL.
     * 
     * @param path        - The path from the cookie file
     * @param requestPath - The request path from the URL
     * @return true if the paths match according to cookie path matching rules,
     *         false otherwise
     */
    private boolean pathMatches(String path, String requestPath) {
        if (path == null || path.isBlank()) {
            return true;
        }
        if (requestPath == null || requestPath.isBlank()) {
            return path.equals("/");
        }
        return requestPath.startsWith(path);
    }

    /**
     * Crops the center square of an image from a file path or URL.
     * 
     * @return List of resolved cookie file paths
     */
    private List<Path> resolveCookieFiles() {
        List<Path> files = new ArrayList<>();
        Set<Path> seen = new LinkedHashSet<>();
        Path appCookiesDir = Paths.get(AppConfig.getAppDirectory(), "cookies");
        if (Files.exists(appCookiesDir) && Files.isDirectory(appCookiesDir)) {
            try (var stream = Files.newDirectoryStream(appCookiesDir, "*.txt")) {
                for (Path entry : stream) {
                    addCookieCandidate(files, seen, entry);
                }
            } catch (IOException ignored) {
            }
        }

        Path cwd = Paths.get("").toAbsolutePath().normalize();
        addCookieCandidate(files, seen, cwd.resolve("cookies.txt"));
        addCookieCandidate(files, seen, Paths.get(System.getProperty("user.home", ""), "cookies.txt"));
        addCookieCandidate(files, seen, Paths.get(System.getProperty("user.home", ""), ".cookies.txt"));
        return files;
    }

    /**
     * Adds a cookie candidate to the list if it hasn't been seen before.
     * 
     * @param files     - List of resolved cookie file paths
     * @param seen      - Set of already seen cookie file paths
     * @param candidate - Candidate cookie file path to add
     */
    private void addCookieCandidate(List<Path> files, Set<Path> seen, Path candidate) {
        if (candidate == null) {
            return;
        }
        Path normalized = candidate.toAbsolutePath().normalize();
        if (seen.add(normalized)) {
            files.add(normalized);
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
     * @param title   - Title for naming the file
     * @return Path to saved thumbnail
     */
    private String saveThumbnail(BufferedImage cropped, String title, String quality) throws IOException {
        String userHome = System.getProperty("user.home", System.getProperty("java.io.tmpdir"));
        File thumbsDir = new File(userHome, "thumbs");
        if (!thumbsDir.exists()) {
            thumbsDir.mkdirs();
        }
        String sanitizedTitle = title.replaceAll("[^a-zA-Z0-9]", "_");
        String sanitizedQuality = (quality != null && !quality.isBlank()) ? quality.replaceAll("[^a-zA-Z0-9]", "_")
                : "Best";
        String uniqueId = UUID.randomUUID().toString().substring(0, 8);
        File outputFile = new File(thumbsDir, sanitizedTitle + "_" + sanitizedQuality + "_" + uniqueId + "_thumb.jpg");
        ImageIO.write(cropped, "jpg", outputFile);
        System.out.println("[ThumbnailManager] Cropped thumb saved: " +outputFile.getAbsolutePath() + " (" + outputFile.length() + " bytes)");
        return outputFile.getAbsolutePath();
    }
}