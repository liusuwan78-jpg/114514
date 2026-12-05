package com.liusuwan.netease;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.Calendar;

public final class Id3Writer {
    private static final Charset UTF16LE = Charset.forName("UTF-16LE");
    private static final Charset ASCII = Charset.forName("US-ASCII");

    private Id3Writer() {
    }

    public static void writeTags(File mp3, Song detail, byte[] cover) throws IOException {
        byte[] original = readAll(new FileInputStream(mp3));
        OutputStream out = new FileOutputStream(mp3, false);
        try {
            writeTags(original, detail, cover, out);
        } finally {
            out.close();
        }
    }

    public static void writeTags(DownloadStorage.StoredFile mp3, Song detail, byte[] cover)
            throws IOException {
        byte[] original = readAll(mp3.openInput());
        OutputStream out = mp3.openOutput();
        try {
            writeTags(original, detail, cover, out);
        } finally {
            out.close();
        }
    }

    private static void writeTags(byte[] original, Song detail, byte[] cover, OutputStream out)
            throws IOException {
        ByteArrayOutputStream frames = new ByteArrayOutputStream();
        if (notEmpty(detail.name)) {
            writeFrame(frames, "TIT2", utf16Text(detail.name));
        }
        if (notEmpty(detail.artists)) {
            writeFrame(frames, "TPE1", utf16Text(detail.artists));
        }
        if (notEmpty(detail.album)) {
            writeFrame(frames, "TALB", utf16Text(detail.album));
        }
        if (detail.publishTime > 0) {
            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(detail.publishTime);
            writeFrame(frames, "TYER",
                    utf16Text(String.valueOf(calendar.get(Calendar.YEAR))));
        }
        if (cover != null && cover.length > 0 && cover.length <= 2 * 1024 * 1024) {
            String mime = cover.length >= 4
                    && (cover[0] & 0xff) == 0x89 && cover[1] == 'P'
                    && cover[2] == 'N' && cover[3] == 'G'
                    ? "image/png" : "image/jpeg";
            writeFrame(frames, "APIC", apicPayload(cover, mime));
        }

        int padding = 64;
        byte[] body = frames.toByteArray();
        ByteArrayOutputStream tag = new ByteArrayOutputStream();
        tag.write(new byte[]{'I', 'D', '3', 3, 0, 0});
        tag.write(synchsafe(body.length + padding));
        tag.write(body);
        tag.write(new byte[padding]);

        byte[] audio = stripId3(original);
        out.write(tag.toByteArray());
        out.write(audio);
    }

    static byte[] synchsafe(int size) {
        return new byte[]{(byte) ((size >> 21) & 0x7f),
                (byte) ((size >> 14) & 0x7f),
                (byte) ((size >> 7) & 0x7f), (byte) (size & 0x7f)};
    }

    static byte[] stripId3(byte[] data) {
        if (data.length >= 10 && data[0] == 'I' && data[1] == 'D' && data[2] == '3') {
            int size = ((data[6] & 0x7f) << 21) | ((data[7] & 0x7f) << 14)
                    | ((data[8] & 0x7f) << 7) | (data[9] & 0x7f);
            int total = 10 + size + ((data[5] & 0x10) != 0 ? 10 : 0);
            if (total <= data.length) {
                byte[] audio = new byte[data.length - total];
                System.arraycopy(data, total, audio, 0, audio.length);
                return audio;
            }
        }
        return data;
    }

    private static byte[] utf16Text(String text) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(1);
        out.write(new byte[]{(byte) 0xff, (byte) 0xfe});
        out.write(text.getBytes(UTF16LE));
        return out.toByteArray();
    }

    private static byte[] apicPayload(byte[] cover, String mime) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(1);
        out.write(mime.getBytes(ASCII));
        out.write(0);
        out.write(3);
        out.write(new byte[]{(byte) 0xff, (byte) 0xfe, 0, 0});
        out.write(cover);
        return out.toByteArray();
    }

    private static void writeFrame(ByteArrayOutputStream out, String id, byte[] payload)
            throws IOException {
        out.write(id.getBytes(ASCII));
        out.write((payload.length >> 24) & 0xff);
        out.write((payload.length >> 16) & 0xff);
        out.write((payload.length >> 8) & 0xff);
        out.write(payload.length & 0xff);
        out.write(0);
        out.write(0);
        out.write(payload);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[65536];
            int count;
            while ((count = in.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static boolean notEmpty(String value) {
        return value != null && value.length() > 0;
    }
}
