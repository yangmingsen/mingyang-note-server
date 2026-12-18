package top.yms.note.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/**
 * 密码加密：salt$sha256(salt + rawPassword)
 */
public final class PasswordUtil {
    private PasswordUtil() {}

    public static String encode(String rawPassword) {
        String salt = "salt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return salt + "$" + sha256(salt + rawPassword);
    }

    public static boolean matches(String rawPassword, String stored) {
        if (stored == null || !stored.contains("$")) return false;
        String[] parts = stored.split("\\$", 2);
        return parts.length == 2 && sha256(parts[0] + rawPassword).equals(parts[1]);
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
