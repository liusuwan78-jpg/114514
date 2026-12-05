#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Windows WebView2 登录助手调用协议（Python 3.4 兼容）。"""

import json
import os
import subprocess
import sys


class LoginError(Exception):
    pass


def _app_dir():
    if getattr(sys, "frozen", False):
        return os.path.dirname(os.path.abspath(sys.executable))
    return os.path.dirname(os.path.abspath(__file__))


def find_helper(base_dir=None):
    base_dir = base_dir or _app_dir()
    for directory in (base_dir, os.path.join(base_dir, "login")):
        path = os.path.join(directory, "NetEaseLogin.exe")
        if os.path.isfile(path):
            return path
    return None


def is_available():
    return find_helper() is not None


def has_music_u(cookie):
    if not isinstance(cookie, str):
        return False
    for item in cookie.split(";"):
        name, sep, value = item.partition("=")
        if sep and name.strip().upper() == "MUSIC_U" and value.strip():
            return True
    return False


def _decode(value):
    if isinstance(value, bytes):
        return value.decode("utf-8", "replace")
    return value or ""


def run_login():
    helper = find_helper()
    if helper is None:
        raise LoginError("未找到 NetEaseLogin.exe，请使用完整现代版压缩包。")

    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0) if os.name == "nt" else 0
    try:
        process = subprocess.Popen(
            [helper], stdout=subprocess.PIPE, stderr=subprocess.PIPE,
            creationflags=flags)
    except OSError as e:
        raise LoginError("无法启动登录助手：%s" % e)

    stdout, stderr = process.communicate()
    if process.returncode == 2:
        return None
    if process.returncode == 3:
        raise LoginError(
            "未安装 Microsoft Edge WebView2 Runtime，请安装后重试。下载地址：\n"
            "https://developer.microsoft.com/zh-cn/microsoft-edge/webview2/")
    if process.returncode != 0:
        message = _decode(stderr).strip()
        if "MUSIC_U" in message.upper():
            message = ""
        raise LoginError(message or "登录助手运行失败（退出码 %s）" % process.returncode)

    try:
        result = json.loads(_decode(stdout))
        cookie = result["cookie"]
    except (TypeError, ValueError, KeyError):
        raise LoginError("登录助手返回的数据无效，请重新登录。")
    if not has_music_u(cookie):
        raise LoginError("未取得有效登录状态，请确认已登录网易云账号。")
    return cookie
