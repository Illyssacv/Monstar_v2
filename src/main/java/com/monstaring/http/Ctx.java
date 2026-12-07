package com.monstaring.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.monstaring.security.Session;
import com.monstaring.util.JsonUtil;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * Bọc HttpExchange cho dễ dùng: đọc path param, query, body JSON và trả JSON.
 */
public class Ctx {

    private final HttpExchange exchange;
    private final Map<String, String> pathParams;
    private final Map<String, String> queryParams;
    private Session session;

    public Ctx(HttpExchange exchange, Map<String, String> pathParams) {
        this.exchange = exchange;
        this.pathParams = pathParams;
        this.queryParams = parseQuery(exchange.getRequestURI().getRawQuery());
    }

    // ---------- Request ----------
    public String method() { return exchange.getRequestMethod(); }

    public String header(String name) { return exchange.getRequestHeaders().getFirst(name); }

    public String pathParam(String name) { return pathParams.get(name); }

    public int pathInt(String name) {
        try {
            return Integer.parseInt(pathParams.get(name));
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("Tham số '" + name + "' phải là số");
        }
    }

    public String query(String name) {
        String v = queryParams.get(name);
        return (v == null || v.isBlank()) ? null : v;
    }

    public Integer queryInt(String name) {
        String v = query(name);
        if (v == null) return null;
        try { return Integer.parseInt(v); }
        catch (NumberFormatException e) { throw ApiException.badRequest("'" + name + "' phải là số"); }
    }

    public LocalDate queryDate(String name, LocalDate defaultValue) {
        String v = query(name);
        if (v == null) return defaultValue;
        try { return LocalDate.parse(v); }
        catch (Exception e) { throw ApiException.badRequest("'" + name + "' phải có dạng yyyy-MM-dd"); }
    }

    /** Đọc body JSON thành object (record/class). */
    public <T> T body(Class<T> type) {
        try (InputStream in = exchange.getRequestBody()) {
            byte[] bytes = in.readAllBytes();
            if (bytes.length == 0) throw ApiException.badRequest("Thiếu body JSON");
            return JsonUtil.MAPPER.readValue(bytes, type);
        } catch (JsonProcessingException e) {
            throw ApiException.badRequest("JSON không hợp lệ: " + e.getOriginalMessage());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // ---------- Session ----------
    public Session session() { return session; }

    void setSession(Session session) { this.session = session; }

    // ---------- Response ----------
    public void json(int status, Object data) throws IOException {
        byte[] out = JsonUtil.MAPPER.writeValueAsBytes(data);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, out.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(out);
        }
    }

    public void ok(Object data) throws IOException { json(200, data); }

    public void created(Object data) throws IOException { json(201, data); }

    public void noContent() throws IOException {
        exchange.sendResponseHeaders(204, -1);
        exchange.close();
    }

    // ---------- Helper ----------
    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split("&")) {
            int i = pair.indexOf('=');
            String k = i < 0 ? pair : pair.substring(0, i);
            String v = i < 0 ? "" : pair.substring(i + 1);
            map.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return map;
    }
}
