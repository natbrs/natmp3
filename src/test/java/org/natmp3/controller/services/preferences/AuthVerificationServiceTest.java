package org.natmp3.controller.services.preferences;

import static org.junit.Assert.*;

import org.junit.Test;
import org.natmp3.controller.services.preferences.LiveSessionChecker.SessionState;
import org.natmp3.controller.services.validation.CookiesFileService;

/**
 * Tests for the AuthVerificationService class.
 */
public class AuthVerificationServiceTest {
    private static final String HEADER = "# Netscape HTTP Cookie File\n";

    /**
     * Common header for Netscape HTTP Cookie File format used in tests.
     */
    @Test
    public void isDefinitiveLogoutOnBrowserDump() {
        String cookies = HEADER + ".example.com\tTRUE\t/\tFALSE\t0\tunrelated\tvalue\n";
        var result = AuthVerificationService.inspectBrowserCookies("vimeo", cookies, header -> {
            fail("A missing session must not require a network request");
            return SessionState.UNKNOWN;
        });
        assertNotNull(result);
        assertFalse(result.authenticated());
        assertFalse(result.retryable());
    }

    /**
     * Tests that an expired or deleted session is treated as a logout.
     */
    @Test
    public void handleInvalidSessionLogout () {
        String cookies = HEADER + ".soundcloud.com\tTRUE\t/\tTRUE\t1\toauth_token\told\n"
                + ".soundcloud.com\tTRUE\t/\tTRUE\t0\toauth_token\tdeleted\n";
        var result = AuthVerificationService.inspectBrowserCookies("soundcloud", cookies,
                header -> SessionState.UNKNOWN);
        assertFalse(result.authenticated());
        assertFalse(result.retryable());
    }

    /**
     * Tests that a YouTube logout is detected even if other Google cookies remain.
     */
    @Test
    public void isYoutubeLoggedOutWithGoogleCookies() {
        String cookies = HEADER + ".google.com\tTRUE\t/\tTRUE\t0\tSID\told\n"
                + ".youtube.com\tTRUE\t/\tTRUE\t0\tSAPISID\told\n";
        var result = AuthVerificationService.inspectBrowserCookies("youtube", cookies, header -> {
            fail("A missing YouTube LOGIN_INFO cookie must not require a network request");
            return SessionState.UNKNOWN;
        });
        assertFalse(result.authenticated());
        assertFalse(result.retryable());

        String loggedIn = cookies + "#HttpOnly_.youtube.com\tTRUE\t/\tTRUE\t0\tLOGIN_INFO\ttest\n";
        var verified = AuthVerificationService.inspectBrowserCookies("youtube", loggedIn,
                header -> SessionState.LOGGED_IN);
        assertTrue(verified.authenticated());
    }

    /**
     * Tests that the live check correctly distinguishes between logged out, logged
     * in, and unknown states.
     */
    @Test
    public void liveCheckAuthStates () {
        String cookies = HEADER + "#HttpOnly_.instagram.com\tTRUE\t/\tTRUE\t0\tsessionid\ttest\n";
        var loggedOut = AuthVerificationService.inspectBrowserCookies("instagram", cookies,
                header -> SessionState.LOGGED_OUT);
        assertFalse(loggedOut.authenticated());
        assertFalse(loggedOut.retryable());
        var loggedIn = AuthVerificationService.inspectBrowserCookies("instagram", cookies,
                header -> SessionState.LOGGED_IN);
        assertTrue(loggedIn.authenticated());
        var inconclusive = AuthVerificationService.inspectBrowserCookies("instagram", cookies,
                header -> SessionState.UNKNOWN);
        assertFalse(inconclusive.authenticated());
        assertTrue(inconclusive.retryable());
    }

    /**
     * Tests that missing or malformed cookie dumps are not treated as logouts.
     */
    @Test
    public void invalidDumpDoesNotLogout() {
        assertNull(AuthVerificationService.inspectBrowserCookies("vimeo", null, header -> SessionState.UNKNOWN));
        assertNull(AuthVerificationService.inspectBrowserCookies("vimeo", "invalid", header -> SessionState.UNKNOWN));
        assertNull(AuthVerificationService.inspectBrowserCookies("vimeo", HEADER + "broken\n",
                header -> SessionState.UNKNOWN));
        assertNull(AuthVerificationService.inspectBrowserCookies("vimeo",
                HEADER + ".vimeo.com\tTRUE\t/\tTRUE\tnot-a-time\tvimeo\tvalue\n", header -> SessionState.UNKNOWN));
        assertTrue(AuthVerificationService.isValidBrowserCookieDump("# HTTP Cookie File\n"));
    }

    /**
     * Tests that TikTok passport classification requires explicit identity or
     * logout.
     */
    @Test
    public void requiresExplicitIdentityOrLogout() {
        assertEquals(SessionState.LOGGED_IN,
                AuthVerificationService
                        .classifyTikTokPassport("{\"data\":{\"user_id_str\":\"12345\"},\"message\":\"success\"}"));
        assertEquals(SessionState.LOGGED_OUT,
                AuthVerificationService.classifyTikTokPassport("{\"message\":\"session_expired\"}"));
        assertEquals(SessionState.LOGGED_OUT, AuthVerificationService.classifyTikTokPassport(
                "{\"data\":{\"description\":\"session expired, please sign in again\",\"error_code\":13,"
                        + "\"name\":\"session_expired\"},\"message\":\"error\"}"));
        assertEquals(SessionState.UNKNOWN, AuthVerificationService.classifyTikTokPassport(
                "{\"data\":{\"name\":\"session_expired\"},\"message\":\"error\"}"));
        assertEquals(SessionState.UNKNOWN,
                AuthVerificationService
                        .classifyTikTokPassport("{\"data\":{\"user_id_str\":\"0\"},\"message\":\"success\"}"));
        assertEquals(SessionState.UNKNOWN, AuthVerificationService.classifyTikTokPassport("{\"status\":0}"));
        assertEquals(SessionState.UNKNOWN, AuthVerificationService.classifyTikTokPassport("{\"error_code\":13}"));
        assertEquals(SessionState.UNKNOWN, AuthVerificationService.classifyTikTokPassport("blocked"));
    }

    /**
     * Tests that YouTube login state must be explicit and unambiguous.
     */
    @Test
    public void requireExplicitYoutubeLoginState() {
        assertEquals(SessionState.LOGGED_IN, LiveSessionChecker.classifyYouTube("{\"LOGGED_IN\": true}"));
        assertEquals(SessionState.LOGGED_OUT, LiveSessionChecker.classifyYouTube("{\"LOGGED_IN\": false}"));
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.classifyYouTube("page needs to be reloaded"));
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.classifyYouTube(
                "{\"LOGGED_IN\":true} {\"LOGGED_IN\":false}"));
    }

    /**
     * Tests that Twitter requires an account response and does not treat API
     * failure as logout.
     */
    @Test
    public void twitterRequiresAccountIgnoreApiFailure() {
        assertEquals(SessionState.LOGGED_IN, LiveSessionChecker.classifyTwitter(200,
                "{\"screen_name\":\"synthetic\"}"));
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.classifyTwitter(200,
                "{\"screen_name\":\"synthetic\",\"errors\":[{\"message\":\"blocked\"}]}"));
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.classifyTwitter(200,
                "{\"userState\":\"normal\"}"));
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.classifyTwitter(401, ""));
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.classifyTwitter(403, ""));
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.classifyTwitter(404, ""));
    }

    /**
     * Tests that the Twitter check uses only API cookies and requires a transaction
     * ID.
     */
    @Test
    public void checkTwitterCookieAndTxId() {
        String cookies = HEADER
                + "x.com\tFALSE\t/\tTRUE\t0\tauth_token\tweb\n"
                + "x.com\tFALSE\t/\tTRUE\t0\tct0\tweb_csrf\n"
                + "api.x.com\tFALSE\t/\tTRUE\t0\tauth_token\tapi\n"
                + "api.x.com\tFALSE\t/\tTRUE\t0\tct0\tapi_csrf\n";
        String web = CookiesFileService.toCookieHeaderForHost("x.com", cookies);
        String api = CookiesFileService.toCookieHeaderForHost("api.x.com", cookies);
        assertEquals("auth_token=web; ct0=web_csrf", web);
        assertEquals("auth_token=api; ct0=api_csrf", api);
        SessionState result = LiveSessionChecker.checkTwitter(api, () -> "synthetic-id", (header, id) -> {
            assertEquals(api, header);
            assertEquals("synthetic-id", id);
            return SessionState.LOGGED_IN;
        });
        assertEquals(SessionState.LOGGED_IN, result);
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.checkTwitter(api, () -> null, (header, id) -> {
            fail("A failed transaction generation must not probe or report success");
            return SessionState.LOGGED_IN;
        }));
        assertEquals(SessionState.UNKNOWN, LiveSessionChecker.checkTwitter("", () -> {
            fail("A missing API cookie must not generate a transaction");
            return "synthetic-id";
        }, (header, id) -> SessionState.LOGGED_IN));
    }

    /**
     * Tests that Twitter diagnostics exclude response details and only report error
     * codes.
     */
    @Test
    public void excludeTwitterResponseDetails() {
        assertEquals("34, 226", LiveSessionChecker.twitterErrorCodes(
                "{\"errors\":[{\"code\":34,\"message\":\"private\"},{\"code\":226}]}"));
        assertEquals("unavailable", LiveSessionChecker.twitterErrorCodes(
                "{\"errors\":[{\"code\":\"private\"}]}"));
        assertEquals("unavailable", LiveSessionChecker.twitterErrorCodes("<html>private</html>"));
    }

    /**
     * Tests that a manual cookie header is not accepted as a valid yt-dlp cookie
     * file.
     */
    @Test
    public void rejectManualCookieHeaderAsYtDlpFile() {
        var result = AuthVerificationService.verifyCookieContent("tiktok", "sessionid=synthetic").join();
        assertFalse(result.authenticated());
        assertTrue(result.retryable());
        assertTrue(result.message().contains("Netscape"));
    }

    /**
     * Tests that live checks only send cookies applicable to the target host and
     * path.
     */
    @Test
    public void liveChecksValidateCookieScope() {
        String cookies = HEADER
                + ".youtube.com\tTRUE\t/\tTRUE\t0\tvalid\tvalue\n"
                + ".google.com\tTRUE\t/\tTRUE\t0\tother\tprivate\n"
                + "youtube.com\tFALSE\t/\tTRUE\t0\thostonly\tprivate\n"
                + ".youtube.com\tTRUE\t/account\tTRUE\t0\tpath\tprivate\n"
                + ".youtube.com\tTRUE\t/\tTRUE\t1\texpired\tprivate\n";
        assertEquals("valid=value", CookiesFileService.toCookieHeaderForHost("www.youtube.com", cookies));
    }
}
