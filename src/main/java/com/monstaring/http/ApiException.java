package com.monstaring.http;

/**
 * Lỗi nghiệp vụ có HTTP status. Ném ở bất kỳ đâu (service, handler),
 * Router sẽ bắt và trả về JSON: { "error": "..." }.
 */
public class ApiException extends RuntimeException {

    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int getStatus() { return status; }

    public static ApiException badRequest(String msg)   { return new ApiException(400, msg); }
    public static ApiException unauthorized(String msg) { return new ApiException(401, msg); }
    public static ApiException forbidden(String msg)    { return new ApiException(403, msg); }
    public static ApiException notFound(String msg)     { return new ApiException(404, msg); }
    public static ApiException conflict(String msg)     { return new ApiException(409, msg); }
    public static ApiException tooManyRequests(String msg) { return new ApiException(429, msg); }
}
