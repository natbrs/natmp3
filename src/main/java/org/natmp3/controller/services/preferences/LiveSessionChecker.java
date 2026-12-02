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
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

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
    private static final String TWITTER_SETTINGS_API = "https://api.x.com/1.1/account/settings.json"
            + "?include_ext_sharing_audiospaces_listening_data_with_followers=true"
            + "&include_mention_filter=true&include_nsfw_user_flag=true&include_nsfw_admin_flag=true"
            + "&include_ranked_timeline=true&include_alt_text_compose=true"
            + "&include_ext_dm_av_call_settings=true&ext=ssoConnections&include_country_code=true"
            + "&include_ext_dm_nsfw_media_filter=true";
    private static final Pattern YOUTUBE_LOGIN_STATE = Pattern.compile("\"LOGGED_IN\"\\s*:\\s*(true|false)");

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
            case "youtube" -> checkYouTube(cookieHeader);
            case "instagram" -> request("https://www.instagram.com/api/v1/accounts/current_user/?edit=true",
                    Map.of("X-IG-App-ID", INSTAGRAM_APP_ID,
                            "X-CSRFToken", cookieValue(cookieHeader, "csrftoken"),
                            "Referer", "https://www.instagram.com/",
                            "Cookie", cookieHeader),
                    body -> body.contains("\"user\""));
            default -> SessionState.UNKNOWN;
        };
    }

    /**
     * Checks the session state for YouTube using the provided cookie header.
     * 
     * @param cookieHeader - The formatted Cookie header string
     * @return The session state indicating whether the user is logged in or out
     */
    private static SessionState checkYouTube(String cookieHeader) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("https://www.youtube.com/").openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Cookie", cookieHeader);
            int code = conn.getResponseCode();
            System.out.println("[LiveSessionChecker] YouTube account check -> HTTP " + code);
            SessionState state = code == HttpURLConnection.HTTP_OK ? classifyYouTube(read(conn.getInputStream()))
                    : SessionState.UNKNOWN;
            System.out.println("[LiveSessionChecker] YouTube account check: " + state);
            return state;
        } catch (IOException e) {
            System.out.println("[LiveSessionChecker] YouTube check failed: " + e.getMessage());
            return SessionState.UNKNOWN;
        }
    }

    /**
     * Classifies the YouTube page content to determine the session state.
     * 
     * @param body - The raw HTML content of the YouTube page
     * @return The session state indicating whether the user is logged in, logged out, or unknown
     */
    static SessionState classifyYouTube(String body) {
        Matcher matcher = YOUTUBE_LOGIN_STATE.matcher(body);
        if (!matcher.find()) return SessionState.UNKNOWN;
        boolean loggedIn = Boolean.parseBoolean(matcher.group(1));
        while (matcher.find()) {
            if (loggedIn != Boolean.parseBoolean(matcher.group(1))) return SessionState.UNKNOWN;
        }
        return loggedIn ? SessionState.LOGGED_IN : SessionState.LOGGED_OUT;
    }

    /**
     * Checks the session state for Twitter using the provided API cookies.
     * 
     * @param apiCookies - The formatted Cookie header string for Twitter API
     * @return The session state indicating whether the user is logged in or out
     */
    static SessionState checkTwitter(String apiCookies) {
        return checkTwitter(apiCookies, XTransactionId::generate, LiveSessionChecker::checkTwitterEndpoint);
    }

    /**
     * Checks the session state for Twitter using the provided API cookies, transaction ID supplier, and probe function.
     * 
     * @param apiCookies - The formatted Cookie header string for Twitter API
     * @param transactionId - Supplier for generating the transaction ID
     * @param probe - Function to perform the actual session check
     * @return The session state indicating whether the user is logged in or out
     */
    static SessionState checkTwitter(String apiCookies, Supplier<String> transactionId,
            BiFunction<String, String, SessionState> probe) {
        if (apiCookies == null || apiCookies.isBlank()) return SessionState.UNKNOWN;
        String id = transactionId.get();
        return id == null ? SessionState.UNKNOWN : probe.apply(apiCookies, id);
    }

    /**
     * Performs the actual session check for Twitter using the provided cookie header and transaction ID.
     * 
     * @param cookieHeader - The formatted Cookie header string for Twitter API
     * @param transactionId - The transaction ID for the request
     * @return The session state indicating whether the user is logged in or out
     */
    private static SessionState checkTwitterEndpoint(String cookieHeader, String transactionId) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(TWITTER_SETTINGS_API).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Authorization", "Bearer " + TWITTER_BEARER);
            conn.setRequestProperty("x-csrf-token", cookieValue(cookieHeader, "ct0"));
            conn.setRequestProperty("x-twitter-auth-type", "OAuth2Session");
            conn.setRequestProperty("x-twitter-active-user", "yes");
            conn.setRequestProperty("x-twitter-client-language", "en");
            conn.setRequestProperty("x-client-transaction-id", transactionId);
            conn.setRequestProperty("Referer", "https://x.com/");
            conn.setRequestProperty("Cookie", cookieHeader);
            int code = conn.getResponseCode();
            System.out.println("[LiveSessionChecker] X account check -> HTTP " + code);
            if (code != HttpURLConnection.HTTP_OK && conn.getErrorStream() != null) {
                System.out.println("[LiveSessionChecker] X error codes: "
                        + twitterErrorCodes(read(conn.getErrorStream())));
            }
            SessionState state = classifyTwitter(code, code == HttpURLConnection.HTTP_OK
                    ? read(conn.getInputStream()) : "");
            System.out.println("[LiveSessionChecker] X account check: " + state);
            return state;
        } catch (IOException e) {
            System.out.println("[LiveSessionChecker] X check failed: " + e.getMessage());
            return SessionState.UNKNOWN;
        }
    }

    /**
     * Classifies the Twitter API response to determine the session state.
     * 
     * @param code - The HTTP response code from the Twitter API
     * @param body - The raw response body from the Twitter API
     * @return The session state indicating whether the user is logged in, logged out, or unknown
     */
    static SessionState classifyTwitter(int code, String body) {
        if (code != HttpURLConnection.HTTP_OK) return SessionState.UNKNOWN;
        try {
            JSONObject json = new JSONObject(body);
            if (json.has("errors")) return SessionState.UNKNOWN;
            return json.optString("screen_name", "").matches("[A-Za-z0-9_]{1,15}")
                    ? SessionState.LOGGED_IN : SessionState.UNKNOWN;
        } catch (JSONException e) {
            return SessionState.UNKNOWN;
        }
    }

    /**
     * Extracts the error codes from the Twitter API response body.
     * 
     * @param body - The raw response body from the Twitter API
     * @return A comma-separated string of error codes, or "unavailable" if none are found
     */
    static String twitterErrorCodes(String body) {
        try {
            JSONArray errors = new JSONObject(body).optJSONArray("errors");
            if (errors == null) return "unavailable";
            StringBuilder codes = new StringBuilder();
            for (int i = 0; i < errors.length() && i < 5; i++) {
                JSONObject error = errors.optJSONObject(i);
                Object value = error == null ? null : error.opt("code");
                if (value instanceof Integer code && code >= 0 && code <= 99999) {
                    if (!codes.isEmpty()) codes.append(", ");
                    codes.append(code);
                }
            }
            return codes.isEmpty() ? "unavailable" : codes.toString();
        } catch (JSONException e) {
            return "unavailable";
        }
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