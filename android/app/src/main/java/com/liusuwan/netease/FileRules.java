package com.liusuwan.netease;

import java.util.Locale;

public final class FileRules {
    private FileRules() {
    }

    public static String safeFilename(String name) {
        if (name == null) {
            return "";
        }
        return name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
    }

    public static String buildFilename(String title, String artists) {
        String safeTitle = safeFilename(title == null ? "" : title);
        String safeArtists = safeFilename(artists == null ? "" : artists);
        String name = safeArtists.length() > 0
                ? safeTitle + " - " + safeArtists : safeTitle;
        return name.substring(0, Math.min(110, name.length()));
    }

    public static String sourceDirectory(String kind, String name) {
        String result;
        if ("search".equals(kind)) {
            result = "搜索-" + safeFilename(name);
        } else if ("playlist".equals(kind)) {
            result = "歌单-" + safeFilename(name);
        } else if ("toplist".equals(kind)) {
            result = "榜单-" + safeFilename(name);
        } else if ("artist".equals(kind)) {
            result = "歌手-" + safeFilename(name);
        } else if ("daily".equals(kind)) {
            result = "每日推荐";
        } else {
            result = "单曲";
        }
        result = result.replaceAll("[. ]+$", "");
        return result.length() == 0 ? "下载" : result;
    }

    public static String lyricPath(String audioFilename) {
        int dot = audioFilename.lastIndexOf('.');
        String base = dot >= 0 ? audioFilename.substring(0, dot) : audioFilename;
        return base + ".lrc";
    }

    public static String documentMimeType(String filename) {
        String lower = filename.toLowerCase(Locale.US);
        if (lower.endsWith(".mp3")) {
            return "audio/mpeg";
        }
        if (lower.endsWith(".flac")) {
            return "audio/flac";
        }
        // text/plain 可能被存储提供者补上 .txt；专用歌词类型不声明默认扩展名。
        return "text/x-lrc";
    }
}
