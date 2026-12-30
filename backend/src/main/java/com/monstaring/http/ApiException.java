package com.monstaring.http;

/**
 * Lỗi nghiệp vụ có HTTP status. Ném ở bất kỳ đâu (service, controller),
 * ApiExceptionHandler sẽ bắt và trả về JSON: { "error": "..." }.
 */
public class ApiException extends RuntimeException {

    private final int status;
    private final long retryAfterSeconds;

    public ApiException(int status, String message) {
        this(status, message, 0);
    }

    private ApiException(int status, String message, long retryAfterSeconds) {
        super(message);
        this.status = status;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int getStatus() { return status; }

    /** Số giây phải chờ, chỉ có với lỗi 429. */
    public long getRetryAfterSeconds() { return retryAfterSeconds; }

    public static ApiException badRequest(String msg)   { return new ApiException(400, msg); }
    public static ApiException unauthorized(String msg) { return new ApiException(401, msg); }
    public static ApiException forbidden(String msg)    { return new ApiException(403, msg); }
    public static ApiException notFound(String msg)     { return new ApiException(404, msg); }
    public static ApiException conflict(String msg)     { return new ApiException(409, msg); }

    /** Làm được nhưng có điều cần xem lại: client hỏi người dùng rồi gửi lại kèm xác nhận. */
    public static ApiException needsConfirmation(String msg) { return new ApiException(428, msg); }

    public static ApiException tooManyRequests(long waitSeconds) {
        String when = waitSeconds < 60 ? waitSeconds + " giây" : (waitSeconds + 59) / 60 + " phút";
        return new ApiException(429, "Bạn thao tác quá nhiều lần, vui lòng thử lại sau " + when, waitSeconds);
    }
}
