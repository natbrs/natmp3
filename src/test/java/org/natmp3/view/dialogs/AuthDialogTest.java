package org.natmp3.view.dialogs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Tests for the AuthDialog class.
 */
public class AuthDialogTest {
    
    /**
     * Tests that a SoundCloud "not found" error does not imply an authentication problem.
     */
    @Test
    public void soundCloud404IsNotAuthIssue() {
        assertFalse(AuthDialog.looksLikeAuthIssue(
                "error: [soundcloud:set] user/sets/login: unable to download json metadata: http error 404: not found"));
    }

    /**
     * Tests that explicit authentication failures still trigger the alert.
     */
    @Test
    public void detectsAuthIssuesAndIgnoresWarnings() {
        assertTrue(AuthDialog.looksLikeAuthIssue("error: [soundcloud:set] login required"));
        assertTrue(AuthDialog.looksLikeAuthIssue("error: [youtube] sign in to confirm your age"));
        assertTrue(AuthDialog.looksLikeAuthIssue("error: [soundcloud] http error 403: forbidden"));
        assertTrue(AuthDialog.looksLikeAuthIssue("error: [soundcloud] sign in required: http error 404"));
        assertTrue(AuthDialog.looksLikeAuthIssue("error: [youtube:tab] the caller does not have permission"));
        assertFalse(AuthDialog.looksLikeAuthIssue("warning: [youtube] sign in"));
        assertFalse(AuthDialog.looksLikeAuthIssue("error: unable to download video data: http error 403: forbidden"));
    }
}
