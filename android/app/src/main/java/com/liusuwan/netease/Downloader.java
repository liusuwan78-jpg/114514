package com.liusuwan.netease;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;

public class Downloader {
    public interface Listener {
        void onLog(String message);
        void onProgress(int current, int total, String songName);
        void onComplete(int succeeded, int total, String outputDirectory);
        void onError(String message);
    }

    private final NeteaseApi api;
    private final DownloadStorage storage;
    private final String level;
    private final boolean withLyric;
    private final Listener listener;

    public Downloader(NeteaseApi api, File outputDirectory, String level,
                      boolean withLyric, Listener listener) {
        this(api, new FileDownloadStorage(outputDirectory), level, withLyric, listener);
    }

    public Downloader(NeteaseApi api, DownloadStorage storage, String level,
                      boolean withLyric, Listener listener) {
        this.api = api;
        this.storage = storage;
        this.level = level;
        this.withLyric = withLyric;
        this.listener = listener;
    }

    public void download(List<Song> songs) {
        try {
            storage.prepare();
        } catch (Exception error) {
            String text = "下载位置不可用: " + message(error);
            listener.onLog("[错误] " + text);
            listener.onError(text);
            return;
        }
        int succeeded = 0;
        int total = songs.size();
        listener.onLog("开始下载 " + total + " 首 → " + storage.getDisplayName()
                + "（歌词: " + (withLyric ? "是" : "否") + "）");
        for (int i = 0; i < total; i++) {
            Song song = songs.get(i);
            listener.onProgress(i, total, song.name);
            try {
                if (downloadOne(song)) {
                    succeeded++;
                }
            } catch (Exception error) {
                listener.onLog("[错误] " + safeName(song) + ": " + message(error));
            }
            listener.onProgress(i + 1, total, song.name);
        }
        listener.onComplete(succeeded, total, storage.getDisplayName());
    }

    private boolean downloadOne(Song listedSong) throws Exception {
        Song song = api.getSongDetail(listedSong.id);
        if (song == null) {
            listener.onLog("[跳过] 无歌曲详情: " + safeName(listedSong));
            return false;
        }
        JSONObject info = null;
        String[] levels = "exhigh".equals(level)
                ? new String[]{"exhigh", "higher", "standard"}
                : ("higher".equals(level)
                ? new String[]{"higher", "standard"} : new String[]{"standard"});
        for (String candidate : levels) {
            try {
                JSONObject result = api.getSongUrl(song.id, candidate);
                if (result != null && result.optString("url", "").length() > 0) {
                    info = result;
                    break;
                }
            } catch (Exception error) {
                listener.onLog("[提示] 获取播放地址失败，尝试较低音质: " + message(error));
            }
        }
        if (info == null) {
            listener.onLog("[跳过] 无法获取「" + song.name + "」下载链接（VIP / 版权 / 地区限制）");
            return false;
        }

        String format = info.optString("type", "mp3").toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9]", "");
        if (format.length() == 0) {
            format = "mp3";
        }
        String filename = FileRules.buildFilename(song.name, song.artists) + "." + format;
        DownloadStorage.StoredFile destination = storage.find(filename);
        if (destination != null && destination.length() > 1024) {
            listener.onLog("已存在，跳过: " + filename);
            if (withLyric) {
                saveLyricFor(song.id, destination);
            }
            return true;
        }
        if (destination == null) {
            destination = storage.create(filename, FileRules.documentMimeType(filename));
        }

        int bitrate = info.optInt("br", 0) / 1000;
        listener.onLog("下载: " + song.name + " - " + nullToEmpty(song.artists)
                + "（" + format + (bitrate > 0 ? " " + bitrate + "kbps" : "") + "）");
        if (!downloadStream(info.optString("url"), destination)) {
            destination.delete();
            listener.onLog("[失败] " + filename);
            return false;
        }
        if ("mp3".equals(format)) {
            try {
                Id3Writer.writeTags(destination, song, downloadCover(song.coverUrl));
            } catch (Exception error) {
                listener.onLog("[提示] 写入标签失败（不影响播放）: " + message(error));
            }
        }
        if (withLyric) {
            saveLyricFor(song.id, destination);
        }
        listener.onLog("[完成] " + filename);
        return true;
    }

    private boolean downloadStream(String address, DownloadStorage.StoredFile destination) {
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection connection = null;
            OutputStream output = null;
            try {
                connection = open(address, 60000);
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    throw new IOException("HTTP " + status);
                }
                InputStream input = connection.getInputStream();
                output = destination.openOutput();
                byte[] buffer = new byte[65536];
                long received = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                    received += count;
                }
                input.close();
                output.close();
                output = null;
                if (received > 1024) {
                    return true;
                }
                throw new IOException("文件内容为空或过小");
            } catch (Exception error) {
                if (attempt == 2) {
                    listener.onLog("[提示] 下载失败: " + message(error));
                }
            } finally {
                if (output != null) {
                    try {
                        output.close();
                    } catch (IOException ignored) {
                    }
                }
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        return false;
    }

    private void saveLyricFor(long songId, DownloadStorage.StoredFile audioFile) {
        try {
            String lyricName = FileRules.lyricPath(audioFile.getName());
            DownloadStorage.StoredFile lyricFile = storage.find(lyricName);
            if (lyricFile != null && lyricFile.length() > 10) {
                return;
            }
            String lyric = api.getLyric(songId);
            if (lyric == null || lyric.trim().length() == 0) {
                listener.onLog("无可用歌词: " + audioFile.getName());
                return;
            }
            if (lyricFile == null) {
                lyricFile = storage.create(lyricName, FileRules.documentMimeType(lyricName));
            }
            OutputStream out = lyricFile.openOutput();
            try {
                out.write(new byte[]{(byte) 0xef, (byte) 0xbb, (byte) 0xbf});
                out.write(lyric.replace("\r\n", "\n").getBytes("UTF-8"));
            } finally {
                out.close();
            }
            listener.onLog("歌词: " + lyricFile.getName());
        } catch (Exception error) {
            listener.onLog("[提示] 歌词保存失败: " + message(error));
        }
    }

    private byte[] downloadCover(String address) {
        if (address == null || address.length() == 0) {
            return null;
        }
        if (!address.contains("param=")) {
            address += (address.contains("?") ? "&" : "?") + "param=500y500";
        }
        HttpURLConnection connection = null;
        try {
            connection = open(address, 20000);
            if (connection.getResponseCode() != 200) {
                return null;
            }
            InputStream input = connection.getInputStream();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int count;
            int limit = 2 * 1024 * 1024;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > limit) {
                    input.close();
                    return null;
                }
                output.write(buffer, 0, count);
            }
            input.close();
            return output.size() == 0 ? null : output.toByteArray();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static HttpURLConnection open(String address, int readTimeout) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(readTimeout);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
        connection.setRequestProperty("Referer", "https://music.163.com/");
        return connection;
    }

    private static String safeName(Song song) {
        return song == null || song.name == null ? "未知歌曲" : song.name;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String message(Exception error) {
        String text = error.getMessage();
        return text == null || text.length() == 0 ? error.getClass().getSimpleName() : text;
    }
}
