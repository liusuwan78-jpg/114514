package com.liusuwan.netease;

public final class LoginCookie {
    private LoginCookie() {
    }

    public static String extractMusicU(String cookieHeader) {
        if (cookieHeader == null) {
            return "";
        }
        String[] cookies = cookieHeader.split(";");
        for (String cookie : cookies) {
            int equals = cookie.indexOf('=');
            if (equals < 0) {
                continue;
            }
            String name = cookie.substring(0, equals).trim();
            String value = cookie.substring(equals + 1).trim();
            if ("MUSIC_U".equalsIgnoreCase(name) && value.length() > 0) {
                return "MUSIC_U=" + value;
            }
        }
        return "";
    }
}
