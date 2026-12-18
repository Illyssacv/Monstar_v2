package com.monstaring.application.port;

/** Băm / kiểm tra mật khẩu. Hiện thực ở tầng infrastructure (Argon2id). */
public interface PasswordHasher {
    String hash(String password);

    boolean verify(String hash, String password);
}
