package com.liusuwan.netease;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WeapiCryptoTest {
    private static final String NONCE = "0CoJUm6Qyw8W8jud";
    private static final String IV = "0102030405060708";
    private static final String JSON =
            "{\"s\": \"hello\", \"type\": 1, \"limit\": 15, \"offset\": 0}";
    private static final String SECRET = "0123456789abcdef";
    private static final String INNER =
            "zQuJ976vMfcjRWVUR3C9p3EybFyJ/tgAWirO26DxBqCSJKi6nwEFRvObyr91JDE+wQrmofqFE08i+B80JqsUYQ==";
    private static final String PARAMS =
            "utb/8xjWtATMEPBPCQY7ZKc/2qECegGXHUGrwK8BBFmJj/32j166rgJlT2fNjhNeH8sGz4REmBcNLvbBOrqcjj/J8zuCNw64XovN+V99VtgE/Zp6+db2W6nY80S4NbVO";
    private static final String ENC_SEC_KEY =
            "35701388baf89fed412e11269b9c76625d095ecaf17f03fa018abe19ea2d38"
                    + "b949debf242ee39a71ca1f6cda71b1b86a45aa909ee27f7e78e267d34e732f0d"
                    + "e948206c3340a788d0003372183e2f753c1f78b66ac23d134ac1fc9b993156520"
                    + "ea826b8aa89a962d4491b4b8d7e08738e1da9b07aa39bf4a7ef0b1c210728cd52";
    private static final char[] SECRET_CHARS =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();

    @Test
    public void fixedSecretMatchesIndependentAesAndRsaVectors() {
        assertEquals(INNER, WeapiCrypto.aesEncrypt(JSON, NONCE));
        assertEquals(PARAMS, WeapiCrypto.aesEncrypt(INNER, SECRET));
        assertEquals(ENC_SEC_KEY, WeapiCrypto.rsaEncrypt(SECRET));
        assertEquals(256, WeapiCrypto.rsaEncrypt(SECRET).length());
        assertArrayEquals(new String[]{PARAMS, ENC_SEC_KEY},
                WeapiCrypto.encrypt(JSON, SECRET));
    }

    @Test
    public void randomSecretEncryptionCanBeDecrypted() throws Exception {
        String json = "{\"s\":\"随机歌曲\",\"type\":1}";
        String secretKey = randomSecretKey();
        String[] encrypted = WeapiCrypto.encrypt(json, secretKey);

        String inner = decrypt(encrypted[0], secretKey);
        assertEquals(json, decrypt(inner, NONCE));
        assertEquals(WeapiCrypto.rsaEncrypt(secretKey), encrypted[1]);

        String[] automatic = WeapiCrypto.encrypt(json);
        assertFalse(automatic[0].length() == 0);
        assertEquals(256, automatic[1].length());
        assertTrue(automatic[1].matches("[0-9a-f]{256}"));
    }

    private static String randomSecretKey() {
        SecureRandom random = new SecureRandom();
        StringBuilder result = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            result.append(SECRET_CHARS[random.nextInt(SECRET_CHARS.length)]);
        }
        return result.toString();
    }

    private static String decrypt(String text, String key) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE,
                new SecretKeySpec(key.getBytes("UTF-8"), "AES"),
                new IvParameterSpec(IV.getBytes("UTF-8")));
        return new String(cipher.doFinal(decodeBase64(text)), "UTF-8");
    }

    private static byte[] decodeBase64(String text) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int accumulator = 0;
        int bits = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '=') {
                break;
            }
            int value = base64Value(c);
            if (value < 0) {
                throw new IllegalArgumentException("Invalid Base64 input");
            }
            accumulator = (accumulator << 6) | value;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                output.write((accumulator >> bits) & 0xff);
            }
        }
        return output.toByteArray();
    }

    private static int base64Value(char c) {
        if (c >= 'A' && c <= 'Z') {
            return c - 'A';
        }
        if (c >= 'a' && c <= 'z') {
            return c - 'a' + 26;
        }
        if (c >= '0' && c <= '9') {
            return c - '0' + 52;
        }
        if (c == '+') {
            return 62;
        }
        if (c == '/') {
            return 63;
        }
        return -1;
    }
}
