package com.liusuwan.netease;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class FileRulesTest {
    @Test
    public void sanitizesAndTruncatesFilenames() {
        assertEquals("a_b_c_d_e_f_g_h_i_j",
                FileRules.safeFilename("a\\b/c:d*e?f\"g<h>i|j"));
        String filename = FileRules.buildFilename("歌/曲", "甲/乙");
        assertEquals("歌_曲 - 甲_乙", filename);
        assertEquals(110, FileRules.buildFilename(repeat('歌', 80), repeat('手', 80)).length());
    }

    @Test
    public void buildsEverySourceCategory() {
        assertEquals("搜索-周杰伦", FileRules.sourceDirectory("search", " 周杰伦 "));
        assertEquals("歌单-我的_收藏", FileRules.sourceDirectory("playlist", "我的:收藏"));
        assertEquals("榜单-飙升榜", FileRules.sourceDirectory("toplist", "飙升榜"));
        assertEquals("歌手-周杰伦", FileRules.sourceDirectory("artist", "周杰伦"));
        assertEquals("单曲", FileRules.sourceDirectory("single", "任意"));
        assertEquals("每日推荐", FileRules.sourceDirectory("daily", ""));
        assertEquals("搜索-abc", FileRules.sourceDirectory("search", "abc. "));
    }

    @Test
    public void lyricUsesSameBaseName() {
        assertEquals("歌曲.现场版.lrc", FileRules.lyricPath("歌曲.现场版.mp3"));
        assertEquals("歌曲.lrc", FileRules.lyricPath("歌曲"));
        assertTrue(FileRules.lyricPath("歌曲.flac").endsWith(".lrc"));
    }

    @Test
    public void preservesLyricExtensionWhenCreatingSafDocument() {
        assertEquals("text/x-lrc", FileRules.documentMimeType("歌曲.lrc"));
        assertEquals("text/x-lrc", FileRules.documentMimeType("歌曲.LRC"));
        assertEquals("audio/mpeg", FileRules.documentMimeType("歌曲.mp3"));
        assertEquals("audio/flac", FileRules.documentMimeType("歌曲.flac"));
    }

    private static String repeat(char value, int count) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < count; i++) {
            result.append(value);
        }
        return result.toString();
    }
}
