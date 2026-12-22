package com.monstaring.http;

import com.monstaring.model.Role;
import com.monstaring.security.Session;
import com.monstaring.security.SessionStore;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Mini router thay cho Spring MVC:
 *  - Khớp METHOD + đường dẫn có tham số, ví dụ GET /api/products/{id}
 *  - Thêm header CORS và trả lời preflight OPTIONS
 *  - Kiểm tra token + quyền tối thiểu (Role) trước khi gọi handler
 *  - Bắt lỗi và trả JSON { "error": "..." }
 */
public class Router implements HttpHandler {

    /** minRole == null nghĩa là route công khai (không cần đăng nhập). */
    private record Route(String method, String[] segments, Role minRole, Handler handler) {}

    private final List<Route> routes = new ArrayList<>();
    private final Set<String> allowedOrigins;
    private final Set<String> trustedProxies;
    private final SessionStore sessions;

    public Router(Set<String> allowedOrigins, Set<String> trustedProxies, SessionStore sessions) {
        this.allowedOrigins = allowedOrigins;
        this.trustedProxies = trustedProxies.stream().map(ClientIp::normalize).collect(Collectors.toSet());
        this.sessions = sessions;
    }

    // ---------- Đăng ký route ----------
    public Router publicGet(String path, Handler h)         { return add("GET", path, null, h); }
    public Router publicPost(String path, Handler h)        { return add("POST", path, null, h); }
    public Router get(String path, Role minRole, Handler h)    { return add("GET", path, minRole, h); }
    public Router post(String path, Role minRole, Handler h)   { return add("POST", path, minRole, h); }
    public Router put(String path, Role minRole, Handler h)    { return add("PUT", path, minRole, h); }
    public Router delete(String path, Role minRole, Handler h) { return add("DELETE", path, minRole, h); }

    private Router add(String method, String path, Role minRole, Handler h) {
        routes.add(new Route(method, split(path), minRole, h));
        return this;
    }

    // ---------- Xử lý request ----------
    @Override
    public void handle(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        long start = System.currentTimeMillis();
        int status = 500;
        try {
            addCorsHeaders(ex);

            if ("OPTIONS".equalsIgnoreCase(method)) {      // preflight của trình duyệt
                status = 204;
                ex.sendResponseHeaders(204, -1);
                return;
            }

            String[] reqSegments = split(path);
            boolean pathMatched = false;

            for (Route r : routes) {
                Map<String, String> params = match(r.segments(), reqSegments);
                if (params == null) continue;
                pathMatched = true;
                if (!r.method().equalsIgnoreCase(method)) continue;

                Ctx ctx = new Ctx(ex, params, ClientIp.resolve(ex.getRemoteAddress().getAddress(),
                        ex.getRequestHeaders().get("X-Forwarded-For"), trustedProxies));
                if (r.minRole() != null) authorize(ctx, r.minRole());
                r.handler().handle(ctx);
                status = ex.getResponseCode();
                return;
            }

            if (pathMatched) throw new ApiException(405, "Method " + method + " không được hỗ trợ");
            throw ApiException.notFound("Không tìm thấy endpoint " + path);

        } catch (ApiException e) {
            status = e.getStatus();
            sendError(ex, status, e.getMessage());
        } catch (SQLException e) {
            status = mapSqlStatus(e);
            sendError(ex, status, mapSqlMessage(e));
            if (status == 500) e.printStackTrace();
        } catch (Exception e) {
            e.printStackTrace();
            sendError(ex, 500, "Lỗi máy chủ: " + e.getMessage());
        } finally {
            System.out.printf("%-6s %-40s %d (%d ms)%n", method, path, status, System.currentTimeMillis() - start);
            ex.close();
        }
    }

    private void authorize(Ctx ctx, Role minRole) {
        String auth = ctx.header("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Chưa đăng nhập");
        }
        Session s = sessions.find(auth.substring(7).trim())
                .orElseThrow(() -> ApiException.unauthorized("Phiên đăng nhập hết hạn"));
        if (!s.role().atLeast(minRole)) {
            throw ApiException.forbidden("Bạn không có quyền thực hiện chức năng này");
        }
        ctx.setSession(s);
    }

    private void addCorsHeaders(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin != null && (allowedOrigins.contains(origin) || allowedOrigins.contains("*"))) {
            var h = ex.getResponseHeaders();
            h.set("Access-Control-Allow-Origin", origin);
            h.set("Vary", "Origin");
            h.set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            h.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
            h.set("Access-Control-Max-Age", "3600");
        }
    }

    private void sendError(HttpExchange ex, int status, String message) {
        try {
            byte[] out = com.monstaring.util.JsonUtil.MAPPER.writeValueAsBytes(Map.of("error", message));
            ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
        } catch (IOException ignored) {
            // header đã gửi rồi thì bỏ qua
        }
    }

    /** Lỗi ràng buộc PostgreSQL -> HTTP status dễ hiểu. */
    private int mapSqlStatus(SQLException e) {
        String state = e.getSQLState();
        if (state == null) return 500;
        return switch (state) {
            case "23505" -> 409;          // unique_violation
            case "23503", "23514" -> 400; // foreign_key / check violation
            default -> 500;
        };
    }

    private String mapSqlMessage(SQLException e) {
        String state = e.getSQLState();
        if ("23505".equals(state)) return "Dữ liệu bị trùng (đã tồn tại): " + detail(e);
        if ("23503".equals(state)) return "Dữ liệu liên kết không hợp lệ: " + detail(e);
        if ("23514".equals(state)) return "Giá trị không hợp lệ: " + detail(e);
        return "Lỗi cơ sở dữ liệu";
    }

    private String detail(SQLException e) {
        if (e instanceof org.postgresql.util.PSQLException p && p.getServerErrorMessage() != null) {
            String d = p.getServerErrorMessage().getDetail();
            return d != null ? d : p.getServerErrorMessage().getConstraint();
        }
        return e.getMessage();
    }

    // ---------- Khớp đường dẫn ----------
    private static String[] split(String path) {
        String p = path.replaceAll("^/+|/+$", "");
        return p.isEmpty() ? new String[0] : p.split("/");
    }

    private static Map<String, String> match(String[] pattern, String[] actual) {
        if (pattern.length != actual.length) return null;
        Map<String, String> params = new HashMap<>();
        for (int i = 0; i < pattern.length; i++) {
            String p = pattern[i];
            if (p.startsWith("{") && p.endsWith("}")) {
                params.put(p.substring(1, p.length() - 1), actual[i]);
            } else if (!p.equals(actual[i])) {
                return null;
            }
        }
        return params;
    }
}
