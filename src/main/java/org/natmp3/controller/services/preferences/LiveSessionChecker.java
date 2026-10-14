package org.natmp3.controller.services.preferences;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Confirms against a platform's own account endpoint whether a cookie jar holds a live, logged-in
 * session. Cookie names alone cannot tell, since logged-out or rotated sessions keep them.
 */
public final class LiveSessionChecker {

    public enum SessionState { LOGGED_IN, LOGGED_OUT, UNKNOWN }

    private static final int TIMEOUT_MS = 8000;
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    // Public web-client identifiers, the same ones yt-dlp's extractors use
    private static final String INSTAGRAM_APP_ID = "936619743392459";
    private static final String TWITTER_BEARER = "AAAAAAAAAAAAAAAAAAAAANRILgAAAAAAnNwIzUejRCOuH5E6I8xnZz4puTs%3D1Zv7ttfk8LF81IUq16cHjhLTvJu4FA33AGWWjCpTnA";

    private LiveSessionChecker() {
    }

    /**
     * Checks the session of platforms that expose an account endpoint (Instagram and X/Twitter).
     * 
     * @param platformKey  - The platform key
     * @param cookieHeader - The cookies as a Cookie header value
     * @return LOGGED_IN/LOGGED_OUT when the platform answered clearly, otherwise UNKNOWN
     */
    public static SessionState check(String platformKey, String cookieHeader) {
        if (platformKey == null || cookieHeader == null || cookieHeader.isBlank()) {
            return SessionState.UNKNOWN;
        }
        return switch (platformKey.toLowerCase(Locale.ROOT)) {
            case "instagram" -> request("https://www.instagram.com/api/v1/accounts/current_user/?edit=true",
                    Map.of("X-IG-App-ID", INSTAGRAM_APP_ID,
                            "X-CSRFToken", cookieValue(cookieHeader, "csrftoken"),
                            "Referer", "https://www.instagram.com/",
                            "Cookie", cookieHeader),
                    body -> body.contains("\"user\""));
            case "twitter" -> request("https://api.x.com/1.1/account/settings.json",
                    Map.of("Authorization", "Bearer " + TWITTER_BEARER,
                            "x-csrf-token", cookieValue(cookieHeader, "ct0"),
                            "x-twitter-auth-type", "OAuth2Session",
                            "Cookie", cookieHeader),
                    body -> body.contains("\"screen_name\""));
            default -> SessionState.UNKNOWN;
        };
    }

    /**
     * Sends an HTTP GET request to the specified URL with the given headers and checks if the response body indicates a logged-in session.
     * 
     * @param url - The URL to send the request to
     * @param headers - The HTTP headers to include in the request
     * @param loggedInBody - A predicate to test the response body for a logged-in session
     * @return LOGGED_IN if the response indicates a logged-in session, LOGGED_OUT if unauthorized, otherwise UNKNOWN
     */
    private static SessionState request(String url, Map<String, String> headers, Predicate<String> loggedInBody) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            headers.forEach(conn::setRequestProperty);

            int code = conn.getResponseCode();
            System.out.println("[LiveSessionChecker] " + url + " -> HTTP " + code);
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
                return SessionState.LOGGED_OUT;
            }
            if (code == HttpURLConnection.HTTP_OK && loggedInBody.test(read(conn.getInputStream()))) {
                return SessionState.LOGGED_IN;
            }
            // Rate limits, anti-bot pages and challenges are inconclusive, not a logout
            return SessionState.UNKNOWN;
        } catch (IOException e) {
            System.out.println("[LiveSessionChecker] Check failed: " + e.getMessage());
            return SessionState.UNKNOWN;
        }
    }

    /**
     * Reads the entire content of the given InputStream as a UTF-8 encoded string.
     * 
     * @param in - The InputStream to read from
     * @return The content of the InputStream as a UTF-8 encoded string
     * @throws IOException If an I/O error occurs while reading the stream
     */
    private static String read(InputStream in) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }
        return body.toString();
    
    }

    /**
     * Extracts the value of a specific cookie from the given cookie header.
     * 
     * @param cookieHeader - The cookie header string
     * @param name - The name of the cookie to extract
     * @return The value of the specified cookie, or an empty string if not found
     */
    private static String cookieValue(String cookieHeader, String name) {
        for (String pair : cookieHeader.split(";")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).trim().equals(name)) {
                return pair.substring(eq + 1).trim();
            }
        }
        return "";
    }
}