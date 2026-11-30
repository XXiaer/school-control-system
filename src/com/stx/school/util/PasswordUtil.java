package com.stx.school.util;

import java.io.UnsupportedEncodingException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 口令处理。
 *
 * 学生账号的初始口令就是手机号。手机号不能明文存，
 * 所以存 SHA-256(salt + 明文)，每个账号一个随机盐。
 */
public final class PasswordUtil {

    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordUtil() {
    }

    public static String newSalt() {
        byte[] buf = new byte[16];
        RANDOM.nextBytes(buf);
        return Base64.getEncoder().encodeToString(buf);
    }

    public static String hash(String plain, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update((salt + "#" + plain).getBytes("UTF-8"));
            byte[] out = md.digest();
            StringBuilder sb = new StringBuilder(out.length * 2);
            for (byte b : out) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException | UnsupportedEncodingException e) {
            throw new IllegalStateException("口令摘要失败", e);
        }
    }

    public static boolean matches(String plain, String salt, String expectedHash) {
        if (plain == null || salt == null || expectedHash == null) {
            return false;
        }
        return expectedHash.equals(hash(plain, salt));
    }

    /** 会话令牌。 */
    public static String newToken() {
        byte[] buf = new byte[24];
        RANDOM.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }
}
