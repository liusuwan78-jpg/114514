package com.liusuwan.netease;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class Id3WriterTest {
    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void writesVersion23FramesAndReplacesExistingTag() throws Exception {
        File mp3 = temporary.newFile("song.mp3");
        byte[] audio = new byte[]{1, 2, 3, 4, 5};
        ByteArrayOutputStream original = new ByteArrayOutputStream();
        original.write(new byte[]{'I', 'D', '3', 3, 0, 0, 0, 0, 0, 0});
        original.write(audio);
        FileOutputStream output = new FileOutputStream(mp3);
        output.write(original.toByteArray());
        output.close();

        Song song = new Song();
        song.name = "青花瓷";
        song.artists = "周杰伦";
        song.album = "我很忙";
        byte[] cover = new byte[]{(byte) 0x89, 'P', 'N', 'G', 9, 8, 7};
        Id3Writer.writeTags(mp3, song, cover);

        byte[] tagged = java.nio.file.Files.readAllBytes(mp3.toPath());
        assertArrayEquals(new byte[]{'I', 'D', '3', 3, 0, 0}, Arrays.copyOf(tagged, 6));
        int tagSize = ((tagged[6] & 0x7f) << 21) | ((tagged[7] & 0x7f) << 14)
                | ((tagged[8] & 0x7f) << 7) | (tagged[9] & 0x7f);
        assertTrue(tagSize > 64);
        assertArrayEquals(audio, Arrays.copyOfRange(tagged, 10 + tagSize, tagged.length));
        assertUtf16Payload(frame(tagged, "TIT2"), "青花瓷");
        assertUtf16Payload(frame(tagged, "TPE1"), "周杰伦");
        assertUtf16Payload(frame(tagged, "TALB"), "我很忙");

        byte[] apic = frame(tagged, "APIC");
        ByteArrayOutputStream expectedPrefix = new ByteArrayOutputStream();
        expectedPrefix.write(1);
        expectedPrefix.write("image/png".getBytes("US-ASCII"));
        expectedPrefix.write(new byte[]{0, 3, (byte) 0xff, (byte) 0xfe, 0, 0});
        byte[] prefix = expectedPrefix.toByteArray();
        assertArrayEquals(prefix, Arrays.copyOf(apic, prefix.length));
        assertArrayEquals(cover, Arrays.copyOfRange(apic, prefix.length, apic.length));
    }

    @Test
    public void skipsOversizedCoverAndStripsFooter() throws Exception {
        Song song = new Song();
        song.name = "Test";
        File mp3 = temporary.newFile("large.mp3");
        ByteArrayOutputStream original = new ByteArrayOutputStream();
        original.write(new byte[]{'I', 'D', '3', 3, 0, 0x10, 0, 0, 0, 0});
        original.write(new byte[10]);
        original.write(new byte[]{42});
        FileOutputStream output = new FileOutputStream(mp3);
        output.write(original.toByteArray());
        output.close();
        Id3Writer.writeTags(mp3, song, new byte[2 * 1024 * 1024 + 1]);
        byte[] tagged = java.nio.file.Files.readAllBytes(mp3.toPath());
        assertNull(frame(tagged, "APIC"));
        assertEquals(42, tagged[tagged.length - 1]);
    }

    @Test
    public void writesTagsThroughDownloadStorageStreams() throws Exception {
        FileDownloadStorage storage = new FileDownloadStorage(temporary.newFolder("storage"));
        storage.prepare();
        DownloadStorage.StoredFile mp3 = storage.create("stored.mp3", "audio/mpeg");
        byte[] audio = new byte[]{5, 4, 3, 2, 1};
        OutputStream output = mp3.openOutput();
        output.write(audio);
        output.close();

        Song song = new Song();
        song.name = "统一存储";
        Id3Writer.writeTags(mp3, song, null);

        InputStream input = mp3.openInput();
        ByteArrayOutputStream taggedOutput = new ByteArrayOutputStream();
        byte[] buffer = new byte[32];
        int count;
        while ((count = input.read(buffer)) != -1) {
            taggedOutput.write(buffer, 0, count);
        }
        input.close();
        byte[] tagged = taggedOutput.toByteArray();
        assertArrayEquals(new byte[]{'I', 'D', '3'}, Arrays.copyOf(tagged, 3));
        assertUtf16Payload(frame(tagged, "TIT2"), "统一存储");
        assertArrayEquals(audio, Arrays.copyOfRange(tagged, tagged.length - audio.length,
                tagged.length));
    }

    private static void assertUtf16Payload(byte[] frame, String text) throws Exception {
        byte[] expected = text.getBytes("UTF-16LE");
        assertEquals(1, frame[0]);
        assertEquals((byte) 0xff, frame[1]);
        assertEquals((byte) 0xfe, frame[2]);
        assertArrayEquals(expected, Arrays.copyOfRange(frame, 3, frame.length));
    }

    private static byte[] frame(byte[] tag, String id) {
        int tagSize = ((tag[6] & 0x7f) << 21) | ((tag[7] & 0x7f) << 14)
                | ((tag[8] & 0x7f) << 7) | (tag[9] & 0x7f);
        int position = 10;
        int end = 10 + tagSize;
        while (position + 10 <= end) {
            String current = new String(tag, position, 4);
            int size = ((tag[position + 4] & 0xff) << 24)
                    | ((tag[position + 5] & 0xff) << 16)
                    | ((tag[position + 6] & 0xff) << 8)
                    | (tag[position + 7] & 0xff);
            if (size <= 0 || position + 10 + size > end) {
                return null;
            }
            if (current.equals(id)) {
                return Arrays.copyOfRange(tag, position + 10, position + 10 + size);
            }
            position += 10 + size;
        }
        return null;
    }
}
