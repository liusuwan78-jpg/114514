# -*- coding: utf-8 -*-
"""小云下载 - 壁纸

深浅主题各一套壁纸：内置纯色/渐变，或本地图片（复制进应用目录）。
最终输出「壁纸 + 主题色遮罩」合成图，交给 Tk 的 Canvas 显示。
"""

import os
import shutil

from PIL import Image, ImageTk

import netease_downloader as nd

# id, 名称, 适用主题, 起始色, 结束色
PRESETS = [
    ("preset-white", "纯白", "light", "#FFFFFF", "#F7F8FA"),
    ("preset-cream", "米白", "light", "#FBF7EF", "#F3EDE1"),
    ("preset-mist", "浅灰蓝", "light", "#DDE7F3", "#F6FAFF"),
    ("preset-dawn", "晨雾渐变", "light", "#FBE3D2", "#DDE9F8"),
    ("preset-charcoal", "炭黑", "dark", "#1B1B1F", "#242428"),
    ("preset-slate", "深蓝灰", "dark", "#222B38", "#2C3644"),
    ("preset-midnight", "午夜渐变", "dark", "#0F1624", "#1D2B45"),
    ("preset-aurora", "极光渐变", "dark", "#102420", "#1B2B3E"),
]

PRESET_MAP = dict((item[0], item) for item in PRESETS)

_CACHE_LIMIT = 4
_cache = {}
_order = []


def presets_for(theme):
    return [item for item in PRESETS if item[2] == theme]


def preset_label(preset_id):
    item = PRESET_MAP.get(preset_id)
    return item[1] if item else preset_id


def appearance_dir():
    path = os.path.join(nd.app_dir(), "appearance")
    if not os.path.isdir(path):
        try:
            os.makedirs(path)
        except Exception:
            pass
    return path


def _wall_prefix(theme):
    return "wall_%s" % theme


def _remove_old_files(theme):
    folder = appearance_dir()
    prefix = _wall_prefix(theme) + "."
    try:
        for name in os.listdir(folder):
            if name.startswith(prefix):
                try:
                    os.remove(os.path.join(folder, name))
                except Exception:
                    pass
    except Exception:
        pass


def copy_local_image(theme, source_path):
    """校验并复制本地图片，返回应用目录内的文件名。"""
    with Image.open(source_path) as probe:
        probe.verify()
    ext = os.path.splitext(source_path)[1].lower()
    if ext not in (".jpg", ".jpeg", ".png", ".bmp", ".gif", ".webp"):
        ext = ".jpg"
    _remove_old_files(theme)
    name = _wall_prefix(theme) + ext
    shutil.copyfile(source_path, os.path.join(appearance_dir(), name))
    return name


def image_path(appearance, theme):
    if appearance.get("wallpaper_%s_type" % theme) != "image":
        return None
    value = appearance.get("wallpaper_%s_value" % theme) or ""
    if not value:
        return None
    path = os.path.join(appearance_dir(), value)
    return path if os.path.isfile(path) else None


def _gradient(colors, width, height):
    start = Image.new("RGB", (1, height))
    top = _rgb(colors[0])
    bottom = _rgb(colors[1])
    for y in range(height):
        ratio = float(y) / max(height - 1, 1)
        start.putpixel((0, y), (
            int(top[0] + (bottom[0] - top[0]) * ratio),
            int(top[1] + (bottom[1] - top[1]) * ratio),
            int(top[2] + (bottom[2] - top[2]) * ratio)))
    return start.resize((width, height))


def _rgb(value):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))


def _cover_fit(image, width, height):
    src_w, src_h = image.size
    if src_w <= 0 or src_h <= 0:
        return image.resize((width, height), Image.LANCZOS)
    scale = max(float(width) / src_w, float(height) / src_h)
    new_size = (max(int(src_w * scale), width), max(int(src_h * scale), height))
    resized = image.resize(new_size, Image.LANCZOS)
    left = (new_size[0] - width) // 2
    top = (new_size[1] - height) // 2
    return resized.crop((left, top, left + width, top + height))


def build_background(theme, appearance, width, height, pal, scrim=0.58):
    """返回 ImageTk.PhotoImage；失败返回 None。"""
    width = max(int(width), 160)
    height = max(int(height), 120)
    value = appearance.get("wallpaper_%s_value" % theme) or ""
    key = (theme, appearance.get("wallpaper_%s_type" % theme), value,
           width, height, pal.get("window_bg"))
    if key in _cache:
        return _cache[key]

    path = image_path(appearance, theme)
    base_image = None
    if path:
        try:
            with Image.open(path) as image:
                base_image = _cover_fit(image.convert("RGB"), width, height)
        except Exception:
            base_image = None

    if base_image is None:
        preset = PRESET_MAP.get(value)
        if preset is None or preset[2] != theme:
            preset = [p for p in PRESETS if p[2] == theme][0]
        base_image = _gradient((preset[3], preset[4]), width, height)

    scrim_layer = Image.new("RGB", (width, height), _rgb(pal["window_bg"]))
    composed = Image.blend(base_image, scrim_layer, scrim)
    try:
        photo = ImageTk.PhotoImage(composed)
    except Exception:
        return None

    _cache[key] = photo
    _order.append(key)
    while len(_order) > _CACHE_LIMIT:
        old = _order.pop(0)
        _cache.pop(old, None)
    return photo
