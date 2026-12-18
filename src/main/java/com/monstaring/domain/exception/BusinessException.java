package com.monstaring.domain.exception;

/** Lỗi nghiệp vụ (dữ liệu sai, không tìm thấy, xung đột...). Tầng giao diện hiển thị message cho người dùng. */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }

    public static BusinessException badRequest(String msg)   { return new BusinessException(msg); }
    public static BusinessException unauthorized(String msg) { return new BusinessException(msg); }
    public static BusinessException forbidden(String msg)    { return new BusinessException(msg); }
    public static BusinessException notFound(String msg)     { return new BusinessException(msg); }
    public static BusinessException conflict(String msg)     { return new BusinessException(msg); }
}
