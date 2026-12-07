package com.example.demofx;

import javafx.application.Application;

/**
 * Lớp launcher không kế thừa {@link Application}, dùng để khởi chạy JavaFX
 * ổn định từ IDE hoặc fat JAR mà không cần cấu hình thêm {@code --module-path}.
 */
public class Launcher {
    /**
     * Điểm vào chính của ứng dụng desktop.
     *
     * @param args tham số dòng lệnh truyền cho JavaFX
     */
    public static void main(String[] args) {
        Application.launch(HelloApplication.class, args);
    }
}
