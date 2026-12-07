package com.example.demofx.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.monstaring.util.JsonUtil;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.StringJoiner;

/**
 * HTTP REST API client cho JavaFX.
 * Tự động gắn header Authorization: Bearer <token> và parse lỗi {"error": "..."} từ backend.
 */
public final class ApiClient {

    private final HttpClient http;
    private volatile String baseUrl;
    private volatile String token;
    private volatile Runnable onUnauthorized;

    public ApiClient(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getToken() {
        return token;
    }

    public void setOnUnauthorized(Runnable onUnauthorized) {
        this.onUnauthorized = onUnauthorized;
    }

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

    public <T> T get(String path, Class<T> type) {
        return send("GET", path, null, body -> JsonUtil.MAPPER.readValue(body, type));
    }

    public <T> T get(String path, TypeReference<T> type) {
        return send("GET", path, null, body -> JsonUtil.MAPPER.readValue(body, type));
    }

    public <T> T post(String path, Object payload, Class<T> type) {
        return send("POST", path, payload, body -> type == Void.class ? null : JsonUtil.MAPPER.readValue(body, type));
    }

    public <T> T post(String path, Object payload, TypeReference<T> type) {
        return send("POST", path, payload, body -> JsonUtil.MAPPER.readValue(body, type));
    }

    public void postNoContent(String path, Object payload) {
        send("POST", path, payload, body -> null);
    }

    public <T> T put(String path, Object payload, Class<T> type) {
        return send("PUT", path, payload, body -> JsonUtil.MAPPER.readValue(body, type));
    }

    public void delete(String path) {
        send("DELETE", path, null, body -> null);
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
            throw new ApiClientException(status, errMsg);
        } catch (ApiClientException e) {
            throw e;
        } catch (Exception e) {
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
        } catch (Exception ignored) {
        }
        return fallback;
    }
}
