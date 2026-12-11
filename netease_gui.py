#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
小云下载 - 图形界面版（tkinter）

- 顶部搜索栏 + 歌曲勾选列表 + 侧边封面/评论面板 + 日志
- 支持三档主题（跟随系统 / 浅色 / 深色）、强调色、字号
- 深浅主题各一套壁纸（内置纯色/渐变或本地图片）
- 选中歌曲预览封面，并读取网易云热门评论
- 64 位 exe，Windows 7 SP1 及以上
- 复用 netease_downloader 的全部下载 / ID3 / 歌词逻辑
"""

import os
import sys

# --windowed 打包后 sys.stdout 可能是 None，必须在导入下载器之前兜底
if sys.stdout is None:
    sys.stdout = open(os.devnull, "w")
if sys.stderr is None:
    sys.stderr = open(os.devnull, "w")

import queue
import threading
import traceback

import tkinter as tk
from tkinter import filedialog, messagebox, simpledialog, ttk

import netease_downloader as nd
import windows_login
import appearance as ap
import wallpaper
import cover

APP_NAME = "小云下载"
APP_TITLE = APP_NAME  # 窗口标题不显示版本号
ACTIVATION_CODE = "1002946359"
QQ_GROUP = "1002946359"

QUALITY_LEVELS = [("exhigh", "320k 极高"), ("higher", "192k 较高"),
                  ("standard", "128k 标准")]


class _QueueWriter(object):
    """把下载器里的 print 输出转发到 GUI 日志框"""

    def __init__(self, q):
        self.q = q

    def write(self, text):
        if text:
            self.q.put(("log", text))

    def flush(self):
        pass

    def isatty(self):
        return False


class App(tk.Tk):

    def __init__(self):
        tk.Tk.__init__(self)
        self.title(APP_TITLE)
        self._set_window_icon()
        self.geometry("1000x700")
        self.minsize(840, 580)

        self.cfg = nd.load_config()
        self.appearance = ap.load_appearance(self.cfg)
        self.theme = ap.resolve_theme(self.appearance)
        self.theme_mgr = ap.ThemeManager(self)
        self.theme_mgr.apply(self.theme, self.appearance["accent"],
                             self.appearance["font_scale"])

        # 激活门禁：未激活先弹激活框，不通过不进入主界面
        self.activated_ok = bool(self.cfg.get("activated"))
        if not self.activated_ok:
            self.withdraw()
            self.activated_ok = self._require_activation()
            if not self.activated_ok:
                self.destroy()
                return
            self.deiconify()

        self.output_dir = self.cfg.get("output_dir") or os.path.join(
            nd.app_dir(), "音乐")
        self.quality = tk.StringVar(value=self.cfg.get("level") or "exhigh")
        self.with_lyric = tk.BooleanVar(
            value=bool(self.cfg.get("with_lyric", True)))
        self.cookie = self.cfg.get("cookie") or ""
        nd.set_cookie(self.cookie)

        self.q = queue.Queue()
        self.songs = []            # 当前列表里的歌曲
        self.checked = {}          # 列表行 id -> 是否勾选
        self.source_subdir = "搜索"  # 当前列表来源（决定分类子文件夹）
        self.downloading = False
        self.login_running = False
        self.worker = None

        self._bg_photo = None
        self._cover_photo = None
        self._cover_seq = 0
        self._selected_id = None
        self._resize_job = None
        self._wall_vars = {
            "light": tk.StringVar(),
            "dark": tk.StringVar(),
        }

        self._build_menu()
        self._build_body()
        self._update_wall_labels()
        self._apply_visibility()
        self._show_placeholder()

        sys.stdout = _QueueWriter(self.q)
        sys.stderr = _QueueWriter(self.q)
        self.after(120, self._update_background)
        self.after(100, self._poll)
        self.bind("<Configure>", self._on_configure)
        self.bind("<FocusIn>", self._on_focus)
        self.protocol("WM_DELETE_WINDOW", self._on_close)

    # ==================== 激活 ====================
    def _set_window_icon(self):
        """设置窗口标题栏图标；找不到则忽略，不影响功能"""
        for p in (nd.resource_path("app.ico"),
                  nd.resource_path(os.path.join("assets", "app.ico")),
                  os.path.join(nd.app_dir(), "app.ico")):
            try:
                if p and os.path.exists(p):
                    self.iconbitmap(p)
                    return
            except Exception:
                pass

    def _require_activation(self):
        """模态激活框：返回 True 表示激活成功，False 表示用户取消。"""
        pal = self.theme_mgr.pal
        dlg = tk.Toplevel(self)
        dlg.title("激活 - " + APP_NAME)
        dlg.geometry("400x220")
        dlg.resizable(False, False)
        dlg.configure(background=pal["panel_bg"])
        dlg.transient(self)
        dlg.grab_set()
        try:
            dlg.update_idletasks()
            x = self.winfo_rootx() + (self.winfo_width() - 400) // 2
            y = self.winfo_rooty() + (self.winfo_height() - 220) // 2
            dlg.geometry("+%d+%d" % (max(x, 0), max(y, 0)))
        except Exception:
            pass

        ttk.Label(dlg, text="请输入激活码以使用 " + APP_NAME,
                  style="SideTitle.TLabel").pack(pady=(20, 8))
        entry = ttk.Entry(dlg, font=ap.font(self.appearance["font_scale"], "title"),
                          justify="center")
        entry.pack(padx=32, fill=tk.X)
        entry.focus_set()
        ttk.Label(dlg, text="激活码可加入 QQ 群 %s 获取" % QQ_GROUP,
                  style="PanelMuted.TLabel").pack(pady=(10, 0))
        result = [False]

        def on_ok():
            code = entry.get().strip()
            if code == ACTIVATION_CODE:
                self.cfg["activated"] = True
                nd.save_config(self.cfg)
                messagebox.showinfo("激活成功",
                                    "激活成功，欢迎使用 " + APP_NAME,
                                    parent=dlg)
                result[0] = True
                dlg.destroy()
            else:
                messagebox.showerror(
                    "激活失败",
                    "激活码不正确，请加入 QQ 群 %s 获取" % QQ_GROUP,
                    parent=dlg)
                entry.select_range(0, tk.END)
                entry.focus_set()

        def on_cancel():
            dlg.destroy()

        btns = ttk.Frame(dlg, style="Panel.TFrame")
        btns.pack(pady=14)
        ttk.Button(btns, text="确定", width=10, style="Accent.TButton",
                   command=on_ok).pack(side=tk.LEFT, padx=6)
        ttk.Button(btns, text="取消", width=10,
                   command=on_cancel).pack(side=tk.LEFT, padx=6)
        entry.bind("<Return>", lambda e: on_ok())
        entry.bind("<Escape>", lambda e: on_cancel())
        dlg.protocol("WM_DELETE_WINDOW", on_cancel)
        self.wait_window(dlg)
        return result[0]

    def reset_activation(self):
        if messagebox.askyesno(
                "重置激活",
                "确定要清除激活状态吗？\n下次启动需要重新输入激活码。",
                parent=self):
            cfg = nd.load_config()
            cfg["activated"] = False
            nd.save_config(cfg)
            self.cfg = cfg
            messagebox.showinfo("已重置",
                                "激活状态已清除，下次启动需重新激活。",
                                parent=self)

    # ==================== 菜单 ====================
    def _build_menu(self):
        bar = tk.Menu(self)

        m_func = tk.Menu(bar, tearoff=0)
        m_func.add_command(label="搜索歌曲", command=self.do_search)
        m_func.add_command(label="下载单曲（ID / 链接）", command=self.do_single)
        m_func.add_command(label="歌手热门歌曲", command=self.do_artist)
        m_func.add_command(label="歌单下载（ID / 链接）", command=self.do_playlist)
        m_func.add_command(label="官方榜单", command=self.do_toplist)
        m_func.add_command(label="每日推荐（需登录）", command=self.do_daily)
        bar.add_cascade(label="功能", menu=m_func)

        m_set = tk.Menu(bar, tearoff=0)
        m_set.add_command(label="界面设置...", command=self._open_interface_settings)
        self._theme_var = tk.StringVar(value=self.appearance["theme"])
        m_theme = tk.Menu(m_set, tearoff=0)
        for value in ("system", "light", "dark"):
            m_theme.add_radiobutton(label=ap.THEME_LABELS[value], value=value,
                                    variable=self._theme_var,
                                    command=self._on_theme_menu)
        m_set.add_cascade(label="主题", menu=m_theme)
        m_set.add_separator()
        m_set.add_command(label="下载目录...", command=self.set_output_dir)
        m_set.add_command(
            label="账号登录（自动获取 Cookie）...", command=self.login_account,
            state=tk.NORMAL if windows_login.is_available() else tk.DISABLED)
        m_set.add_command(label="手动填写 Cookie...", command=self.set_cookie)
        m_quality = tk.Menu(m_set, tearoff=0)
        for value, label in QUALITY_LEVELS:
            m_quality.add_radiobutton(label=label, value=value,
                                      variable=self.quality,
                                      command=self.save_settings)
        m_set.add_cascade(label="音质", menu=m_quality)
        m_set.add_separator()
        m_set.add_command(label="重置激活...", command=self.reset_activation)
        bar.add_cascade(label="设置", menu=m_set)

        m_help = tk.Menu(bar, tearoff=0)
        m_help.add_command(label="关于", command=self.show_about)
        bar.add_cascade(label="帮助", menu=m_help)

        self.config(menu=bar)

    # ==================== 界面 ====================
    def _build_body(self):
        # 背景画布：承载壁纸，内容控件以面板形式叠在上面
        self.bg_canvas = tk.Canvas(self, highlightthickness=0, bd=0)
        self.bg_canvas.place(x=0, y=0, relwidth=1, relheight=1)
        self.theme_mgr.register(self.bg_canvas, "window_bg", "text")

        header = ttk.Frame(self, style="Panel.TFrame", padding=8)
        header.pack(fill=tk.X, padx=14, pady=(12, 6))
        ttk.Label(header, text="关键词:", style="Panel.TLabel").pack(side=tk.LEFT)
        self.kw_var = tk.StringVar()
        self.kw_entry = ttk.Entry(header, textvariable=self.kw_var)
        self.kw_entry.pack(side=tk.LEFT, fill=tk.X, expand=True, padx=6)
        self.kw_entry.bind("<Return>", lambda e: self.do_search())
        self.search_btn = ttk.Button(header, text="搜索", style="Accent.TButton",
                                     command=self.do_search)
        self.search_btn.pack(side=tk.LEFT)
        ttk.Button(header, text="打开下载目录",
                   command=self.open_output_dir).pack(side=tk.LEFT, padx=(6, 0))

        self.split = ttk.PanedWindow(self, orient=tk.HORIZONTAL)
        self.split.pack(fill=tk.BOTH, expand=True, padx=14, pady=(0, 8))

        self.left_pane = ttk.Frame(self.split, style="Panel.TFrame", padding=8)
        self.right_pane = ttk.Frame(self.split, style="Panel.TFrame", padding=10)
        self.split.add(self.left_pane, weight=1)
        self.split.add(self.right_pane, weight=0)

        self._build_left(self.left_pane)
        self._build_side_panel(self.right_pane)
        self._apply_split_options()

    def _build_left(self, parent):
        tools = ttk.Frame(parent, style="Panel.TFrame")
        tools.pack(fill=tk.X, pady=(0, 6))
        ttk.Button(tools, text="全选",
                   command=lambda: self.check_all(True)).pack(side=tk.LEFT)
        ttk.Button(tools, text="全不选",
                   command=lambda: self.check_all(False)).pack(side=tk.LEFT, padx=4)
        self.lyric_chk = ttk.Checkbutton(
            tools, text="同时下载歌词(.lrc)", variable=self.with_lyric,
            style="Panel.TCheckbutton", command=self.save_settings)
        self.lyric_chk.pack(side=tk.RIGHT)

        tree_row = ttk.Frame(parent, style="Panel.TFrame")
        tree_row.pack(side=tk.TOP, fill=tk.BOTH, expand=True)
        columns = ("sel", "name", "artists", "album", "fee")
        self.tree = ttk.Treeview(tree_row, columns=columns, show="headings",
                                 selectmode="browse")
        for col, text, width, anchor in (
                ("sel", "下载", 46, tk.CENTER),
                ("name", "歌名", 260, tk.W),
                ("artists", "歌手", 150, tk.W),
                ("album", "专辑", 190, tk.W),
                ("fee", "类型", 60, tk.CENTER)):
            self.tree.heading(col, text=text)
            self.tree.column(col, width=width, anchor=anchor,
                             stretch=(col != "sel"))
        tree_scroll = ttk.Scrollbar(tree_row, orient=tk.VERTICAL,
                                    command=self.tree.yview)
        self.tree.configure(yscrollcommand=tree_scroll.set)
        self.tree.pack(side=tk.LEFT, fill=tk.BOTH, expand=True)
        tree_scroll.pack(side=tk.LEFT, fill=tk.Y)
        self.tree.bind("<Button-1>", self._on_tree_click)
        self.tree.bind("<<TreeviewSelect>>", self._on_tree_select)

        bottom = ttk.Frame(parent, style="Panel.TFrame")
        bottom.pack(side=tk.TOP, fill=tk.X, pady=(6, 4))
        self.dl_btn = ttk.Button(bottom, text="开始下载", style="Accent.TButton",
                                 command=self.start_download)
        self.dl_btn.pack(side=tk.LEFT)
        self.progress = ttk.Progressbar(bottom, mode="determinate", maximum=100)
        self.progress.pack(side=tk.LEFT, fill=tk.X, expand=True, padx=8)
        self.status_var = tk.StringVar(value="就绪。输入关键词搜索，或用“功能”菜单。")
        ttk.Label(bottom, textvariable=self.status_var,
                  style="Panel.TLabel").pack(side=tk.LEFT)

        self.log_holder = ttk.Frame(parent, style="Panel.TFrame")
        self.log_holder.pack(side=tk.TOP, fill=tk.X)
        ttk.Label(self.log_holder, text="日志",
                  style="Panel.TLabel").pack(anchor="w")
        log_row = ttk.Frame(self.log_holder, style="Panel.TFrame")
        log_row.pack(fill=tk.X)
        self.log_text = tk.Text(log_row, height=6, state=tk.DISABLED,
                                wrap=tk.NONE, relief=tk.FLAT, bd=0)
        log_scroll = ttk.Scrollbar(log_row, orient=tk.VERTICAL,
                                   command=self.log_text.yview)
        self.log_text.configure(yscrollcommand=log_scroll.set)
        self.log_text.pack(side=tk.LEFT, fill=tk.BOTH, expand=True)
        log_scroll.pack(side=tk.LEFT, fill=tk.Y)
        self.theme_mgr.register(
            self.log_text, "log_bg", "text",
            {"font": lambda pal, scale: ap.font(scale, "small")})

    def _build_side_panel(self, parent):
        self.preview_box = ttk.Frame(parent, style="Panel.TFrame")
        self.preview_box.pack(fill=tk.X)

        self.cover_label = tk.Label(self.preview_box, bd=0,
                                    highlightthickness=0)
        self.cover_label.pack(pady=(2, 8))
        self.theme_mgr.register(self.cover_label, "panel_bg", "text")

        self.song_title = ttk.Label(self.preview_box, text="未选择歌曲",
                                    style="SideTitle.TLabel", wraplength=270,
                                    justify=tk.LEFT)
        self.song_title.pack(anchor="w", fill=tk.X)
        self.song_artist = ttk.Label(self.preview_box, text="",
                                     style="Panel.TLabel", wraplength=270,
                                     justify=tk.LEFT)
        self.song_artist.pack(anchor="w", fill=tk.X, pady=(2, 0))
        self.song_album = ttk.Label(self.preview_box, text="",
                                    style="SideMuted.TLabel", wraplength=270,
                                    justify=tk.LEFT)
        self.song_album.pack(anchor="w", fill=tk.X, pady=(2, 6))

        self.comment_box = ttk.Frame(parent, style="Panel.TFrame")
        self.comment_box.pack(fill=tk.BOTH, expand=True)
        ttk.Label(self.comment_box, text="热门评论",
                  style="Panel.TLabel").pack(anchor="w", pady=(4, 2))
        comment_row = ttk.Frame(self.comment_box, style="Panel.TFrame")
        comment_row.pack(fill=tk.BOTH, expand=True)
        self.comment_text = tk.Text(comment_row, height=8, wrap=tk.WORD,
                                    state=tk.DISABLED, relief=tk.FLAT, bd=0)
        comment_scroll = ttk.Scrollbar(comment_row, orient=tk.VERTICAL,
                                       command=self.comment_text.yview)
        self.comment_text.configure(yscrollcommand=comment_scroll.set)
        self.comment_text.pack(side=tk.LEFT, fill=tk.BOTH, expand=True)
        comment_scroll.pack(side=tk.LEFT, fill=tk.Y)
        self.theme_mgr.register(
            self.comment_text, "panel_bg", "text",
            {"font": lambda pal, scale: ap.font(scale, "small")})

    # ==================== 主题 / 壁纸 ====================
    def _on_theme_menu(self):
        self.appearance["theme"] = self._theme_var.get()
        self._save_appearance()
        self.apply_theme()

    def apply_theme(self):
        self.theme = ap.resolve_theme(self.appearance)
        self.theme_mgr.apply(self.theme, self.appearance["accent"],
                             self.appearance["font_scale"])
        try:
            self._theme_var.set(self.appearance["theme"])
        except Exception:
            pass
        self._update_background()
        if self._selected_id is not None:
            self._on_tree_select()
        else:
            self._show_placeholder()
        self._update_wall_labels()

    def _on_focus(self, event=None):
        if event is not None and event.widget is not self:
            return
        if self.appearance.get("theme") != "system":
            return
        if ap.resolve_theme(self.appearance) != self.theme:
            self.apply_theme()

    def _on_configure(self, event=None):
        if event is not None and event.widget is not self:
            return
        if self._resize_job:
            try:
                self.after_cancel(self._resize_job)
            except Exception:
                pass
        self._resize_job = self.after(160, self._update_background)

    def _update_background(self):
        self._resize_job = None
        if not self.winfo_exists():
            return
        width = self.winfo_width()
        height = self.winfo_height()
        if width < 120 or height < 120:
            return
        try:
            photo = wallpaper.build_background(
                self.theme, self.appearance, width, height, self.theme_mgr.pal)
        except Exception:
            photo = None
        if photo is None:
            return
        self._bg_photo = photo
        try:
            self.bg_canvas.delete("bg")
            self.bg_canvas.create_image(0, 0, anchor="nw", image=photo,
                                        tags="bg")
            self.bg_canvas.tag_lower("bg")
        except Exception:
            pass

    def _update_wall_labels(self):
        for theme in ("light", "dark"):
            typ = self.appearance.get("wallpaper_%s_type" % theme)
            value = self.appearance.get("wallpaper_%s_value" % theme) or ""
            if typ == "image":
                text = "本地图片：%s" % value
            else:
                text = "内置：%s" % wallpaper.preset_label(value)
            self._wall_vars[theme].set(text)

    def _pick_wallpaper_file(self, theme):
        path = filedialog.askopenfilename(
            parent=self, title="选择%s壁纸" % ("浅色" if theme == "light" else "深色"),
            filetypes=[("图片", "*.jpg *.jpeg *.png *.bmp *.gif *.webp"),
                       ("所有文件", "*.*")])
        if not path:
            return
        try:
            name = wallpaper.copy_local_image(theme, path)
        except Exception as error:
            messagebox.showerror("壁纸", "无法读取该图片：%s" % error, parent=self)
            return
        self.appearance["wallpaper_%s_type" % theme] = "image"
        self.appearance["wallpaper_%s_value" % theme] = name
        self._save_appearance()
        self._update_wall_labels()
        self.apply_theme()

    def _choose_wallpaper_preset(self, theme):
        pal = self.theme_mgr.pal
        presets = wallpaper.presets_for(theme)
        dlg = tk.Toplevel(self)
        dlg.title("内置壁纸")
        dlg.geometry("320x300")
        dlg.configure(background=pal["panel_bg"])
        dlg.transient(self)
        dlg.grab_set()
        lb = tk.Listbox(dlg, background=pal["panel_bg"], foreground=pal["text"],
                        selectbackground=pal["selection_bg"],
                        selectforeground=pal["selection_fg"],
                        highlightthickness=0, bd=0)
        lb.pack(fill=tk.BOTH, expand=True, padx=10, pady=10)
        for item in presets:
            lb.insert(tk.END, item[1])
        lb.selection_set(0)
        result = [None]

        def ok():
            selection = lb.curselection()
            if selection:
                result[0] = presets[selection[0]][0]
            dlg.destroy()

        btns = ttk.Frame(dlg, style="Panel.TFrame")
        btns.pack(pady=(0, 10))
        ttk.Button(btns, text="使用", style="Accent.TButton",
                   command=ok).pack(side=tk.LEFT, padx=4)
        ttk.Button(btns, text="取消", command=dlg.destroy).pack(side=tk.LEFT)
        lb.bind("<Double-Button-1>", lambda e: ok())
        self.wait_window(dlg)
        if result[0]:
            self.appearance["wallpaper_%s_type" % theme] = "preset"
            self.appearance["wallpaper_%s_value" % theme] = result[0]
            self._save_appearance()
            self._update_wall_labels()
            self.apply_theme()

    def _apply_split_options(self):
        side = self.appearance.get("layout") == "side"
        try:
            self.split.configure(orient=tk.HORIZONTAL if side else tk.VERTICAL)
        except Exception:
            pass
        try:
            self.split.paneconfigure(self.left_pane, weight=1)
            self.split.paneconfigure(self.right_pane, weight=0,
                                     minsize=330 if side else 250)
        except Exception:
            pass

    def _apply_visibility(self):
        appearance = self.appearance
        if appearance.get("panel_log"):
            self.log_holder.pack(side=tk.TOP, fill=tk.X)
        else:
            self.log_holder.pack_forget()

        self.preview_box.pack_forget()
        self.comment_box.pack_forget()
        if appearance.get("panel_preview"):
            self.preview_box.pack(fill=tk.X)
        if appearance.get("panel_comments"):
            self.comment_box.pack(fill=tk.BOTH, expand=True)

        show_panel = bool(appearance.get("panel_preview")
                          or appearance.get("panel_comments"))
        self._show_right_pane(show_panel)
        if show_panel:
            self._apply_split_options()

    def _show_right_pane(self, show):
        try:
            panes = self.split.panes()
        except Exception:
            panes = ()
        is_pane = str(self.right_pane) in panes
        if show and not is_pane:
            try:
                self.split.add(self.right_pane, weight=0)
            except Exception:
                pass
        elif not show and is_pane:
            try:
                self.split.forget(self.right_pane)
            except Exception:
                pass

    def _set_layout(self, _key, value):
        self.appearance["layout"] = value
        self._save_appearance()
        self._apply_split_options()
        if self._selected_id is not None:
            self._on_tree_select()
        else:
            self._show_placeholder()

    def _set_theme_value(self, _key, value):
        self.appearance["theme"] = value
        self._save_appearance()
        self.apply_theme()

    def _set_accent(self, _key, value):
        self.appearance["accent"] = value
        self._save_appearance()
        self.apply_theme()

    def _set_font_scale(self, _key, value):
        self.appearance["font_scale"] = value
        self._save_appearance()
        self.apply_theme()

    def _set_flag(self, key, value):
        self.appearance[key] = bool(value)
        self._save_appearance()
        self._apply_visibility()

    def _open_interface_settings(self):
        pal = self.theme_mgr.pal
        dlg = tk.Toplevel(self)
        dlg.title("界面设置")
        dlg.transient(self)
        dlg.configure(background=pal["window_bg"])
        dlg.resizable(False, False)
        body = ttk.Frame(dlg, style="Panel.TFrame", padding=16)
        body.pack(fill=tk.BOTH, expand=True, padx=10, pady=10)
        holders = []
        row = [0]

        def add_label(text):
            ttk.Label(body, text=text, style="Panel.TLabel").grid(
                row=row[0], column=0, sticky="w", pady=6)

        def add_radios(key, values, labels, callback):
            frame = ttk.Frame(body, style="Panel.TFrame")
            frame.grid(row=row[0], column=1, sticky="w")
            var = tk.StringVar(value=self.appearance.get(key, values[0]))
            holders.append(var)
            for value in values:
                ttk.Radiobutton(
                    frame, text=labels.get(value, value), value=value,
                    variable=var, style="Panel.TRadiobutton",
                    command=lambda v=value: callback(key, v)
                ).pack(side=tk.LEFT, padx=(0, 10))

        add_label("主题")
        add_radios("theme", ap.THEMES, ap.THEME_LABELS, self._set_theme_value)
        row[0] += 1
        add_label("强调色")
        add_radios("accent", ap.ACCENTS, ap.ACCENT_LABELS, self._set_accent)
        row[0] += 1
        add_label("字号")
        add_radios("font_scale", ap.FONT_SCALES, ap.FONT_LABELS,
                   self._set_font_scale)
        row[0] += 1
        add_label("布局")
        add_radios("layout", ("side", "stack"), ap.LAYOUT_LABELS,
                   self._set_layout)
        row[0] += 1

        add_label("显示模块")
        flags = ttk.Frame(body, style="Panel.TFrame")
        flags.grid(row=row[0], column=1, sticky="w")
        for key, text in (("panel_log", "日志"),
                          ("panel_preview", "封面"),
                          ("panel_comments", "评论")):
            var = tk.BooleanVar(value=bool(self.appearance.get(key, True)))
            holders.append(var)
            ttk.Checkbutton(
                flags, text=text, variable=var, style="Panel.TCheckbutton",
                command=lambda k=key, v=var: self._set_flag(k, v.get())
            ).pack(side=tk.LEFT, padx=(0, 10))
        row[0] += 1

        for theme, text in (("light", "浅色壁纸"), ("dark", "深色壁纸")):
            add_label(text)
            line = ttk.Frame(body, style="Panel.TFrame")
            line.grid(row=row[0], column=1, sticky="w")
            ttk.Label(line, textvariable=self._wall_vars[theme],
                      style="PanelMuted.TLabel", width=22).pack(side=tk.LEFT)
            ttk.Button(line, text="预设…",
                       command=lambda t=theme: self._choose_wallpaper_preset(t)
                       ).pack(side=tk.LEFT, padx=(6, 0))
            ttk.Button(line, text="本地图片…",
                       command=lambda t=theme: self._pick_wallpaper_file(t)
                       ).pack(side=tk.LEFT, padx=(4, 0))
            row[0] += 1

        ttk.Button(dlg, text="关闭", command=dlg.destroy).pack(pady=(0, 12))
        dlg._holders = holders
        try:
            dlg.update_idletasks()
            x = self.winfo_rootx() + (self.winfo_width() - dlg.winfo_width()) // 2
            y = self.winfo_rooty() + (self.winfo_height() - dlg.winfo_height()) // 3
            dlg.geometry("+%d+%d" % (max(x, 0), max(y, 0)))
        except Exception:
            pass

    # ==================== 列表操作 ====================
    def fill_songs(self, songs, source_subdir):
        self.tree.delete(*self.tree.get_children())
        self.checked.clear()
        self.songs = songs
        self.source_subdir = source_subdir
        for i, s in enumerate(songs):
            iid = str(i)
            self.checked[iid] = True
            self.tree.insert("", tk.END, iid=iid, values=(
                "√", s.get("name") or "", s.get("artists") or "",
                s.get("album") or "", s.get("fee") or ""))
        self.status_var.set("共 %d 首（点击“下载”列切换勾选）" % len(songs))
        if self.tree.get_children():
            self.tree.selection_set("0")

    def _on_tree_click(self, event):
        region = self.tree.identify_region(event.x, event.y)
        if region != "cell":
            return
        iid = self.tree.identify_row(event.y)
        col = self.tree.identify_column(event.x)
        if iid and col == "#1":
            self.checked[iid] = not self.checked.get(iid, False)
            self.tree.set(iid, "sel", "√" if self.checked[iid] else "")
            return "break"

    def check_all(self, value):
        for iid in self.tree.get_children():
            self.checked[iid] = value
            self.tree.set(iid, "sel", "√" if value else "")

    # ==================== 选中 / 封面 / 评论 ====================
    def _cover_size(self):
        return 220 if self.appearance.get("layout") == "side" else 130

    def _show_placeholder(self):
        try:
            size = self._cover_size()
            image = cover.placeholder(self.theme_mgr.pal, size)
            self._cover_photo = cover.to_photo(
                image, size, self, self.theme_mgr.pal["panel_bg"])
            self.cover_label.configure(image=self._cover_photo)
        except Exception:
            pass

    def _on_tree_select(self, event=None):
        selection = self.tree.selection()
        if not selection:
            return
        iid = selection[0]
        try:
            song = self.songs[int(iid)]
        except (ValueError, IndexError):
            return
        song_id = song.get("id")
        self._selected_id = song_id
        self.song_title.configure(text=song.get("name") or "未知歌曲")
        self.song_artist.configure(text=song.get("artists") or "")
        self.song_album.configure(text=song.get("album") or "")

        self._cover_seq += 1
        seq = self._cover_seq
        want_cover = bool(self.appearance.get("panel_preview"))
        want_comments = bool(self.appearance.get("panel_comments"))
        url = song.get("cover") or ""

        if want_cover:
            self._show_placeholder()
        if not want_cover and not want_comments:
            return

        def work():
            image = None
            comments = None
            if want_cover:
                try:
                    image = cover.fetch_image(song_id, url)
                except Exception:
                    image = None
            if want_comments:
                try:
                    comments = nd.get_hot_comments(song_id, 30)
                except Exception:
                    comments = []
            self.q.put(("song_media", (seq, image, comments)))

        thread = threading.Thread(target=work, name="song-media")
        thread.daemon = True
        thread.start()

    def _render_media(self, payload):
        seq, image, comments = payload
        if seq != self._cover_seq:
            return
        pal = self.theme_mgr.pal
        if image is not None and self.appearance.get("panel_preview"):
            try:
                size = self._cover_size()
                self._cover_photo = cover.to_photo(
                    image, size, self, pal["panel_bg"])
                self.cover_label.configure(image=self._cover_photo)
            except Exception:
                self._show_placeholder()
        elif self.appearance.get("panel_preview"):
            self._show_placeholder()
        if comments is not None:
            self._render_comments(comments)

    def _render_comments(self, comments):
        try:
            self.comment_text.configure(state=tk.NORMAL)
            self.comment_text.delete("1.0", tk.END)
            if not comments:
                self.comment_text.insert(tk.END, "暂无热门评论\n")
            else:
                for item in comments:
                    head = "%s · %s 赞" % (item.get("user") or "匿名",
                                          item.get("liked", 0))
                    self.comment_text.insert(tk.END, head + "\n")
                    self.comment_text.insert(
                        tk.END, (item.get("content") or "") + "\n\n")
            self.comment_text.configure(state=tk.DISABLED)
        except Exception:
            pass

    # ==================== 后台任务 ====================
    def _run_async(self, func, on_done=None):
        """后台线程跑网络任务，结果通过队列回到 UI 线程"""
        def runner():
            try:
                result = func()
                self.q.put(("task_done", (on_done, result, None)))
            except Exception as e:
                self.q.put(("task_done", (on_done, None, e)))
        t = threading.Thread(target=runner)
        t.daemon = True
        t.start()

    def _poll(self):
        try:
            while True:
                kind, payload = self.q.get_nowait()
                if kind == "log":
                    self._append_log(payload)
                elif kind == "status":
                    self.status_var.set(payload)
                elif kind == "progress":
                    self.progress["value"] = payload
                elif kind == "task_done":
                    on_done, result, err = payload
                    if err is not None:
                        self._append_log("[ERROR] %s\n" % err)
                        messagebox.showerror("出错了", str(err), parent=self)
                    elif on_done:
                        on_done(result)
                elif kind == "download_done":
                    self._download_finished(payload)
                elif kind == "song_media":
                    self._render_media(payload)
        except queue.Empty:
            pass
        self.after(100, self._poll)

    def _append_log(self, text):
        self.log_text.configure(state=tk.NORMAL)
        for line in text.splitlines():
            line = line.split("\r")[-1].rstrip()
            if not line.strip():
                continue
            self.log_text.insert(tk.END, line + "\n")
        # 防止日志无限增长
        if int(self.log_text.index("end-1c").split(".")[0]) > 600:
            self.log_text.delete("1.0", "200.0")
        self.log_text.see(tk.END)
        self.log_text.configure(state=tk.DISABLED)

    # ==================== 功能：加载歌曲 ====================
    def do_search(self):
        kw = self.kw_var.get().strip()
        if not kw:
            self.status_var.set("请输入搜索关键词")
            return
        self.status_var.set("搜索中: %s ..." % kw)
        self._run_async(lambda: nd.search_songs(kw, limit=30),
                        lambda songs: self._on_songs_loaded(
                            songs, "搜索-" + nd.safe_filename(kw)))

    def do_single(self):
        text = simpledialog.askstring("下载单曲", "歌曲 ID 或链接:", parent=self)
        if not text:
            return
        try:
            sid = nd.extract_id(text)
        except Exception as e:
            messagebox.showerror("出错了", str(e), parent=self)
            return
        self.status_var.set("获取歌曲信息...")

        def load():
            details = nd.get_songs_detail([sid])
            out = []
            for t in details:
                album = t.get("al") or {}
                out.append({"id": t["id"], "name": t.get("name", ""),
                            "artists": nd.join_artists(t),
                            "album": album.get("name", ""),
                            "cover": album.get("picUrl", "")})
            return out
        self._run_async(load, lambda songs: self._on_songs_loaded(songs, "单曲"))

    def do_artist(self):
        kw = simpledialog.askstring("歌手热门歌曲", "歌手名:", parent=self)
        if not kw:
            return
        self.status_var.set("搜索歌手: %s ..." % kw)

        def load():
            return nd.search_artists(kw, limit=8)

        def after(artists):
            if not artists:
                messagebox.showinfo("提示", "没有找到该歌手", parent=self)
                return
            names = ["%s（ID %s）" % (a["name"], a["id"]) for a in artists]
            idx = self._choose("选择歌手", names)
            if idx is None:
                return
            artist = artists[idx]
            self.status_var.set("获取 %s 的热门歌曲..." % artist["name"])
            self._run_async(
                lambda: nd.get_artist_hot_songs(artist["id"]),
                lambda songs: self._on_songs_loaded(
                    songs, "歌手-" + nd.safe_filename(artist["name"])))
        self._run_async(load, after)

    def do_playlist(self):
        text = simpledialog.askstring("歌单下载", "歌单 ID 或链接:", parent=self)
        if not text:
            return
        try:
            pid = nd.extract_id(text)
        except Exception as e:
            messagebox.showerror("出错了", str(e), parent=self)
            return
        self.status_var.set("获取歌单...")
        self._run_async(lambda: nd.get_playlist_detail(pid),
                        self._on_playlist_loaded)

    def _on_playlist_loaded(self, playlist):
        tracks = (playlist or {}).get("tracks") or []
        if not tracks:
            messagebox.showinfo("提示", "歌单为空或需要登录", parent=self)
            return
        name = playlist.get("name") or "未知歌单"
        self._on_songs_loaded(self._tracks_to_songs(tracks),
                              "歌单-" + nd.safe_filename(name))

    def do_toplist(self):
        self.status_var.set("获取榜单...")

        def after(lists):
            if not lists:
                return
            names = [l["name"] for l in lists]
            idx = self._choose("选择榜单", names)
            if idx is None:
                return
            item = lists[idx]
            self.status_var.set("获取榜单歌曲: %s ..." % item["name"])

            def load():
                return nd.get_playlist_detail(item["id"])

            def loaded(playlist):
                tracks = (playlist or {}).get("tracks") or []
                self._on_songs_loaded(self._tracks_to_songs(tracks),
                                      "榜单-" + nd.safe_filename(item["name"]))
            self._run_async(load, loaded)
        self._run_async(nd.get_toplist, after)

    def do_daily(self):
        if not self.cookie:
            messagebox.showinfo("提示", "每日推荐需要登录，请先在“设置”里账号登录或填写 Cookie",
                                parent=self)
            return
        self.status_var.set("获取每日推荐...")
        self._run_async(nd.get_daily_recommend_songs,
                        lambda songs: self._on_songs_loaded(songs, "每日推荐"))

    def _tracks_to_songs(self, tracks):
        out = []
        for t in tracks:
            album = t.get("al") or {}
            out.append({"id": t["id"], "name": t.get("name", ""),
                        "artists": nd.join_artists(t),
                        "album": album.get("name", ""),
                        "cover": album.get("picUrl", "")})
        return out

    def _on_songs_loaded(self, songs, source_subdir):
        if not songs:
            self.status_var.set("没有结果")
            messagebox.showinfo("提示", "没有找到歌曲", parent=self)
            return
        self.fill_songs(songs, source_subdir)
        self._append_log("已加载 %d 首，分类目录: %s\n" % (len(songs), source_subdir))

    def _choose(self, title, names):
        """简单的单选弹窗，返回索引或 None"""
        pal = self.theme_mgr.pal
        dlg = tk.Toplevel(self)
        dlg.title(title)
        dlg.geometry("360x380")
        dlg.configure(background=pal["panel_bg"])
        dlg.transient(self)
        dlg.grab_set()
        lb = tk.Listbox(dlg, background=pal["panel_bg"], foreground=pal["text"],
                        selectbackground=pal["selection_bg"],
                        selectforeground=pal["selection_fg"],
                        highlightthickness=0, bd=0)
        lb.pack(fill=tk.BOTH, expand=True, padx=8, pady=8)
        for n in names:
            lb.insert(tk.END, n)
        lb.selection_set(0)
        result = [None]

        def ok():
            sel = lb.curselection()
            if sel:
                result[0] = sel[0]
            dlg.destroy()
        btns = ttk.Frame(dlg, style="Panel.TFrame")
        btns.pack(pady=(0, 8))
        ttk.Button(btns, text="确定", style="Accent.TButton",
                   command=ok).pack(side=tk.LEFT, padx=4)
        ttk.Button(btns, text="取消", command=dlg.destroy).pack(side=tk.LEFT)
        lb.bind("<Double-Button-1>", lambda e: ok())
        self.wait_window(dlg)
        return result[0]

    # ==================== 下载 ====================
    def start_download(self):
        if self.downloading:
            return
        selected = []
        for iid in self.tree.get_children():
            if self.checked.get(iid):
                selected.append(self.songs[int(iid)])
        if not selected:
            messagebox.showinfo("提示", "请先搜索并勾选要下载的歌曲", parent=self)
            return

        subdir = self.source_subdir.rstrip(". ") or "下载"
        out_dir = os.path.join(self.output_dir, subdir)
        with_lyric = bool(self.with_lyric.get())
        level = self.quality.get()
        total = len(selected)
        self.downloading = True
        self.dl_btn.configure(state=tk.DISABLED)
        self.search_btn.configure(state=tk.DISABLED)
        self.progress["value"] = 0
        self._append_log("\n开始下载 %d 首 -> %s（歌词: %s）\n" % (
            total, out_dir, "是" if with_lyric else "否"))

        def runner():
            ok = 0
            for i, song in enumerate(selected):
                self.q.put(("status", "[%d/%d] %s" % (
                    i + 1, total, song.get("name") or "")))
                try:
                    path = nd.download_one(song["id"], out_dir, level=level,
                                           with_lyric=with_lyric)
                    if path:
                        ok += 1
                except Exception as e:
                    self.q.put(("log", "[ERROR] %s\n" % e))
                    try:
                        nd.log_traceback()
                    except Exception:
                        pass
                self.q.put(("progress", (i + 1) * 100.0 / total))
            self.q.put(("download_done", (ok, total, out_dir)))

        self.worker = threading.Thread(target=runner)
        self.worker.daemon = True
        self.worker.start()

    def _download_finished(self, payload):
        ok, total, out_dir = payload
        self.downloading = False
        self.dl_btn.configure(state=tk.NORMAL)
        self.search_btn.configure(state=tk.NORMAL)
        self.status_var.set("完成：成功 %d / %d" % (ok, total))
        self._append_log("完成：成功 %d / %d，保存在 %s\n" % (ok, total, out_dir))
        messagebox.showinfo("下载完成", "成功 %d / %d\n保存位置:\n%s" % (ok, total, out_dir),
                            parent=self)

    # ==================== 设置 ====================
    def save_settings(self):
        cfg = nd.load_config()
        cfg["output_dir"] = self.output_dir
        cfg["level"] = self.quality.get()
        cfg["with_lyric"] = bool(self.with_lyric.get())
        cfg["cookie"] = self.cookie
        cfg["appearance"] = dict(self.appearance)
        nd.save_config(cfg)
        self.cfg = cfg

    def _save_appearance(self):
        cfg = nd.load_config()
        cfg["appearance"] = dict(self.appearance)
        if "activated" in self.cfg:
            cfg["activated"] = self.cfg["activated"]
        nd.save_config(cfg)
        self.cfg = cfg
        try:
            self.status_var.set("界面设置已保存")
        except Exception:
            pass

    def set_output_dir(self):
        d = filedialog.askdirectory(initialdir=self.output_dir, parent=self)
        if d:
            self.output_dir = d
            self.save_settings()
            self.status_var.set("下载目录: %s" % d)

    def login_account(self):
        if not windows_login.is_available():
            messagebox.showinfo("提示", "当前版本仅支持手动填写 Cookie。", parent=self)
            return
        if self.login_running:
            self.status_var.set("登录窗口已打开，请完成登录或取消")
            return
        self.login_running = True
        self.status_var.set("请在官方登录窗口中完成网易云账号登录...")

        def login():
            try:
                return windows_login.run_login()
            except Exception as e:
                return e

        self._run_async(login, self._login_finished)

    def _login_finished(self, result):
        self.login_running = False
        if isinstance(result, Exception):
            self.status_var.set("账号登录失败")
            messagebox.showerror("账号登录失败", str(result), parent=self)
            return
        if result is None:
            self.status_var.set("已取消账号登录")
            return
        self.cookie = result
        nd.set_cookie(self.cookie)
        self.save_settings()
        self.status_var.set("登录成功，Cookie 已自动保存")
        messagebox.showinfo("登录成功", "网易云 Cookie 已自动保存。", parent=self)

    def set_cookie(self):
        c = simpledialog.askstring(
            "手动填写 Cookie", "填入 MUSIC_U=xxx（VIP / 每日推荐需要）:",
            initialvalue=self.cookie, parent=self)
        if c is not None:
            self.cookie = c.strip()
            nd.set_cookie(self.cookie)
            self.save_settings()
            self.status_var.set("Cookie 已保存")

    def open_output_dir(self):
        path = self.output_dir
        try:
            if not os.path.isdir(path):
                os.makedirs(path)
            if os.name == "nt":
                os.startfile(path)
            else:
                self.status_var.set("下载目录: %s" % path)
        except Exception as e:
            messagebox.showerror("出错了", str(e), parent=self)

    def show_about(self):
        messagebox.showinfo(
            "关于",
            "%s v%s\n\n单页图形版：搜索 / 单曲 / 歌手 / 歌单 / 榜单 / 每日推荐\n"
            "支持深浅主题、壁纸、封面预览与热门评论。\n"
            "激活码 / QQ 群：%s\n"
            "当前下载目录:\n%s" % (APP_NAME, nd.APP_VERSION, QQ_GROUP,
                                   self.output_dir),
            parent=self)

    def _on_close(self):
        if self.login_running:
            messagebox.showinfo("账号登录", "请先完成或取消登录窗口中的操作。", parent=self)
            return
        if self.downloading:
            if not messagebox.askyesno("确认退出", "正在下载，确定要退出吗？", parent=self):
                return
        self.save_settings()
        self.destroy()


def main():
    try:
        app = App()
        if not getattr(app, "activated_ok", True):
            return
        app.mainloop()
    except Exception:
        try:
            nd.log_traceback()
        except Exception:
            pass
        raise


if __name__ == "__main__":
    main()
