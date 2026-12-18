package com.monstaring.infrastructure.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Đọc cấu hình từ application.properties.
 * Biến môi trường được ưu tiên hơn: "db.url" -> DB_URL, "cors.allowed-origins" -> CORS_ALLOWED_ORIGINS.
 */
public final class AppConfig {

    private final Properties props = new Properties();

    public AppConfig() {
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in == null) throw new IllegalStateException("Không tìm thấy application.properties");
            props.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Lỗi đọc application.properties", e);
        }
        // File bí mật cục bộ (đã .gitignore), ghi đè application.properties: mật khẩu DB...
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream("application-local.properties")) {
            if (in != null) props.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Lỗi đọc application-local.properties", e);
        }
    }

    public String get(String key) {
        String envKey = key.toUpperCase().replace('.', '_').replace('-', '_');
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) return env;
        String value = props.getProperty(key);
        if (value == null) throw new IllegalStateException("Thiếu cấu hình: " + key);
        return value.trim();
    }

    public String getOrDefault(String key, String defaultValue) {
        String envKey = key.toUpperCase().replace('.', '_').replace('-', '_');
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) return env;
        String value = props.getProperty(key);
        return value == null ? defaultValue : value.trim();
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String val = getOrDefault(key, String.valueOf(defaultValue));
        return Boolean.parseBoolean(val);
    }

    public int getInt(String key) {
        return Integer.parseInt(get(key));
    }
}
