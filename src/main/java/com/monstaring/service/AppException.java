package com.monstaring.service;

/** Lỗi nghiệp vụ (dữ liệu sai, không tìm thấy, xung đột...). UI hiển thị message cho người dùng. */
public class AppException extends RuntimeException {

    public AppException(String message) {
        super(message);
    }

    public static AppException badRequest(String msg)   { return new AppException(msg); }
    public static AppException unauthorized(String msg) { return new AppException(msg); }
    public static AppException forbidden(String msg)    { return new AppException(msg); }
    public static AppException notFound(String msg)     { return new AppException(msg); }
    public static AppException conflict(String msg)     { return new AppException(msg); }
}
