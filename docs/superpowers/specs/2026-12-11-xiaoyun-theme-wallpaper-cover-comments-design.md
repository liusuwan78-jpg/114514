# 小云下载 · 主题 / 壁纸 / 封面预览 / 热门评论 设计

- 日期：2026-12-11
- 状态：待用户审阅
- 涉及：Windows GUI（`netease_gui.py`，Python 3.8.10 64 位 / tkinter + Pillow）、Android（Java，minSdk 21）

## 1. 背景

当前两端（Windows tkinter 图形版、Android 版）都只是下载器：搜索 / 单曲 / 歌手 / 歌单 / 榜单 / 每日推荐 + 下载 + 歌词。界面固定为浅色，无壁纸、无封面展示、无评论。

用户希望：

1. 支持黑白（深/浅）主题切换；
2. 支持更改壁纸；
3. 支持预览音乐封面；
4. 若可行，接入网易云评论区（只读热门评论）；
5. 界面可自定义。

## 2. 目标与范围

### 2.1 第一期（本期交付）

- 三档主题：跟随系统 / 浅色 / 深色；
- 深浅各一套壁纸：内置纯色/渐变 + 本地图片；
- 界面自定义：强调色、字体大小、模块显示/隐藏、布局（左右分栏 / 上下排列）；
- 主界面侧边封面预览面板（**按用户要求并入第一期**）；
- 两端同步实现。

### 2.2 第二期

- 网易云热门评论区（免登录只读，默认前 30 条，不翻页）。

### 2.3 不做（明确排除）

- 不做音乐播放器（不含播放/暂停/进度）；
- 不做评论发布、点赞、回复；
- 不做完整评论分页；
- Windows 允许引入 Pillow（仅用于图片解码）；Android 仍不引入第三方库；
- 不改动下载、ID3、歌词的核心逻辑。

### 2.4 平台基线

- Windows：**64 位**，最低 Windows 7 SP1；Python 3.8.10 + Pillow 8.4.0 + PyInstaller 5.13.2；**不再支持 Windows XP 与 32 位系统**。
- Android：minSdk 21，尽力支持；某项能力在旧机型上不可行（如拖动分隔条、SAF 选图）时，直接降级或舍弃该能力，不阻塞主流程。

### 2.5 本次同时调整

- **取消激活码门禁**，下载即用；QQ 群信息移到「设置 → 加入 QQ 群」。
- 首次启动弹出「安装完成」欢迎弹窗（只弹一次）。
- 界面轻量现代化：Windows 增加品牌标题栏、按钮内边距与更扁平样式；Android 使用圆角按钮与圆角侧边面板。

## 3. 配置模型

两端使用**同一组逻辑字段名**，存储形式按平台原生方式。

### 3.1 字段

| 字段 | 类型 | 取值 | 默认 |
|---|---|---|---|
| `theme` | string | `system` / `light` / `dark` | `system` |
| `accent` | string | `red` / `blue` / `green` / `purple` / `orange` | `red` |
| `font_scale` | string | `small` / `medium` / `large` | `medium` |
| `panel_log` | bool | 日志区显示 | `true` |
| `panel_preview` | bool | 封面预览面板显示 | `true` |
| `panel_comments` | bool | 评论面板显示（第二期生效） | `true` |
| `layout` | string | `side` / `stack` | `side` |
| `wallpaper_light_type` | string | `preset` / `image` | `preset` |
| `wallpaper_light_value` | string | 预设 id 或应用目录内文件名 | `preset-white` |
| `wallpaper_dark_type` | string | `preset` / `image` | `preset` |
| `wallpaper_dark_value` | string | 预设 id 或应用目录内文件名 | `preset-charcoal` |

### 3.2 存储位置

- Windows：`.netease_downloader.json` 内的 `appearance` 对象（通过 `nd.load_config()` / `nd.save_config()` 读写；现有 `save_settings()` 先 `load` 再改字段，不会丢弃未知键）。
- Android：`SharedPreferences("settings")`，以上字段名直接作为 key。

### 3.3 容错

- 缺字段 / 类型错误 / 非法枚举值 → 使用默认值；
- 配置文件整体损坏时沿用现有逻辑（`nd.load_config()` 已有兜底），外观全部走默认。

## 4. 主题系统

### 4.1 三档解析

- `light` / `dark`：直接使用。
- `system`：解析为当前系统深浅。
  - Windows：读注册表 `HKCU\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize` 的 `AppsUseLightTheme`；读取失败或不存在（XP / 7）→ `light`。解析时机：启动时、打开界面设置时、主窗口重新获得焦点时（`FocusIn`）。不做定时轮询。
  - Android：`getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK`。manifest 未拦截 `uiMode`，系统切换深浅时 Activity 重建并重新解析。

### 4.2 调色板

每个主题（light / dark）提供一组语义色：

| 语义 | 用途 |
|---|---|
| `window_bg` | 窗口/根背景 |
| `panel_bg` | 列表面板、预览面板底色 |
| `panel_alt` | 交替行、日志区底色 |
| `text` | 主文字 |
| `text_muted` | 次要文字、提示 |
| `border` | 分隔线、边框 |
| `accent` | 强调色（来自 `accent` 配置） |
| `accent_text` | 强调色上的文字 |
| `selection_bg` | 选中行背景 |

`accent` 只替换 `accent` / `accent_text` / `selection_bg`，其余由主题决定。

### 4.3 Windows 实现

- 新增 `appearance.py`：
  - `resolve_theme(cfg)` → `"light"` / `"dark"`；
  - `palette(theme, accent)` → 语义色字典；
  - `font(scale, role)` → `(family, size, weight)`，基准 9/10/12pt，XP 无「微软雅黑」时回落「宋体」；
  - `ThemeManager`：登记控件 → `apply()` 统一上色。
- ttk 基础主题固定为 `clam`（XP～Win11 颜色可控），统一配置 `Treeview / Button / Entry / Progressbar / Scrollbar / Checkbutton / LabelFrame`。
- 非 ttk 控件单独处理：日志 `tk.Text`、`tk.Menu`、`tk.Toplevel` 对话框、`Canvas` 背景。
- 主题切换：重新计算调色板 → `ThemeManager.apply()` 遍历登记控件即时刷新，不重启；同步刷新壁纸。
- 字号变化需同步设置 `ttk.Style().configure("Treeview", rowheight=...)`。

### 4.4 Android 实现

- 新增 `Appearance.java`：
  - `resolveTheme(Context)`、`isSystemNight(Context)`、`palette(Context, theme, accent)`、`fontSp(scale)`；
  - `apply(Activity, View root)`：按 id 给主界面控件设置背景色、文字色、字号、按钮 tint、进度条 tint。
- 新增 `res/values/colors.xml` 与 `res/values-night/colors.xml`。
- 新增两套 style：`Theme.App`（浅）与 `Theme.App.Dark`（深），分别按 SDK 版本继承 `android:Theme.Material` / `Theme.Holo`。
- `MainActivity.onCreate()` 在 `setContentView` 之前 `setTheme(...)`，保证 Dialog、Spinner 下拉层、系统控件跟随主题。
- 手动 `light` / `dark` 时不受系统影响；`system` 由 `uiMode` 决定。

## 5. 壁纸

### 5.1 来源

- 深浅各一套，独立配置。
- 内置预设：
  - 浅色：`preset-white`（纯白）、`preset-cream`（米白）、`preset-mist`（浅灰蓝）、`preset-dawn`（晨雾渐变）。
  - 深色：`preset-charcoal`（炭黑）、`preset-slate`（深蓝灰）、`preset-midnight`（午夜渐变）、`preset-aurora`（极光渐变）。
- 本地图片：选择后复制进应用目录，只记相对文件名：
  - Windows：`<app_dir>/appearance/wall_light.<ext>`、`wall_dark.<ext>`；
  - Android：`filesDir/appearance/wall_light.<ext>`、`wall_dark.<ext>`。
- 切换壁纸时删除旧的同名文件，避免堆积。

### 5.2 显示

- 全窗口铺满 + 半透明遮罩；内容面板叠在上面，保证文字可读。
- Windows：
  - 根 `Canvas` 承载壁纸图片，上叠约 50% 抖动（stipple）矩形模拟半透明遮罩；
  - 内容面板使用主题底色，文字不直接压在壁纸上；
  - 窗口缩放做 150ms 防抖后重新缩放绘制；
  - tkinter 无真实 alpha 控件，观感为「磨砂半透明」，不做像素级透明声明。
- Android：
  - 根布局最底层 `ImageView`（`centerCrop`）铺壁纸，上叠半透明纯色 `View` 作遮罩，真实 alpha；
  - 内容控件正常叠加。

### 5.3 解码与缓存

- Windows：
  - 用 Pillow 打开 JPEG / PNG / GIF / BMP，`ImageTk.PhotoImage` 交给 Tk 显示；
  - 后台线程解码并缩放到目标尺寸，按「主题 + 窗口尺寸 + 文件」缓存；
  - 渐进式 JPEG、EXIF 旋转由 Pillow 原生处理。
- Android：`BitmapFactory` + `inSampleSize` 降采样到屏幕尺寸，避免 OOM。

## 6. 封面预览（第一期）

- 位置：`layout=side` 时主界面右侧面板；`layout=stack` 时底部面板。
- 触发：单击/选中歌曲行。
- 数据来源：
  1. 若歌曲对象已有 `coverUrl`（Android `Song.coverUrl` / Windows 列表项 `cover`）直接用；
  2. 否则调 `v3/song/detail` 取 `al.picUrl`；
  3. 统一追加 `?param=300y300` 控制体积。
- 展示内容：封面图 + 歌名 / 歌手 / 专辑 + （第二期）热门评论区。
- 占位：无封面、加载失败、解码失败 → 显示占位色块 + 音符字符，不弹错误框。
- 缓存：
  - 内存 LRU（Windows `dict` 上限 20 首；Android `LruCache`）；
  - 磁盘缓存原始图片字节：Windows `<app_dir>/cache/cover/<id>`；Android `cacheDir/cover/<id>`。
- 面板结构：**一个侧边面板**，上半部分是「封面预览区」，下半部分是「热门评论区」（第二期）。
  - `panel_preview=false` 只隐藏封面预览区；
  - `panel_comments=false` 只隐藏评论区；
  - 两者都为 `false` 时整块侧边面板隐藏，列表自动扩展。

## 7. 热门评论（第二期）

- 接口：`/weapi/v1/resource/comments/R_SO_4_{song_id}`。
- 参数：`rid=song_id`、`limit=30`、`offset=0`、`total=true`、`csrf_token=""`。
- 取数：`hotComments` 优先；为空时用 `comments`；两者都空 → 「暂无评论」。
- 展示：
  - Windows：评论面板内可滚动 `Text`，格式 `昵称 · 点赞数` 换行 `内容`，条目间空行；
  - Android：预览面板内 `ListView`（或全屏 Dialog）。
- 只读、免登录；失败只提示「评论加载失败」，不影响封面与下载。
- 面板可通过 `panel_comments=false` 隐藏。

## 8. 界面自定义

### 8.1 强调色

- 5 套预设：红 `#C20C0C` / 蓝 / 绿 / 紫 / 橙。
- 作用面：主按钮、选中行/高亮、进度条、链接、Dialog 强调按钮。
- Windows：`ttk.Style.map` 的 `background` / `foreground`；Android：`backgroundTint` / `progressTint` / 选中项背景。

### 8.2 字体大小

- 三档：small / medium / large。
- Windows：基准 9 / 10 / 12pt，同步 `Treeview` 行高与日志字号；
- Android：13 / 15 / 17sp，列表项、标签、日志同步。

### 8.3 模块显示/隐藏

- `panel_log`、`panel_preview`、`panel_comments` 三个开关。
- Windows：`pack` / `pack_forget` 动态显隐；
- Android：`View.VISIBLE` / `View.GONE`。

### 8.4 布局 / 分栏

- `side`：左列表 + 右侧预览/评论面板（初始约 300px），**分隔条可拖动**。
  - Windows：`ttk.PanedWindow`（水平），天然可拖动；
  - Android：`LinearLayout` weight + 细拖动条（`OnTouchListener` 调整 weight），不引第三方库。
- `stack`：列表在上、预览/评论在下。
- 布局切换即时生效，不重启。

### 8.5 设置入口

- Windows：`设置` 菜单新增「界面…」，弹出对话框集中配置：主题（三选一）、强调色、字号、布局、三个模块开关、浅色壁纸、深色壁纸。
- Android：`设置` 列表新增「界面」，二级 Dialog 完成同样配置。

## 9. 平台实现改动清单

### 9.1 Windows

新增：

- `appearance.py`：主题解析、调色板、字体、`ThemeManager`。
- `wallpaper.py`：预设/本地壁纸加载、缩放、遮罩合成、缓存。
- `cover.py`：封面获取、磁盘缓存、Pillow 解码、内存 LRU。

修改：

- `netease_gui.py`：
  - 主界面改为「顶部工具栏 + 列表 + 可开关的右侧面板 + 日志」；
  - 接入 `ThemeManager`，启动时解析主题；
  - 新增界面设置对话框；
  - 列表选中事件 → 拉封面（第一期）/ 评论（第二期）；
  - `save_settings()` 持久化 `appearance`。
- `netease_downloader.py`：
  - 搜索/歌手/歌单结果补充 `cover` 字段（`al.picUrl` / `album.picUrl`），取不到则为空；
  - 新增 `get_hot_comments(song_id, limit=30)`（第二期）。
- `requirements.txt`：新增 `Pillow==8.4.0`（Python 3.8 / Win7 SP1 兼容性最稳）。
- `.github/workflows/build.yml`：
  - 改用 **Python 3.8.10 64 位 + PyInstaller 5.13.2**，移除 32 位 / msvcr100 / XP 相关步骤与 XP zip；
  - GUI 打包依赖 PyInstaller 的 Pillow 自动 hook，无需额外 `--add-data`；
  - 自测步骤增加 `import appearance, wallpaper, cover`。

### 9.2 Android

新增：

- `Appearance.java`：主题解析、调色板、字号、控件上色。
- `CoverLoader.java`：封面下载、`LruCache`、磁盘缓存、`BitmapFactory` 降采样。
- `res/values/colors.xml`、`res/values-night/colors.xml`。

修改：

- `activity_main.xml`：根布局改为「壁纸 `ImageView` + 遮罩 `View` + 内容层」；内容层支持 side / stack 两种排布与可拖动分隔条；新增预览/评论面板。
- `styles.xml` / `values-v21/styles.xml`：新增 `Theme.App` 与 `Theme.App.Dark`。
- `MainActivity.java`：
  - `onCreate` 先 `setTheme` 再 `setContentView`；
  - 接入 `Appearance.apply`；
  - 列表选中 → `CoverLoader` 加载封面；
  - 设置 Dialog 新增「界面」二级配置；
  - 壁纸选择用 `ACTION_OPEN_DOCUMENT`（SAF，无需存储权限），复制到 `filesDir/appearance/`；
  - 布局切换、模块开关即时生效。
- `NeteaseApi.java`：新增 `getHotComments(long songId, int limit)`（第二期）。
- `Song.java`：无需改（已有 `coverUrl`）。
- `strings.xml`：新增界面设置相关文案。

## 10. 兼容与硬约束

- Windows 构建基线：**64 位 Python 3.8.10**，最低 Windows 7 SP1；不再保留 Python 3.4 / 32 位 / XP 兼容分支。
- 图片处理统一交给 Pillow 8.4.0，不做手写解码器。
- PyInstaller 5.13.2 打包：`--name` 仍用 ASCII，打包后重命名为「小云下载.exe」（沿用现有做法）。
- Android：不引入第三方库；`minSdk 21`、Java 8 语法；图片选择走 SAF，不申请存储权限；能力不可行时降级或舍弃。
- 新增模块不得改变现有下载 / 歌词 / ID3 行为。

## 11. 错误处理

| 场景 | 处理 |
|---|---|
| 配置缺失 / 非法值 | 回退默认值，不报错 |
| 壁纸文件丢失 | 回退内置纯色，并在设置里提示 |
| 壁纸图片无法解码 | 回退内置纯色，提示「该图片无法解析，请换一张」 |
| 封面下载 / 解码失败 | 显示占位图，不弹窗 |
| 评论接口失败 | 面板显示「评论加载失败」，不影响下载 |
| 快速切换选中歌曲 | 用 `song_id` 校验，丢弃过期异步结果 |
| 图片过大（Android） | `inSampleSize` 降采样，避免 OOM |

## 12. 测试与验收

### 12.1 Windows

- `python -m py_compile` 全部 `.py`；
- `python -m unittest`（现有 `test_windows_login.py`）；
- 用 Pillow 生成一张小图，验证 `wallpaper` / `cover` 的缩放与缓存函数；损坏图片返回明确异常；
- CI 现有「GUI 启动冒烟」保持通过；
- 手动冒烟：切三档主题、切强调色/字号、开关模块、切布局、换浅/深壁纸、选中歌曲看封面，均不崩溃。

### 12.2 Android

- `gradlew assembleDebug` 编译通过；
- 模拟器/真机冒烟：同 Windows 冒烟项；SAF 选图后重启仍生效；
- 系统切深色时，`theme=system` 自动跟随；`theme=light/dark` 不受影响。

### 12.3 回归

- 下载、歌词、ID3 与现有 CI 全部保持通过。

## 13. 分期与交付

- **第一期**：第 3/4/5/6/8 节 + 9.1 / 9.2 中与外观、封面相关的部分。
- **第二期**：第 7 节（热门评论）+ 对应接口与面板。
- 每期独立验收、独立提交；提交前由用户确认。
