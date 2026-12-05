package com.liusuwan.netease;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class LoginCookieTest {
    @Test
    public void extractsOnlyMusicU() {
        assertEquals("MUSIC_U=token123", LoginCookie.extractMusicU(
                "__csrf=abc; MUSIC_U=token123; NMTID=other"));
        assertEquals("MUSIC_U=abc==", LoginCookie.extractMusicU(
                "appver=2.0.2; music_u = abc=="));
    }

    @Test
    public void rejectsMissingOrEmptyMusicU() {
        assertEquals("", LoginCookie.extractMusicU(null));
        assertEquals("", LoginCookie.extractMusicU(""));
        assertEquals("", LoginCookie.extractMusicU("NOT_MUSIC_U=abc; MUSIC_U="));
        assertEquals("", LoginCookie.extractMusicU("MUSIC_U"));
    }
}
