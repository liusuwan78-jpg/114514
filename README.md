# 小云下载

本项目包含命令行版、Windows 图形版和安卓版，统一品牌为「小云下载」。
Windows 图形版与安卓版首次启动需输入激活码（可加入 QQ 群 1002946359 获取）。

命令行版：一个命令行网易云音乐下载工具，**纯 Python 实现，不依赖 ffmpeg**。直接下载网易云原生 MP3（最高 320kbps），并手工写入封面与元数据。

## 特点

- 单曲 / 搜索 / 歌手 / 歌单 / 榜单 / 每日推荐
- **64 位 Windows 版**：最低 Windows 7 SP1，XP / 32 位系统不再支持
- 图形版支持深浅主题、壁纸、封面预览、热门评论与界面自定义
- 无需 ffmpeg：直接下原生 MP3，exe 体积小、启动快
- 内置 ID3v2.3 写入器，封面、标题、歌手、专辑、年份
- U 盘便携：配置与下载目录跟随 exe

## 直接使用（推荐）

去 [Releases](https://github.com/liusuwan78-jpg/114514/releases) 下载对应压缩包：

- `xiaoyun-download-win10-11.zip`：完整版（含 WebView2 登录助手）
- `xiaoyun-download-win64.zip`：单文件版（手动填写 Cookie）
- `netease_downloader.exe`：命令行版

## 从源码运行

需要 Python 3.8+（推荐 64 位）：

```bash
pip install -r requirements.txt
python netease_downloader.py            # 交互菜单
python netease_gui.py                   # 图形界面
python netease_downloader.py 259138     # 单曲
python netease_downloader.py --search 青花瓷
python netease_downloader.py --artist 周杰伦
python netease_downloader.py --playlist 3778678
python netease_downloader.py --toplist
python netease_downloader.py --daily --cookie "MUSIC_U=xxx"
```

## 参数

| 参数 | 说明 |
|------|------|
| `song_id` | 歌曲 ID |
| `-o, --output` | 输出目录（默认 exe 同目录的"音乐"文件夹） |
| `-q, --quality` | 音质：standard(128k) / higher(192k) / exhigh(320k) |
| `--cookie` | 登录 Cookie（MUSIC_U=xxx） |
| `--search` | 搜索关键词 |
| `--artist` | 歌手名 |
| `--playlist` | 歌单 ID 或链接 |
| `--toplist` | 官方榜单 |
| `--daily` | 每日推荐（需登录） |
| `--limit` | 搜索/歌手结果数量 |
| `--version` | 显示版本 |

## 图形版界面

- 主题：跟随系统 / 浅色 / 深色
- 壁纸：深浅各一套，内置纯色/渐变或本地图片
- 界面自定义：强调色、字号、模块显示/隐藏、左右分栏或上下排列
- 选中歌曲即可预览封面，并读取网易云热门评论
- 设置入口：菜单「设置 → 界面设置…」或「设置 → 主题」

## 登录

VIP / 灰色歌曲需要登录。完整版可在应用内登录；单文件版可手动填写 Cookie：在网易云网页版登录后，从浏览器 Cookie 复制 `MUSIC_U` 的值，或在交互菜单的"设置"里填入。

## 打包（自动）

推送到 `main` 会触发 GitHub Actions：安装 Python 3.8.10（64 位）、PyInstaller 5.13.2 打包，并把 exe 与压缩包发布到 Release。

## 说明

- Windows 版最低 Windows 7 SP1，仅提供 64 位构建。
- exe 同目录会生成 `.netease_downloader.json`（配置）、`appearance/`（壁纸）与 `cache/cover/`（封面缓存）。
- 杀毒软件可能对 PyInstaller 打包程序误报，添加信任即可。

## 免责声明

本工具仅供学习交流，请尊重版权，下载的音乐请勿用于商业用途。
