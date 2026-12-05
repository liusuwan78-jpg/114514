package com.liusuwan.netease;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class FileDownloadStorageTest {
    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void storesFindsAndTruncatesMusicAndLyrics() throws Exception {
        File directory = new File(temporary.getRoot(), "搜索-周杰伦");
        FileDownloadStorage storage = new FileDownloadStorage(directory);
        storage.prepare();
        assertTrue(directory.isDirectory());

        DownloadStorage.StoredFile audio = storage.create("歌曲.mp3", "audio/mpeg");
        write(audio, new byte[]{1, 2, 3, 4});
        DownloadStorage.StoredFile existing = storage.find("歌曲.mp3");
        assertEquals(4, existing.length());
        assertArrayEquals(new byte[]{1, 2, 3, 4}, readAll(existing));

        write(existing, new byte[]{9});
        assertEquals(1, storage.find("歌曲.mp3").length());
        assertArrayEquals(new byte[]{9}, readAll(existing));

        String lyricName = FileRules.lyricPath(audio.getName());
        DownloadStorage.StoredFile lyric = storage.create(
                lyricName, FileRules.documentMimeType(lyricName));
        byte[] lyricBytes = new byte[]{(byte) 0xef, (byte) 0xbb, (byte) 0xbf, '[', '0', '0', ']'};
        write(lyric, lyricBytes);
        assertArrayEquals(lyricBytes, readAll(storage.find("歌曲.lrc")));
        assertTrue(new File(directory, "歌曲.lrc").isFile());

        assertTrue(lyric.delete());
        assertNull(storage.find("歌曲.lrc"));
    }

    @Test
    public void rejectsAFileWhereTheDownloadDirectoryShouldBe() throws Exception {
        File file = temporary.newFile("not-a-directory");
        FileDownloadStorage storage = new FileDownloadStorage(file);
        try {
            storage.prepare();
            fail("A regular file must not be accepted as a download directory");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("不是文件夹"));
        }
    }

    private static void write(DownloadStorage.StoredFile file, byte[] bytes) throws IOException {
        OutputStream output = file.openOutput();
        try {
            output.write(bytes);
        } finally {
            output.close();
        }
    }

    private static byte[] readAll(DownloadStorage.StoredFile file) throws IOException {
        InputStream input = file.openInput();
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[16];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }
}
