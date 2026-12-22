package com.monstaring;

import com.monstaring.config.AppConfig;
import com.monstaring.dao.*;
import com.monstaring.db.Database;
import com.monstaring.handler.*;
import com.monstaring.http.Router;
import com.monstaring.security.RateLimiter;
import com.monstaring.security.SessionStore;
import com.monstaring.service.*;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Khởi động & dừng HTTP REST API server nội bộ hoặc standalone.
 */
public final class BackendServer {

    private static HttpServer server;

    private BackendServer() {}

    /**
     * Khởi động HTTP REST API server và kết nối pool HikariCP tới PostgreSQL.
     * Nếu server đã chạy sẵn trong tiến trình hiện tại thì trả về instance đang chạy.
     *
     * @param config cấu hình đọc từ {@code application.properties} / biến môi trường
     * @return instance {@link HttpServer} đang lắng nghe tại {@code /api}
     * @throws Exception nếu không kết nối được database hoặc cổng mạng đã bị chiếm ({@link java.net.BindException})
     */
    public static synchronized HttpServer start(AppConfig config) throws Exception {
        if (server != null) return server;

        Database.init(config);
        SessionStore sessions = new SessionStore(Duration.ofMinutes(config.getInt("session.timeout-minutes")));

        // ----- DAO -----
        EmployeeDao employeeDao = new EmployeeDao();
        CategoryDao categoryDao = new CategoryDao();
        ProductDao productDao = new ProductDao();
        CustomerDao customerDao = new CustomerDao();
        OrderDao orderDao = new OrderDao();
        InventoryDao inventoryDao = new InventoryDao();
        AttendanceDao attendanceDao = new AttendanceDao();
        ScheduleDao scheduleDao = new ScheduleDao();
        ReportDao reportDao = new ReportDao();
        OnlineOrderDao onlineOrderDao = new OnlineOrderDao();

        // ----- Service -----
        AuthService authService = new AuthService(employeeDao, sessions);
        EmployeeService employeeService = new EmployeeService(employeeDao, sessions);
        CategoryService categoryService = new CategoryService(categoryDao);
        ProductService productService = new ProductService(productDao, categoryDao);
        InventoryService inventoryService = new InventoryService(productDao, inventoryDao);
        CustomerService customerService = new CustomerService(customerDao);
        OrderService orderService = new OrderService(orderDao, productDao, customerDao, inventoryDao);
        AttendanceService attendanceService = new AttendanceService(attendanceDao, employeeDao);
        ScheduleService scheduleService = new ScheduleService(scheduleDao);
        ReportService reportService = new ReportService(reportDao);
        ShopService shopService = new ShopService(onlineOrderDao, orderDao, productDao, customerDao, orderService);

        // ----- Router + Handler -----
        Set<String> origins = csv(config.get("cors.allowed-origins"));
        Router router = new Router(origins, csv(config.get("rate-limit.trusted-proxies")), sessions);

        new AuthHandler(authService, RateLimiter.parse(config.get("rate-limit.login"))).register(router);
        new EmployeeHandler(employeeService).register(router);
        new CategoryHandler(categoryService).register(router);
        new ProductHandler(productService).register(router);
        new InventoryHandler(inventoryService).register(router);
        new CustomerHandler(customerService).register(router);
        new OrderHandler(orderService).register(router);
        new StaffOpsHandler(attendanceService, scheduleService).register(router);
        new ReportHandler(reportService).register(router);
        new ShopHandler(shopService, RateLimiter.parse(config.get("rate-limit.shop")),
                RateLimiter.parse(config.get("rate-limit.shop-orders"))).register(router);

        // ----- HTTP server -----
        int port = config.getInt("server.port");
        HttpServer httpServer = HttpServer.create(new InetSocketAddress(port), 0);
        httpServer.createContext("/api", router);
        httpServer.createContext("/swagger", BackendServer::serveSwagger);
        httpServer.setExecutor(Executors.newFixedThreadPool(16));
        httpServer.start();
        server = httpServer;

        System.out.println("=================================================");
        System.out.println(" Mon Staring API đang chạy: http://localhost:" + port + "/api");
        System.out.println(" Swagger UI:     http://localhost:" + port + "/swagger/");
        System.out.println(" CORS cho phép: " + origins);
        System.out.println("=================================================");
        return server;
    }

    private static Set<String> csv(String value) {
        return Arrays.stream(value.split(",")).map(String::trim).collect(Collectors.toSet());
    }

    /** /swagger/ → index.html (Swagger UI), /swagger/openapi.yaml → spec. Đọc từ resources/swagger. */
    private static void serveSwagger(HttpExchange ex) throws IOException {
        try (ex) {
            String path = ex.getRequestURI().getPath();
            if (path.equals("/swagger")) {           // cần dấu "/" cuối để index.html tải được openapi.yaml tương đối
                ex.getResponseHeaders().set("Location", "/swagger/");
                ex.sendResponseHeaders(302, -1);
                return;
            }
            String file = path.equals("/swagger/") ? "index.html" : path.substring("/swagger/".length());
            if (!file.equals("index.html") && !file.equals("openapi.yaml")) {  // chỉ 2 file, chặn path traversal
                ex.sendResponseHeaders(404, -1);
                return;
            }
            byte[] body;
            try (InputStream in = BackendServer.class.getResourceAsStream("/swagger/" + file)) {
                if (in == null) { ex.sendResponseHeaders(404, -1); return; }
                body = in.readAllBytes();
            }
            ex.getResponseHeaders().set("Content-Type",
                    file.endsWith(".html") ? "text/html; charset=utf-8" : "application/yaml; charset=utf-8");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
        }
    }

    /**
     * Dừng HTTP server (nếu đang chạy) và đóng toàn bộ kết nối trong {@link Database}.
     */
    public static synchronized void stop() {
        if (server != null) {
            server.stop(1);
            server = null;
        }
        Database.close();
    }
}
