# 小云下载 — 图标 / 应用名 / 激活码 设计规格

- 日期：2026-12-06
- 分支基线：`origin/main`（GUI 与安卓源码所在分支）
- 状态：待用户审阅

## 1. 背景与目标

用户要求对"网易云音乐下载器"做三项改造：

1. 用指定图片作为软件桌面图标。
2. 安装/解压后的应用名称显示为 **「小云下载」**。
3. 加入**激活码**门槛：必须输入正确激活码才能使用；有效码为固定数字 **`1002946359`**；界面提示可加入 **QQ 群 `1002946359`**。

改造范围：**Windows 桌面 GUI 版**（`netease_gui.py`）+ **安卓版**（`android/`），两者都在 `main` 分支。

## 2. 现状（基线确认）

### Windows 桌面版（main）
- 源码：`netease_gui.py`（tkinter），复用 `netease_downloader.py` 的下载逻辑。
- 窗口标题：`网易云音乐下载器 v4.1.0 图形版`（`APP_TITLE`）。
- 打包：`.github/workflows/build.yml` 中 PyInstaller `--onefile --windowed --name netease_gui`，**无 `--icon`**，exe 为默认 Python 图标。
- 发布物：绿色 zip `netease_gui-win10-11.zip`（含 exe + WebView2 登录助手），**无安装程序、无桌面快捷方式**。
- 配置持久化：`netease_downloader.py` 中 `app_dir()`（exe 同目录）、`CONFIG_FILE = .netease_downloader.json`、`load_config()` / `save_config(cfg)`。
- 菜单：`功能 / 设置 / 帮助` 三个级联菜单，`设置` 下有下载目录、登录、Cookie、音质；`帮助` 下有"关于"。

### 安卓版（main）
- 包名：`com.liusuwan.netease`，`versionName 1.2.0` / `versionCode 3`。
- `res/values/strings.xml`：`app_name = "网易云音乐下载器"`。
- `AndroidManifest.xml`：`<application android:label="@string/app_name">`，**无 `android:icon` / `android:roundIcon`**，当前使用系统默认图标；`res/` 下无任何 `mipmap` 图标资源。
- 主 Activity：`MainActivity`（启动器），`LoginActivity`（登录页，非启动器）。
- 构建：`.github/workflows/android-build.yml`，Gradle。

## 3. 范围

### 3.1 范围内
- 生成并接入图标资源（Windows `.ico` + 安卓 `mipmap`）。
- Windows：窗口标题、exe 文件名/文件描述 →「小云下载」。
- 安卓：桌面启动器名称 →「小云下载」。
- 两端：启动激活码校验（固定码 `1002946359`），一次激活本地持久化，提供"重置激活"入口，激活界面提示 QQ 群 `1002946359`。
- 更新构建配置（PyInstaller `--icon` / `--name`、安卓 manifest 图标、版本号）。

### 3.2 范围外
- 不做 Windows 安装包 / 桌面快捷方式（用户选择只改 exe 图标+名称）。
- 不改命令行版 `netease_music_downloader.py`（当前 `trae/agent-KQEVn8` 分支）。
- 不改下载核心逻辑、登录逻辑。
- 不做激活码加密/混淆/联网校验（码为固定公开值，等同 QQ 群号）。

## 4. 图标资产

### 4.1 源图
- 用户在对话中提供的图标：**白色圆角方形底 + 深灰色向下下载箭头（含底部横线）+ 右下角红色圆形音符徽章**。
- 该内联图未自动落盘到工作区。实施时用 **Pillow 按图精确复刻**一张 1024×1024 高分辨率源图，保存为 `assets/icon_source.png`；复刻后先生成预览给用户确认还原度。若用户随后提供原图文件，则以原图为准替换。
- 若复刻，配色取近似值：背景白 `#FFFFFF`（圆角半径约 22%）、箭头深灰 `#424242`、徽章红 `#E53935`、音符白 `#FFFFFF`。最终以预览确认为准。

### 4.2 Windows
- 由源图生成多尺寸 `app.ico`（16/32/48/256 px，含 alpha），放仓库根 `assets/app.ico`。
- PyInstaller 打包加 `--icon assets/app.ico`。
- 同时设置 exe 文件版本信息（FileDescription / ProductName =「小云下载」），使资源管理器中悬停/属性显示正确名称。

### 4.3 安卓
- 由源图生成 `ic_launcher.png` 与 `ic_launcher_round.png`，放入：
  - `android/app/src/main/res/mipmap-mdpi/`（48）
  - `mipmap-hdpi/`（72）
  - `mipmap-xhdpi/`（96）
  - `mipmap-xxhdpi/`（144）
  - `mipmap-xxxhdpi/`（192）
- `AndroidManifest.xml` 的 `<application>` 增加 `android:icon="@mipmap/ic_launcher"` 与 `android:roundIcon="@mipmap/ic_launcher_round"`。

## 5. 应用名变更

| 平台 | 位置 | 现值 | 改后 |
|---|---|---|---|
| Windows | 窗口标题 `APP_TITLE` | `网易云音乐下载器 v4.1.0 图形版` | `小云下载` |
| Windows | exe 文件名（PyInstaller `--name`） | `netease_gui` | `小云下载` |
| Windows | exe 文件描述（版本信息） | 无 | `小云下载` |
| Windows | "关于"对话框 | 含旧名 | 文案改为「小云下载 v4.1.0」，保留版本号 |
| 安卓 | `strings.xml` `app_name` | `网易云音乐下载器` | `小云下载` |
| 安卓 | manifest `android:label` | `@string/app_name` | 不变（已引用） |

> 桌面名称不显示版本号，版本号仅在"关于"中保留。

## 6. 激活码功能（两端一致）

### 6.1 常量
- 有效激活码：`"1002946359"`（字符串比较，去空格后比较）。
- QQ 群提示文案：`"激活码可加入 QQ 群 1002946359 获取"`。

### 6.2 启动流程
```
启动
  └─ 读取本地激活状态
       ├─ 已激活 → 直接进入主界面
       └─ 未激活 → 弹出激活框（模态，阻塞主界面）
            ├─ 输入框（数字）
            ├─ 提示文字「激活码可加入 QQ 群 1002946359 获取」
            ├─ [确定] → 校验
            │     ├─ 等于 1002946359 → 提示成功，写入本地，进入主界面
            │     └─ 否则 → 提示「激活码不正确，请加入 QQ 群 1002946359 获取」，留在激活框
            └─ [取消] → 退出程序（不激活不可用）
```

### 6.3 持久化
- **Windows**：复用现有配置文件 `.netease_downloader.json`，新增布尔字段 `activated`（`true`/`false`）。读写走已有 `load_config()` / `save_config()`。未配置或字段缺失视为未激活。
- **安卓**：复用 `MainActivity` 现有的 `getSharedPreferences("settings", MODE_PRIVATE)`，新增布尔 key `activated`，默认 `false`。

### 6.4 重置激活
- 两端主界面菜单/设置中加一项 **「重置激活」**：
  - 点击后确认对话框 → 清除本地 `activated` 标记 → 提示"已重置，下次启动需重新激活"。
  - 不立即退出；下次启动时重新触发激活框。（实现可选：重置后立即关闭主界面并重新走启动流程，或仅清除标记等下次启动。取后者，更简单。）
- Windows：菜单项加入现有「设置」菜单。
- 安卓：`MainActivity` 无选项菜单，设置入口是界面按钮弹出的 `AlertDialog` 列表（`showSettings`，items 含登录/音质/Cookie/下载位置/关于）。在该列表中新增一项「重置激活」，点击后确认并清除 `settings` 中的 `activated`。

### 6.5 错误与边界
- 输入去空白后比较，避免空格误判。
- 配置文件损坏/读失败 → 视为未激活（不崩溃）。
- 安卓：激活校验在 `MainActivity.onCreate` 最早期、加载主布局之前；未激活时不初始化下载相关状态。
- 激活框必须模态，未通过前用户无法操作主界面。

## 7. 构建配置变更

### 7.1 Windows（`.github/workflows/build.yml`）
- GUI 打包步骤：`--name "小云下载"`、追加 `--icon assets/app.ico`、追加 `--version-file assets/version_info.txt`（生成版本信息文件，设 FileDescription/ProductName=小云下载）。
- 产物名相应变为 `dist/小云下载.exe`；后续 `Copy-Item` 到 modern 目录、zip 步骤里的文件名同步更新。
- `assets/` 目录纳入仓库（`app.ico`、`icon_source.png`、`version_info.txt`）。

### 7.2 安卓（`android/`）
- `app/build.gradle`：`versionCode` 4、`versionName "1.3.0"`（加激活功能算一次小版本）。
- `AndroidManifest.xml`：加 `android:icon` / `android:roundIcon`。
- 新增 `res/mipmap-*/` 图标资源。

## 8. 分支与提交策略
- 从 `origin/main` 拉新分支（如 `feat/xiaoyun-icon-activation`）实施，不直接改 `main`。
- 当前 `trae/agent-KQEVn8` 分支（CLI 版）不动。
- 是否提交 / 推送 / 触发构建：实施完成后征求用户同意，不擅自推送。

## 9. 验收标准
1. Windows：exe 文件图标为用户提供的图标；窗口标题为「小云下载」；资源管理器属性显示「小云下载」。
2. Windows：首次启动（配置无 `activated`）弹出激活框；输入 `1002946359` 成功进入；输错提示 QQ 群并留在框内；取消则退出。
3. Windows：激活成功后重启，不再弹框；点「设置 → 重置激活」后重启再次弹框。
4. 安卓：桌面图标为用户提供的图标；桌面名称为「小云下载」。
5. 安卓：首次启动弹激活框，行为同 Windows 第 2、3 条（重置入口在选项菜单）。
6. 激活码、QQ 群号在所有提示中均为 `1002946359`，无错别字。
7. 不破坏现有下载/登录功能；现有配置字段不丢失。

## 10. 待确认 / 风险
- **图标源图**：内联图未落盘，采用 Pillow 复刻；需用户确认复刻预览。若用户提供原图则替换。
- **Windows 绿色版无安装程序**：桌面不会自动生成快捷方式，"桌面图标"体现为 exe 自身图标 + 窗口标题栏图标 + 名称。已与用户确认（用户选择"改 exe 图标 + 名称"）。
- **版本号**：安卓 1.2.0 → 1.3.0、Windows 保留 4.1.0（仅改显示名），如用户要求可调整。
- 本环境为 Linux，无法实际运行 Windows exe 或安卓模拟器做端到端验证；将通过代码审查 + 本地可执行的静态检查（Python 语法编译、Gradle 配置 lint）保证，并在 CI 配置层面确保产物正确。

## 11. 实施顺序（草案，待 writing-plans 细化）
1. 切换到 main 新分支。
2. 复刻图标 → 生成预览请用户确认。
3. 生成 `app.ico` + 安卓 mipmap + `version_info.txt`。
4. 改 Windows：标题/名称/激活框/重置菜单/构建配置。
5. 改安卓：app_name/manifest 图标/激活 Dialog/重置菜单/版本号。
6. 静态检查（py_compile、gradle 配置）。
7. 汇总变更，请用户审阅；按需提交/推送/触发 CI 构建。
