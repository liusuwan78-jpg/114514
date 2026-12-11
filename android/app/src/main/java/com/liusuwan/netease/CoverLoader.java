package com.liusuwan.netease;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * 封面与壁纸图片加载：内存 LruCache + 磁盘缓存 + BitmapFactory 降采样。
 */
public final class CoverLoader {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    private static LruCache<String, Bitmap> cache;

    private CoverLoader() {
    }

    private static synchronized LruCache<String, Bitmap> memoryCache() {
        if (cache == null) {
            int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024 / 8);
            cache = new LruCache<String, Bitmap>(maxKb) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount() / 1024;
                }
            };
        }
        return cache;
    }

    public static Bitmap fetch(Context context, String url) {
        if (url == null || url.length() == 0) {
            return null;
        }
        String key = withSize(url, 320);
        Bitmap cached = memoryCache().get(key);
        if (cached != null) {
            return cached;
        }
        File folder = new File(context.getCacheDir(), "cover");
        if (!folder.exists() && !folder.mkdirs()) {
            return null;
        }
        File file = new File(folder, md5(key));
        byte[] data = null;
        if (file.isFile()) {
            data = readFile(file);
        }
        if (data == null) {
            data = download(key);
            if (data != null) {
                writeFile(file, data);
            }
        }
        if (data == null) {
            return null;
        }
        Bitmap bitmap = decode(data, 360);
        if (bitmap != null) {
            memoryCache().put(key, bitmap);
        }
        return bitmap;
    }

    /** 解码本地壁纸文件，按目标尺寸降采样，避免大图 OOM。 */
    public static Bitmap decodeFile(File file, int targetWidth, int targetHeight) {
        if (file == null || !file.isFile()) {
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight,
                Math.max(targetWidth, 1), Math.max(targetHeight, 1));
        try {
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (OutOfMemoryError error) {
            return null;
        }
    }

    private static Bitmap decode(byte[] data, int target) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight,
                target, target);
        try {
            return BitmapFactory.decodeByteArray(data, 0, data.length, options);
        } catch (OutOfMemoryError error) {
            return null;
        }
    }

    private static int sampleSize(int width, int height, int reqW, int reqH) {
        int sample = 1;
        if (width <= 0 || height <= 0) {
            return sample;
        }
        while ((width / (sample * 2)) >= reqW && (height / (sample * 2)) >= reqH) {
            sample *= 2;
        }
        return sample;
    }

    private static String withSize(String url, int size) {
        String sep = url.indexOf('?') >= 0 ? "&" : "?";
        return url + sep + "param=" + size + "y" + size;
    }

    private static byte[] download(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Referer", "https://music.163.com/");
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                return null;
            }
            InputStream input = connection.getInputStream();
            try {
                return readAll(input);
            } finally {
                input.close();
            }
        } catch (Exception error) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static byte[] readAll(InputStream input) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static byte[] readFile(File file) {
        try {
            java.io.FileInputStream input = new java.io.FileInputStream(file);
            try {
                return readAll(input);
            } finally {
                input.close();
            }
        } catch (Exception error) {
            return null;
        }
    }

    private static void writeFile(File file, byte[] data) {
        try {
            FileOutputStream output = new FileOutputStream(file);
            try {
                output.write(data);
            } finally {
                output.close();
            }
        } catch (Exception ignored) {
        }
    }

    private static String md5(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(value.getBytes("UTF-8"));
            StringBuilder result = new StringBuilder();
            for (byte b : bytes) {
                result.append(String.format("%02x", b & 0xff));
            }
            return result.toString();
        } catch (Exception error) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
