package com.example.demofx.api;

import com.monstaring.log.Log;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.StringJoiner;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * HTTP REST API client cho JavaFX.
 * Tự động gắn header Authorization: Bearer <token> và parse lỗi {"error": "..."} từ backend.
 */
public final class ApiClient {

    private static final Log log = Log.of(ApiClient.class);

    private final HttpClient http;
    private volatile String baseUrl;
    private volatile String token;
    private volatile Runnable onUnauthorized;

    /**
     * Khởi tạo client trỏ tới một REST API base URL.
     *
     * @param baseUrl đường dẫn gốc của API (ví dụ {@code http://localhost:8080/api})
     */
    public ApiClient(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /** @return đường dẫn gốc API hiện tại (không có dấu {@code /} cuối) */
    public String getBaseUrl() {
        return baseUrl;
    }

    /**
     * Thay đổi đường dẫn gốc API ở runtime (ví dụ từ màn hình đăng nhập).
     *
     * @param baseUrl đường dẫn gốc API mới
     */
    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /**
     * Thiết lập Bearer token cho các request tiếp theo.
     *
     * @param token chuỗi token nhận từ {@code POST /auth/login}, hoặc {@code null} khi đăng xuất
     */
    public void setToken(String token) {
        this.token = token;
    }

    /** @return Bearer token hiện tại, hoặc {@code null} nếu chưa đăng nhập */
    public String getToken() {
        return token;
    }

    /**
     * Đăng ký callback được gọi khi server trả về {@code 401 Unauthorized} (hết phiên đăng nhập).
     *
     * @param onUnauthorized hàm xử lý điều hướng về màn hình đăng nhập
     */
    public void setOnUnauthorized(Runnable onUnauthorized) {
        this.onUnauthorized = onUnauthorized;
    }

    /**
     * Chuyển map tham số thành chuỗi query string đã URL-encode (bỏ qua giá trị null hoặc rỗng).
     *
     * @param params cặp tên – giá trị tham số truy vấn
     * @return chuỗi dạng {@code ?k1=v1&k2=v2} hoặc chuỗi rỗng nếu không có tham số hợp lệ
     */
    public static String qs(Map<String, ?> params) {
        if (params == null || params.isEmpty()) return "";
        StringJoiner joiner = new StringJoiner("&");
        for (var e : params.entrySet()) {
            if (e.getValue() == null) continue;
            String val = String.valueOf(e.getValue()).trim();
            if (val.isEmpty()) continue;
            joiner.add(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)
                    + "=" + URLEncoder.encode(val, StandardCharsets.UTF_8));
        }
        String s = joiner.toString();
        return s.isEmpty() ? "" : "?" + s;
    }

    /**
     * Gửi HTTP GET và ánh xạ phản hồi JSON sang đối tượng kiểu {@code type}.
     *
     * @param path đường dẫn tương đối (ví dụ {@code /products/1})
     * @param type lớp đích để deserialize
     * @param <T>  kiểu dữ liệu trả về
     * @return đối tượng đã parse, hoặc {@code null} nếu phản hồi rỗng
     * @throws ApiClientException nếu lỗi kết nối hoặc server trả mã lỗi
     */
    public <T> T get(String path, Class<T> type) {
        return send("GET", path, null, body -> JsonUtil.MAPPER.readValue(body, type));
    }

    /**
     * Gửi HTTP GET cho kiểu generic (như {@code List<Product>}).
     *
     * @param path đường dẫn tương đối kèm query string nếu có
     * @param type {@link TypeReference} mô tả kiểu generic đích
     * @param <T>  kiểu dữ liệu trả về
     * @return đối tượng đã parse
     * @throws ApiClientException nếu lỗi kết nối hoặc server trả mã lỗi
     */
    public <T> T get(String path, TypeReference<T> type) {
        return send("GET", path, null, body -> JsonUtil.MAPPER.readValue(body, type));
    }

    /**
     * Gửi HTTP POST kèm body JSON và parse kết quả trả về.
     *
     * @param path    đường dẫn tương đối
     * @param payload đối tượng sẽ serialize thành JSON (có thể {@code null})
     * @param type    lớp đích để deserialize phản hồi
     * @param <T>     kiểu dữ liệu trả về
     * @return đối tượng đã parse
     * @throws ApiClientException nếu lỗi kết nối hoặc server trả mã lỗi
     */
    public <T> T post(String path, Object payload, Class<T> type) {
        return send("POST", path, payload, body -> type == Void.class ? null : JsonUtil.MAPPER.readValue(body, type));
    }

    /**
     * Gửi HTTP POST kèm body JSON và parse kết quả trả về dạng generic.
     *
     * @param path    đường dẫn tương đối
     * @param payload đối tượng request body
     * @param type    {@link TypeReference} mô tả kiểu generic đích
     * @param <T>     kiểu dữ liệu trả về
     * @return đối tượng đã parse
     * @throws ApiClientException nếu lỗi kết nối hoặc server trả mã lỗi
     */
    public <T> T post(String path, Object payload, TypeReference<T> type) {
        return send("POST", path, payload, body -> JsonUtil.MAPPER.readValue(body, type));
    }

    /**
     * Gửi HTTP POST không cần đọc body phản hồi (ví dụ {@code /auth/logout} trả {@code 204}).
     *
     * @param path    đường dẫn tương đối
     * @param payload đối tượng request body (có thể {@code null})
     * @throws ApiClientException nếu lỗi kết nối hoặc server trả mã lỗi
     */
    public void postNoContent(String path, Object payload) {
        send("POST", path, payload, body -> null);
    }

    /**
     * Gửi HTTP PUT kèm body JSON và parse kết quả trả về.
     *
     * @param path    đường dẫn tương đối
     * @param payload đối tượng cập nhật
     * @param type    lớp đích để deserialize phản hồi
     * @param <T>     kiểu dữ liệu trả về
     * @return đối tượng sau cập nhật
     * @throws ApiClientException nếu lỗi kết nối hoặc server trả mã lỗi
     */
    public <T> T put(String path, Object payload, Class<T> type) {
        return send("PUT", path, payload, body -> JsonUtil.MAPPER.readValue(body, type));
    }

    /**
     * Gửi HTTP DELETE tới đường dẫn chỉ định.
     *
     * @param path đường dẫn tương đối (ví dụ {@code /products/5})
     * @throws ApiClientException nếu lỗi kết nối hoặc server trả mã lỗi
     */
    public void delete(String path) {
        send("DELETE", path, null, body -> null);
    }

    /**
     * Mở luồng sự kiện và đọc từng dòng cho tới khi server đóng, mất mạng hoặc luồng gọi bị interrupt.
     *
     * @throws ApiClientException nếu server từ chối ({@code 401} khi hết phiên) hoặc mất kết nối
     */
    void streamLines(String path, Consumer<String> onLine) {
        String sentToken = token;
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .header("Accept", "text/event-stream")
                    .header("Authorization", "Bearer " + sentToken)
                    .build();
            HttpResponse<Stream<String>> res = http.send(req, HttpResponse.BodyHandlers.ofLines());
            try (Stream<String> lines = res.body()) {
                if (res.statusCode() == 200) {
                    lines.forEach(onLine);
                    return;
                }
            }
            if (res.statusCode() == 401 && sentToken != null && sentToken.equals(token)) {
                token = null;
                Runnable cb = onUnauthorized;
                if (cb != null) cb.run();
            }
            throw new ApiClientException(res.statusCode(), "Không mở được luồng sự kiện");
        } catch (IOException | UncheckedIOException e) {
            throw new ApiClientException(0, "Mất kết nối luồng sự kiện: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** @return {@code true} nếu có server trả lời ở địa chỉ hiện tại, kể cả khi chưa đăng nhập */
    public boolean isReachable() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/auth/me")).timeout(Duration.ofSeconds(5)).build();
            http.send(req, HttpResponse.BodyHandlers.discarding());
            return true;
        } catch (Exception e) {
            log.warn("Chưa kết nối được API server {}: {}", baseUrl, e.toString());
            return false;
        }
    }

    @FunctionalInterface
    private interface BodyParser<T> {
        T parse(String body) throws Exception;
    }

    private <T> T send(String method, String path, Object payload, BodyParser<T> parser) {
        try {
            String fullPath = path.startsWith("/") ? path : "/" + path;
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + fullPath))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json");

            if (token != null && !token.isBlank()) {
                req.header("Authorization", "Bearer " + token);
            }

            if (payload != null) {
                String json = JsonUtil.MAPPER.writeValueAsString(payload);
                req.header("Content-Type", "application/json; charset=utf-8");
                req.method(method, HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
            } else {
                req.method(method, HttpRequest.BodyPublishers.noBody());
            }

            HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = res.statusCode();
            String body = res.body();

            if (status >= 200 && status < 300) {
                if (status == 204 || body == null || body.isBlank()) return null;
                return parser.parse(body);
            }

            if (status == 401 && !fullPath.equals("/auth/login")) {
                token = null;
                Runnable cb = onUnauthorized;
                if (cb != null) cb.run();
            }

            String errMsg = extractError(body, "Lỗi HTTP " + status);
            // Bỏ phần sau dấu "?" vì có thể chứa tên, số điện thoại khách
            if (status >= 500) log.error("{} {} → {}: {}", method, path.split("\\?")[0], status, errMsg);
            else log.debug("{} {} → {}", method, path.split("\\?")[0], status);
            throw new ApiClientException(status, errMsg);
        } catch (ApiClientException e) {
            throw e;
        } catch (Exception e) {
            log.warn("{} {} không gọi được: {}", method, path.split("\\?")[0], e.toString());
            throw new ApiClientException(0, "Không kết nối được tới API server (" + baseUrl + "): " + e.getMessage());
        }
    }

    private String extractError(String body, String fallback) {
        if (body == null || body.isBlank()) return fallback;
        try {
            JsonNode node = JsonUtil.MAPPER.readTree(body);
            if (node.has("error") && !node.get("error").isNull()) {
                return node.get("error").asText();
            }
        } catch (Exception e) {
            log.debug("Phản hồi lỗi không phải JSON: {}", e.getMessage());
        }
        return fallback;
    }
}
