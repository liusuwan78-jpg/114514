package com.liusuwan.netease;

import java.math.BigInteger;
import java.nio.charset.Charset;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class WeapiCrypto {
    private static final String NONCE = "0CoJUm6Qyw8W8jud";
    private static final String IV = "0102030405060708";
    private static final String PUB_KEY = "010001";
    private static final String MODULUS =
            "00e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725"
                    + "152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312"
                    + "ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424"
                    + "d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7";
    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private static final char[] BASE64_CHARS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
    private static final char[] SECRET_CHARS =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private WeapiCrypto() {
    }

    public static String aesEncrypt(String text, String key) {
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(key.getBytes(UTF_8), "AES"),
                    new IvParameterSpec(IV.getBytes(UTF_8)));
            return base64Encode(cipher.doFinal(text.getBytes(UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES encryption failed", e);
        }
    }

    public static String rsaEncrypt(String text) {
        String reversed = new StringBuilder(text).reverse().toString();
        BigInteger message = new BigInteger(1, reversed.getBytes(UTF_8));
        BigInteger result = message.modPow(new BigInteger(PUB_KEY, 16),
                new BigInteger(MODULUS, 16));
        String hex = result.toString(16);
        StringBuilder padded = new StringBuilder(256);
        for (int i = hex.length(); i < 256; i++) {
            padded.append('0');
        }
        padded.append(hex);
        return padded.toString();
    }

    public static String[] encrypt(String json, String secretKey) {
        String params = aesEncrypt(aesEncrypt(json, NONCE), secretKey);
        return new String[]{params, rsaEncrypt(secretKey)};
    }

    public static String[] encrypt(String json) {
        StringBuilder secretKey = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            secretKey.append(SECRET_CHARS[RANDOM.nextInt(SECRET_CHARS.length)]);
        }
        return encrypt(json, secretKey.toString());
    }

    private static String base64Encode(byte[] data) {
        StringBuilder result = new StringBuilder((data.length + 2) / 3 * 4);
        for (int i = 0; i < data.length; i += 3) {
            int first = data[i] & 0xff;
            int second = i + 1 < data.length ? data[i + 1] & 0xff : 0;
            int third = i + 2 < data.length ? data[i + 2] & 0xff : 0;
            result.append(BASE64_CHARS[first >>> 2]);
            result.append(BASE64_CHARS[((first & 3) << 4) | (second >>> 4)]);
            result.append(i + 1 < data.length
                    ? BASE64_CHARS[((second & 15) << 2) | (third >>> 6)] : '=');
            result.append(i + 2 < data.length ? BASE64_CHARS[third & 63] : '=');
        }
        return result.toString();
    }
}
