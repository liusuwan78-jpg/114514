package com.liusuwan.netease;

import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 临时试听：把歌曲下载到应用缓存，播放结束、手动停止或页面销毁时立即删除。
 */
public class PreviewPlayer {

    public interface Listener {
        void onPlaying();

        void onFinished();

        void onError(String message);
    }

    private final File cacheDir;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private File currentFile;
    private volatile int generation;
    private volatile boolean active;

    public PreviewPlayer(File cacheDir, Listener listener) {
        this.cacheDir = cacheDir;
        this.listener = listener;
    }

    public boolean isActive() {
        return active;
    }

    public void play(final String address, final String extension) {
        stop();
        final int gen = ++generation;
        active = true;
        final File target = new File(cacheDir, "preview_" + gen + "." + sanitize(extension));
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    download(address, target, gen);
                    if (gen != generation) {
                        target.delete();
                        return;
                    }
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (gen != generation) {
                                target.delete();
                                return;
                            }
                            start(target, gen);
                        }
                    });
                } catch (final Exception error) {
                    target.delete();
                    if (gen == generation) {
                        active = false;
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                listener.onError(message(error));
                            }
                        });
                    }
                }
            }
        }, "preview-download").start();
    }

    private void start(File file, final int gen) {
        try {
            currentFile = file;
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    if (gen == generation) {
                        mp.start();
                        listener.onPlaying();
                    }
                }
            });
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    if (gen == generation) {
                        stop();
                        listener.onFinished();
                    }
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    if (gen == generation) {
                        stop();
                        listener.onError("播放失败（错误码 " + what + "）");
                    }
                    return true;
                }
            });
            player.prepareAsync();
        } catch (Exception error) {
            stop();
            listener.onError(message(error));
        }
    }

    public void stop() {
        generation++;
        active = false;
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
        if (currentFile != null) {
            currentFile.delete();
            currentFile = null;
        }
    }

    public void release() {
        stop();
    }

    private void download(String address, File target, int gen) throws Exception {
        HttpURLConnection connection = null;
        InputStream input = null;
        FileOutputStream output = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android) NeteaseMusic/1.0");
            connection.setRequestProperty("Referer", "https://music.163.com/");
            input = connection.getInputStream();
            output = new FileOutputStream(target);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (gen != generation) {
                    return;
                }
                output.write(buffer, 0, read);
            }
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (Exception ignored) {
                }
            }
            if (input != null) {
                try {
                    input.close();
                } catch (Exception ignored) {
                }
            }
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String sanitize(String extension) {
        if (extension == null) {
            return "mp3";
        }
        String value = extension.toLowerCase().replaceAll("[^a-z0-9]", "");
        return value.length() == 0 ? "mp3" : value;
    }

    private static String message(Exception error) {
        String text = error.getMessage();
        return text == null || text.length() == 0
                ? error.getClass().getSimpleName() : text;
    }
}
