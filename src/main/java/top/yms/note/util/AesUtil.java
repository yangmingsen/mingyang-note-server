package top.yms.note.util;

import top.yms.note.common.BusinessException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** AES-GCM 工具：密文格式 ENC:v1:<ivBase64>:<cipherBase64> */
public final class AesUtil {
    private static final String PREFIX = "ENC:v1:";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private AesUtil() {}

    public static boolean isEncrypted(String value) {
        return value != null && value.startsWith(PREFIX);
    }

    public static String deriveKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new BusinessException("加密密钥不能为空");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawKey.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    public static String encrypt(String plain, String rawKey) {
        if (plain == null) return null;
        if (isEncrypted(plain)) return plain;
        try {
            byte[] iv = new byte[IV_LENGTH];
            RANDOM.nextBytes(iv);
            SecretKeySpec key = new SecretKeySpec(Base64.getDecoder().decode(deriveKey(rawKey)), "AES");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cipherBytes = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return PREFIX + Base64.getEncoder().encodeToString(iv) + ":"
                    + Base64.getEncoder().encodeToString(cipherBytes);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("AES 加密失败：" + e.getMessage());
        }
    }

    public static String decrypt(String cipherText, String rawKey) {
        if (cipherText == null) return null;
        if (!isEncrypted(cipherText)) return cipherText;
        try {
            String body = cipherText.substring(PREFIX.length());
            int sep = body.indexOf(':');
            if (sep <= 0) throw new IllegalArgumentException("密文格式错误");
            byte[] iv = Base64.getDecoder().decode(body.substring(0, sep));
            byte[] cipherBytes = Base64.getDecoder().decode(body.substring(sep + 1));
            SecretKeySpec key = new SecretKeySpec(Base64.getDecoder().decode(deriveKey(rawKey)), "AES");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new BusinessException(204008, "AES 解密失败，请检查笔记加密密钥");
        }
    }

    public static String sha256Hex(String value) {
        if (value == null) return "";
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
