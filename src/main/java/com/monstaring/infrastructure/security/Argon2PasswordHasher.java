package com.monstaring.infrastructure.security;

import com.monstaring.application.port.PasswordHasher;

import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;

/** Hash / kiểm tra mật khẩu bằng Argon2id (tương đương PasswordEncryptionPlugin bản Swing). */
public final class Argon2PasswordHasher implements PasswordHasher {

    private static final Argon2 ARGON2 = Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2id);
    private static final int ITERATIONS = 3;
    private static final int MEMORY_KB = 65536; // 64 MB
    private static final int PARALLELISM = 1;

    @Override
    public String hash(String password) {
        char[] chars = password.toCharArray();
        try {
            return ARGON2.hash(ITERATIONS, MEMORY_KB, PARALLELISM, chars);
        } finally {
            ARGON2.wipeArray(chars);
        }
    }

    @Override
    public boolean verify(String hash, String password) {
        char[] chars = password.toCharArray();
        try {
            return ARGON2.verify(hash, chars);
        } finally {
            ARGON2.wipeArray(chars);
        }
    }
}
