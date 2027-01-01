# -*- coding: utf-8 -*-
"""小云下载 - 外观配置

集中处理：主题解析（跟随系统 / 浅色 / 深色）、调色板、强调色、字号，
以及 ttk / tk 控件的统一样式刷新。
"""

import tkinter as tk
from tkinter import ttk

THEMES = ("system", "light", "dark")
ACCENTS = ("red", "blue", "green", "purple", "orange")
FONT_SCALES = ("small", "medium", "large")

ACCENT_COLORS = {
    "red": "#C20C0C",
    "blue": "#1E6FD9",
    "green": "#1F9D55",
    "purple": "#7B4BC4",
    "orange": "#E07B12",
}

ACCENT_LABELS = {
    "red": "网易红",
    "blue": "海蓝",
    "green": "松绿",
    "purple": "紫罗兰",
    "orange": "橙",
}

THEME_LABELS = {
    "system": "跟随系统",
    "light": "浅色",
    "dark": "深色",
}

FONT_LABELS = {
    "small": "小",
    "medium": "中",
    "large": "大",
}

LAYOUT_LABELS = {
    "side": "左右分栏",
    "stack": "上下排列",
}

DEFAULT_APPEARANCE = {
    "theme": "system",
    "accent": "red",
    "font_scale": "medium",
    "panel_log": True,
    "panel_preview": True,
    "panel_comments": True,
    "layout": "side",
    "wallpaper_light_type": "preset",
    "wallpaper_light_value": "preset-white",
    "wallpaper_dark_type": "preset",
    "wallpaper_dark_value": "preset-charcoal",
}

_LIGHT = {
    "window_bg": "#F4F5F7",
    "panel_bg": "#FFFFFF",
    "panel_alt": "#EEF0F3",
    "header_bg": "#FFFFFF",
    "input_bg": "#FFFFFF",
    "log_bg": "#FAFAFB",
    "text": "#1F2328",
    "text_muted": "#6B7280",
    "border": "#D8DCE2",
}

_DARK = {
    "window_bg": "#16181C",
    "panel_bg": "#1F2228",
    "panel_alt": "#262A31",
    "header_bg": "#1F2228",
    "input_bg": "#24272E",
    "log_bg": "#1B1E23",
    "text": "#E6E8EB",
    "text_muted": "#9AA1AB",
    "border": "#343A43",
}

_FONT_STEPS = {
    "small": {"body": 9, "small": 8, "title": 10, "big": 14, "brand": 16},
    "medium": {"body": 10, "small": 9, "title": 11, "big": 18, "brand": 18},
    "large": {"body": 12, "small": 11, "title": 13, "big": 22, "brand": 22},
}


def _hex_to_rgb(value):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))


def _rgb_to_hex(rgb):
    return "#%02X%02X%02X" % (rgb[0], rgb[1], rgb[2])


def blend(color_a, color_b, ratio_a):
    """按比例混合两个颜色，ratio_a 是 color_a 的占比。"""
    a = _hex_to_rgb(color_a)
    b = _hex_to_rgb(color_b)
    return _rgb_to_hex(tuple(int(a[i] * ratio_a + b[i] * (1 - ratio_a))
                             for i in range(3)))


def darken(color, ratio=0.85):
    return _rgb_to_hex(tuple(int(c * ratio) for c in _hex_to_rgb(color)))


def load_appearance(cfg):
    """从配置文件读取 appearance，缺失/非法字段回退默认值。"""
    raw = (cfg or {}).get("appearance") or {}
    result = dict(DEFAULT_APPEARANCE)
    for key, default in DEFAULT_APPEARANCE.items():
        value = raw.get(key)
        if isinstance(default, bool):
            if isinstance(value, bool):
                result[key] = value
        elif isinstance(default, str):
            if isinstance(value, str) and value:
                result[key] = value
    if result["theme"] not in THEMES:
        result["theme"] = DEFAULT_APPEARANCE["theme"]
    if result["accent"] not in ACCENTS:
        result["accent"] = DEFAULT_APPEARANCE["accent"]
    if result["font_scale"] not in FONT_SCALES:
        result["font_scale"] = DEFAULT_APPEARANCE["font_scale"]
    if result["layout"] not in ("side", "stack"):
        result["layout"] = DEFAULT_APPEARANCE["layout"]
    for key in ("wallpaper_light_type", "wallpaper_dark_type"):
        if result[key] not in ("preset", "image"):
            result[key] = "preset"
    return result


def save_appearance(cfg, appearance):
    cfg["appearance"] = dict(appearance)


def system_uses_light():
    """Windows 10/11 读取系统深浅；Win7 无该项或读取失败按浅色处理。"""
    try:
        import winreg
        key = winreg.OpenKey(
            winreg.HKEY_CURRENT_USER,
            r"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize")
        try:
            value, _ = winreg.QueryValueEx(key, "AppsUseLightTheme")
        finally:
            winreg.CloseKey(key)
        return bool(value)
    except Exception:
        return True


def resolve_theme(appearance):
    theme = appearance.get("theme", "system")
    if theme == "dark":
        return "dark"
    if theme == "light":
        return "light"
    return "light" if system_uses_light() else "dark"


def palette(theme, accent):
    colors = dict(_DARK if theme == "dark" else _LIGHT)
    accent_color = ACCENT_COLORS.get(accent, ACCENT_COLORS["red"])
    colors["accent"] = accent_color
    colors["accent_hover"] = darken(accent_color, 0.86)
    colors["accent_text"] = "#FFFFFF"
    colors["selection_bg"] = accent_color
    colors["selection_fg"] = "#FFFFFF"
    colors["theme"] = theme
    return colors


def font(scale, role="body"):
    steps = _FONT_STEPS.get(scale) or _FONT_STEPS["medium"]
    size = steps.get(role, steps["body"])
    return ("Microsoft YaHei", size)


def font_bold(scale, role="body"):
    family, size = font(scale, role)
    return (family, size, "bold")


def row_height(scale):
    steps = _FONT_STEPS.get(scale) or _FONT_STEPS["medium"]
    return int(steps["body"] * 2.3)


class ThemeManager(object):
    """登记普通 tk 控件，主题变化时统一刷新；ttk 控件通过 Style 刷新。"""

    def __init__(self, root):
        self.root = root
        self.style = ttk.Style(root)
        try:
            self.style.theme_use("clam")
        except tk.TclError:
            pass
        self.pal = palette("light", "red")
        self.scale = "medium"
        self._tk_widgets = []
        self._callbacks = []

    def register(self, widget, bg_key="panel_bg", fg_key="text",
                 extra=None):
        self._tk_widgets.append((widget, bg_key, fg_key, extra or {}))
        self._apply_tk_widget(widget, bg_key, fg_key, extra or {})

    def on_change(self, callback):
        self._callbacks.append(callback)

    def _apply_tk_widget(self, widget, bg_key, fg_key, extra):
        options = {
            "background": self.pal.get(bg_key, self.pal["panel_bg"]),
            "foreground": self.pal.get(fg_key, self.pal["text"]),
        }
        options.update(extra)
        for key in list(options.keys()):
            value = options[key]
            if callable(value):
                value = value(self.pal, self.scale)
            try:
                widget.configure(**{key: value})
            except Exception:
                pass
        if isinstance(widget, tk.Text):
            for key, value in (("insertbackground", self.pal["text"]),
                               ("selectbackground", self.pal["selection_bg"]),
                               ("selectforeground", self.pal["selection_fg"])):
                try:
                    widget.configure(**{key: value})
                except Exception:
                    pass

    def apply(self, theme, accent, scale):
        self.pal = palette(theme, accent)
        self.scale = scale
        self._apply_styles()
        for widget, bg_key, fg_key, extra in self._tk_widgets:
            self._apply_tk_widget(widget, bg_key, fg_key, extra)
        for callback in self._callbacks:
            try:
                callback(self.pal, scale)
            except Exception:
                pass

    def _apply_styles(self):
        pal = self.pal
        scale = self.scale
        style = self.style
        body_font = font(scale, "body")
        small_font = font(scale, "small")

        style.configure(".", font=body_font)
        style.configure("TFrame", background=pal["window_bg"])
        style.configure("Panel.TFrame", background=pal["panel_bg"])
        style.configure("Header.TFrame", background=pal["header_bg"])
        style.configure("TLabel", background=pal["window_bg"],
                        foreground=pal["text"])
        style.configure("Panel.TLabel", background=pal["panel_bg"],
                        foreground=pal["text"])
        style.configure("SideTitle.TLabel", background=pal["panel_bg"],
                        foreground=pal["text"], font=font(scale, "title"))
        style.configure("SideMuted.TLabel", background=pal["panel_bg"],
                        foreground=pal["text_muted"], font=font(scale, "small"))
        style.configure("Panel.TCheckbutton", background=pal["panel_bg"],
                        foreground=pal["text"])
        style.map("Panel.TCheckbutton",
                  background=[("active", pal["panel_bg"])])
        style.configure("Panel.TRadiobutton", background=pal["panel_bg"],
                        foreground=pal["text"])
        style.map("Panel.TRadiobutton",
                  background=[("active", pal["panel_bg"])])
        style.configure("Muted.TLabel", background=pal["window_bg"],
                        foreground=pal["text_muted"], font=small_font)
        style.configure("PanelMuted.TLabel", background=pal["panel_bg"],
                        foreground=pal["text_muted"], font=small_font)
        style.configure("Title.TLabel", background=pal["panel_bg"],
                        foreground=pal["text"], font=font(scale, "title"))
        style.configure("Brand.TLabel", background=pal["panel_bg"],
                        foreground=pal["accent"],
                        font=font_bold(scale, "brand"))

        style.configure("TButton", background=pal["panel_alt"],
                        foreground=pal["text"], focuscolor=pal["accent"],
                        padding=(10, 5))
        style.map("TButton",
                  background=[("active", pal["accent"]),
                              ("pressed", pal["accent_hover"])],
                  foreground=[("active", pal["accent_text"]),
                              ("pressed", pal["accent_text"])])
        style.configure("Accent.TButton", background=pal["accent"],
                        foreground=pal["accent_text"], padding=(10, 5))
        style.map("Accent.TButton",
                  background=[("active", pal["accent_hover"]),
                              ("pressed", pal["accent_hover"])],
                  foreground=[("active", pal["accent_text"])])

        style.configure("TEntry", fieldbackground=pal["input_bg"],
                        foreground=pal["text"], insertcolor=pal["text"],
                        bordercolor=pal["border"], lightcolor=pal["border"],
                        darkcolor=pal["border"])
        style.map("TEntry",
                  fieldbackground=[("readonly", pal["panel_alt"])],
                  foreground=[("disabled", pal["text_muted"])])

        style.configure("TCheckbutton", background=pal["window_bg"],
                        foreground=pal["text"])
        style.map("TCheckbutton",
                  background=[("active", pal["window_bg"])],
                  foreground=[("disabled", pal["text_muted"])])

        style.configure("Treeview", background=pal["panel_bg"],
                        fieldbackground=pal["panel_bg"],
                        foreground=pal["text"], rowheight=row_height(scale),
                        bordercolor=pal["border"], font=body_font)
        style.map("Treeview",
                  background=[("selected", pal["selection_bg"])],
                  foreground=[("selected", pal["selection_fg"])])
        style.configure("Treeview.Heading", background=pal["panel_alt"],
                        foreground=pal["text"], relief="flat",
                        font=small_font)
        style.map("Treeview.Heading",
                  background=[("active", pal["panel_alt"])])

        style.configure("TProgressbar", background=pal["accent"],
                        troughcolor=pal["panel_alt"], bordercolor=pal["border"],
                        lightcolor=pal["accent"], darkcolor=pal["accent"])
        style.configure("TScrollbar", background=pal["panel_alt"],
                        troughcolor=pal["panel_bg"], bordercolor=pal["border"],
                        arrowcolor=pal["text_muted"])
        style.map("TScrollbar",
                  background=[("active", pal["accent"])])
        style.configure("TLabelframe", background=pal["window_bg"],
                        foreground=pal["text"], bordercolor=pal["border"])
        style.configure("TLabelframe.Label", background=pal["window_bg"],
                        foreground=pal["text"])
        style.configure("TPanedwindow", background=pal["window_bg"])
        style.configure("Sash", sashthickness=6,
                        background=pal["border"])
