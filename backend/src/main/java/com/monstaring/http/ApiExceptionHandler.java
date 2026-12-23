package com.monstaring.http;

import org.postgresql.util.PSQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;
import java.util.Map;

/** Mọi lỗi đều trả về {"error": "..."} với HTTP status phù hợp. */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Tham số trống (?q=) coi như không gửi. */
    @InitBinder
    void trimStrings(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @ExceptionHandler
    ResponseEntity<?> api(ApiException e) {
        var response = ResponseEntity.status(e.getStatus());
        if (e.getRetryAfterSeconds() > 0) response.header("Retry-After", String.valueOf(e.getRetryAfterSeconds()));
        return response.body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler
    ResponseEntity<?> denied(AccessDeniedException e) {
        return error(403, ErrorResponse.FORBIDDEN);
    }

    @ExceptionHandler
    ResponseEntity<?> badBody(HttpMessageNotReadableException e) {
        return error(400, "Dữ liệu gửi lên thiếu hoặc không phải JSON hợp lệ");
    }

    @ExceptionHandler
    ResponseEntity<?> badParameter(MethodArgumentTypeMismatchException e) {
        boolean isDate = e.getRequiredType() == java.time.LocalDate.class;
        return error(400, "'" + e.getName() + "' phải " + (isDate ? "có dạng yyyy-MM-dd" : "là số"));
    }

    @ExceptionHandler
    ResponseEntity<?> notFound(NoResourceFoundException e) {
        return error(404, "Không tìm thấy endpoint /" + e.getResourcePath());
    }

    @ExceptionHandler
    ResponseEntity<?> method(HttpRequestMethodNotSupportedException e) {
        return error(405, "Method " + e.getMethod() + " không được hỗ trợ");
    }

    @ExceptionHandler
    ResponseEntity<?> mediaType(HttpMediaTypeNotSupportedException e) {
        return error(415, "Dữ liệu gửi lên phải là JSON (Content-Type: application/json)");
    }

    /** Lỗi ràng buộc PostgreSQL -> HTTP status dễ hiểu. */
    @ExceptionHandler
    ResponseEntity<?> database(SQLException e) {
        return switch (e.getSQLState() == null ? "" : e.getSQLState()) {
            case "23505" -> error(409, "Dữ liệu bị trùng (đã tồn tại): " + detail(e));
            case "23503" -> error(400, "Dữ liệu liên kết không hợp lệ: " + detail(e));
            case "23514" -> error(400, "Giá trị không hợp lệ: " + detail(e));
            case "22001" -> error(400, "Nội dung nhập quá dài");
            case "22003" -> error(400, "Con số nhập vào quá lớn");
            case "42P01", "42703" -> {      // thiếu bảng / cột
                log.error("Database chưa được nâng cấp", e);
                yield error(500, "Database chưa được nâng cấp, hãy chạy các file còn thiếu trong thư mục database");
            }
            default -> {
                log.error("Lỗi cơ sở dữ liệu", e);
                yield error(500, "Lỗi cơ sở dữ liệu");
            }
        };
    }

    /** Trình duyệt đóng kết nối giữa chừng: không còn ai để trả lời. */
    @ExceptionHandler
    void clientGone(AsyncRequestNotUsableException e) {}

    @ExceptionHandler
    ResponseEntity<?> other(Exception e) {
        if (e instanceof ErrorResponseException r) return error(r.getStatusCode().value(), r.getMessage());
        log.error("Lỗi máy chủ", e);
        return error(500, "Lỗi máy chủ");
    }

    private static ResponseEntity<?> error(int status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }

    private static String detail(SQLException e) {
        if (e instanceof PSQLException p && p.getServerErrorMessage() != null) {
            String d = p.getServerErrorMessage().getDetail();
            return d != null ? d : String.valueOf(p.getServerErrorMessage().getConstraint());
        }
        return e.getMessage();
    }
}
