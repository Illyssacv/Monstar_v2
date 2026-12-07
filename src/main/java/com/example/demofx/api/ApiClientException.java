package com.example.demofx.api;

/**
 * Ngoại lệ biểu diễn lỗi khi gọi REST API từ {@link ApiClient}
 * (bao gồm lỗi HTTP 4xx/5xx trả về JSON {@code {"error": "..."}} hoặc lỗi mất kết nối mạng).
 */
public class ApiClientException extends RuntimeException {
    private final int status;

    /**
     * Tạo mới ngoại lệ API.
     *
     * @param status  mã trạng thái HTTP (hoặc {@code 0} nếu lỗi kết nối mạng)
     * @param message thông báo lỗi hiển thị cho người dùng
     */
    public ApiClientException(int status, String message) {
        super(message);
        this.status = status;
    }

    /**
     * Trả về mã trạng thái HTTP của phản hồi lỗi.
     *
     * @return mã HTTP (400, 401, 403, 404, 409, 500...) hoặc {@code 0} nếu lỗi mạng
     */
    public int getStatus() {
        return status;
    }
}
