# -*- coding: utf-8 -*-
"""小云下载 - 封面获取与解码（Pillow）

网络/磁盘读取在后台线程完成，返回 PIL.Image；
真正创建 Tk 图片对象由主线程调用 to_photo()。
"""

import hashlib
import io
import os

from PIL import Image, ImageDraw, ImageTk

import netease_downloader as nd

_IMAGE_CACHE_LIMIT = 24
_image_cache = {}
_image_order = []


def cache_dir():
    path = os.path.join(nd.app_dir(), "cache", "cover")
    if not os.path.isdir(path):
        try:
            os.makedirs(path)
        except Exception:
            pass
    return path


def _cache_path(song_id, url):
    digest = hashlib.md5(("%s|%s" % (song_id, url)).encode("utf-8")).hexdigest()
    return os.path.join(cache_dir(), "%s-%s.img" % (song_id, digest[:8]))


def with_size(url, size=300):
    if not url:
        return ""
    sep = "&" if "?" in url else "?"
    return "%s%sparam=%dy%d" % (url, sep, size, size)


def _download(url):
    try:
        response = nd.SESSION.get(url, timeout=12, verify=nd.ca_bundle())
        if response.status_code != 200 or not response.content:
            return None
        return response.content
    except Exception:
        return None


def _cache_get(song_id):
    if song_id in _image_cache:
        return _image_cache[song_id]
    return None


def _cache_put(song_id, image):
    _image_cache[song_id] = image
    _image_order.append(song_id)
    while len(_image_order) > _IMAGE_CACHE_LIMIT:
        old = _image_order.pop(0)
        _image_cache.pop(old, None)


def fetch_image(song_id, url):
    """阻塞调用：返回 PIL.Image 或 None。适合放在后台线程。"""
    image = _cache_get(song_id)
    if image is not None:
        return image
    if not url:
        return None
    path = _cache_path(song_id, url)
    data = None
    if os.path.isfile(path):
        try:
            with open(path, "rb") as f:
                data = f.read()
        except Exception:
            data = None
    if not data:
        data = _download(with_size(url))
        if data:
            try:
                with open(path, "wb") as f:
                    f.write(data)
            except Exception:
                pass
    if not data:
        return None
    try:
        with Image.open(io.BytesIO(data)) as raw:
            image = raw.convert("RGB")
    except Exception:
        return None
    _cache_put(song_id, image)
    return image


def to_photo(image, size, master=None, background="#FFFFFF"):
    """主线程调用：把 PIL.Image 缩放到 size 的方形画布并转成 PhotoImage。"""
    box = (size, size)
    canvas = Image.new("RGB", box, background)
    try:
        copy = image.copy()
        copy.thumbnail(box, Image.LANCZOS)
        left = (size - copy.size[0]) // 2
        top = (size - copy.size[1]) // 2
        canvas.paste(copy, (left, top))
    except Exception:
        pass
    return ImageTk.PhotoImage(canvas, master=master)


def placeholder(pal, size=300):
    """无封面时的占位图：两色块 + 音符。"""
    panel = pal.get("panel_alt", "#EEF0F3")
    accent = pal.get("accent", "#C20C0C")
    image = Image.new("RGB", (size, size), _rgb(panel))
    draw = ImageDraw.Draw(image)
    center_x = size // 2
    center_y = size // 2
    radius = max(size // 9, 8)
    cx = center_x + radius // 2
    cy = center_y + radius
    draw.ellipse((cx - radius, cy - radius, cx + radius, cy + radius),
                 fill=_rgb(accent))
    stem_w = max(radius // 2, 4)
    draw.rectangle((cx + radius - stem_w, cy - radius * 3,
                    cx + radius, cy), fill=_rgb(accent))
    draw.rectangle((cx + radius - stem_w, cy - radius * 3,
                    cx + radius + stem_w * 2, cy - radius * 3 + stem_w),
                   fill=_rgb(accent))
    return image


def _rgb(value):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))
