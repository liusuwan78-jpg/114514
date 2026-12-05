package com.liusuwan.netease;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DownloaderStorageTest {
    @Test
    public void reportsStorageFailureWithoutFallingBack() {
        final List<String> errors = new ArrayList<String>();
        final List<String> logs = new ArrayList<String>();
        final boolean[] completed = {false};
        DownloadStorage brokenStorage = new DownloadStorage() {
            @Override
            public void prepare() throws IOException {
                throw new IOException("下载位置授权已失效或目录已被删除");
            }

            @Override
            public String getDisplayName() {
                return "content://selected/tree";
            }

            @Override
            public StoredFile find(String name) {
                throw new AssertionError("下载失败后不应继续访问存储");
            }

            @Override
            public StoredFile create(String name, String mimeType) {
                throw new AssertionError("下载失败后不应回退创建文件");
            }
        };
        ArrayList<Song> songs = new ArrayList<Song>();
        Song song = new Song();
        song.id = 1;
        song.name = "测试歌曲";
        songs.add(song);

        Downloader downloader = new Downloader(null, brokenStorage, "exhigh", true,
                new Downloader.Listener() {
                    @Override
                    public void onLog(String message) {
                        logs.add(message);
                    }

                    @Override
                    public void onProgress(int current, int total, String songName) {
                    }

                    @Override
                    public void onComplete(int succeeded, int total, String outputDirectory) {
                        completed[0] = true;
                    }

                    @Override
                    public void onError(String message) {
                        errors.add(message);
                    }
                });
        downloader.download(songs);

        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("授权已失效"));
        assertFalse(completed[0]);
        assertEquals(1, logs.size());
        assertTrue(logs.get(0).startsWith("[错误] 下载位置不可用:"));
    }
}
