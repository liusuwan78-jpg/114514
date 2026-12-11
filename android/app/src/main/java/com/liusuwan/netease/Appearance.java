package com.liusuwan.netease;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;

/**
 * 外观配置：主题解析、调色板、强调色、字号、内置壁纸。
 * 不依赖任何第三方库，最低 API 21。
 */
public final class Appearance {

    public static final String KEY_THEME = "theme";
    public static final String KEY_ACCENT = "accent";
    public static final String KEY_FONT_SCALE = "font_scale";
    public static final String KEY_LAYOUT = "layout";
    public static final String KEY_PANEL_LOG = "panel_log";
    public static final String KEY_PANEL_PREVIEW = "panel_preview";
    public static final String KEY_PANEL_COMMENTS = "panel_comments";
    public static final String KEY_WALL_LIGHT_TYPE = "wallpaper_light_type";
    public static final String KEY_WALL_LIGHT_VALUE = "wallpaper_light_value";
    public static final String KEY_WALL_DARK_TYPE = "wallpaper_dark_type";
    public static final String KEY_WALL_DARK_VALUE = "wallpaper_dark_value";

    public static final String[] THEMES = {"system", "light", "dark"};
    public static final String[] THEME_LABELS = {"跟随系统", "浅色", "深色"};

    public static final String[] ACCENTS = {"red", "blue", "green", "purple", "orange"};
    public static final String[] ACCENT_LABELS = {"网易红", "海蓝", "松绿", "紫罗兰", "橙"};
    private static final int[] ACCENT_VALUES = {
            0xFFC20C0C, 0xFF1E6FD9, 0xFF1F9D55, 0xFF7B4BC4, 0xFFE07B12
    };

    public static final String[] FONT_SCALES = {"small", "medium", "large"};
    public static final String[] FONT_LABELS = {"小", "中", "大"};

    public static final String[] LAYOUTS = {"side", "stack"};
    public static final String[] LAYOUT_LABELS = {"左右分栏", "上下排列"};

    // id, 名称, 适用主题, 起始色, 结束色
    public static final String[][] PRESETS = {
            {"preset-white", "纯白", "light", "#FFFFFF", "#F7F8FA"},
            {"preset-cream", "米白", "light", "#FBF7EF", "#F3EDE1"},
            {"preset-mist", "浅灰蓝", "light", "#DDE7F3", "#F6FAFF"},
            {"preset-dawn", "晨雾渐变", "light", "#FBE3D2", "#DDE9F8"},
            {"preset-charcoal", "炭黑", "dark", "#1B1B1F", "#242428"},
            {"preset-slate", "深蓝灰", "dark", "#222B38", "#2C3644"},
            {"preset-midnight", "午夜渐变", "dark", "#0F1624", "#1D2B45"},
            {"preset-aurora", "极光渐变", "dark", "#102420", "#1B2B3E"}
    };

    private Appearance() {
    }

    public static Palette palette(Context context, SharedPreferences prefs) {
        boolean dark = isDark(context, prefs);
        Palette pal = new Palette();
        pal.dark = dark;
        pal.windowBg = Color.parseColor(dark ? "#16181C" : "#F4F5F7");
        pal.panelBg = Color.parseColor(dark ? "#1F2228" : "#FFFFFF");
        pal.panelAlt = Color.parseColor(dark ? "#262A31" : "#EEF0F3");
        pal.logBg = Color.parseColor(dark ? "#1B1E23" : "#FAFAFB");
        pal.text = Color.parseColor(dark ? "#E6E8EB" : "#1F2328");
        pal.textMuted = Color.parseColor(dark ? "#9AA1AB" : "#6B7280");
        pal.border = Color.parseColor(dark ? "#343A43" : "#D8DCE2");
        pal.accent = accentColor(prefs);
        return pal;
    }

    public static boolean isDark(Context context, SharedPreferences prefs) {
        String theme = prefs.getString(KEY_THEME, "system");
        if ("dark".equals(theme)) {
            return true;
        }
        if ("light".equals(theme)) {
            return false;
        }
        int mode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int accentColor(SharedPreferences prefs) {
        return ACCENT_VALUES[accentIndex(prefs)];
    }

    public static int accentIndex(SharedPreferences prefs) {
        String accent = prefs.getString(KEY_ACCENT, "red");
        for (int i = 0; i < ACCENTS.length; i++) {
            if (ACCENTS[i].equals(accent)) {
                return i;
            }
        }
        return 0;
    }

    public static String accentLabel(SharedPreferences prefs) {
        return ACCENT_LABELS[accentIndex(prefs)];
    }

    public static float fontScale(SharedPreferences prefs) {
        String scale = prefs.getString(KEY_FONT_SCALE, "medium");
        if ("small".equals(scale)) {
            return 0.88f;
        }
        if ("large".equals(scale)) {
            return 1.18f;
        }
        return 1.0f;
    }

    public static int sp(float baseSp, float scale) {
        return Math.max(Math.round(baseSp * scale), 9);
    }

    public static String[] presetColors(String presetId) {
        for (String[] preset : PRESETS) {
            if (preset[0].equals(presetId)) {
                return new String[]{preset[3], preset[4]};
            }
        }
        return new String[]{"#FFFFFF", "#F7F8FA"};
    }

    public static String presetLabel(String presetId) {
        for (String[] preset : PRESETS) {
            if (preset[0].equals(presetId)) {
                return preset[1];
            }
        }
        return presetId;
    }

    public static class Palette {
        public boolean dark;
        public int windowBg;
        public int panelBg;
        public int panelAlt;
        public int logBg;
        public int text;
        public int textMuted;
        public int border;
        public int accent;
    }
}
