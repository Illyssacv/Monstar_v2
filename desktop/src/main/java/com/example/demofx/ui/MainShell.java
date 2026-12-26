package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.LiveUpdates;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.model.Order;
import com.monstaring.model.Role;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Khung giao diện chính: Sidebar trái phân quyền theo Role + nội dung trung tâm.
 */
public class MainShell extends BorderPane {

    private static final String ORDERS_LABEL = "🧾  Hóa đơn";

    private final SessionContext session;
    private final Runnable onLogout;
    private final VBox navBox = new VBox(4);
    private final Map<String, Button> navButtons = new LinkedHashMap<>();
    private final Map<String, Supplier<Node>> routes = new LinkedHashMap<>();
    private final ScrollPane contentScroll = new ScrollPane();

    public MainShell(SessionContext session, Runnable onLogout) {
        this.session = session;
        this.onLogout = onLogout;

        setLeft(buildSidebar());

        contentScroll.setFitToWidth(true);
        contentScroll.setFitToHeight(true);
        contentScroll.getStyleClass().add("page-scroll");
        setCenter(contentScroll);

        if (session.can(Role.CASHIER)) {
            session.live().refresh(this, this::loadPendingCount, LiveUpdates.ORDERS);
            loadPendingCount();
        }

        // Điều hướng mặc định theo vai trò (giống LoginPage.jsx)
        Role role = session.user().role();
        if (role == Role.MANAGER) navigate("reports");
        else if (role == Role.CASHIER) navigate("pos");
        else navigate("products");
    }

    private VBox buildSidebar() {
        VBox sidebar = new VBox(6);
        sidebar.getStyleClass().add("sidebar");

        Label brand = Theme.brand("Mon Staring", "brand-label");

        addMenu("products", "📦  Sản phẩm", Role.ASSISTANT, () -> new ProductsView(session));
        addMenu("categories", "🏷  Danh mục", Role.MANAGER, () -> new CategoriesView(session));
        addMenu("inventory", "🏭  Kho hàng", Role.ASSISTANT, () -> new InventoryView(session));
        addMenu("pos", "🛒  Bán hàng (POS)", Role.CASHIER, () -> new PosView(session, () -> navigate("cash-shift")));
        addMenu("cash-shift", "💵  Ca thu ngân", Role.CASHIER, () -> new CashShiftView(session));
        addMenu("orders", ORDERS_LABEL, Role.CASHIER, () -> new OrdersView(session));
        addMenu("customers", "👥  Khách hàng", Role.CASHIER, () -> new CustomersView(session));
        addMenu("attendance", "⏱  Chấm công & Lịch", Role.ASSISTANT, () -> new AttendanceView(session));
        addMenu("employees", "🧑‍💼  Nhân viên", Role.MANAGER, () -> new EmployeesView(session));
        addMenu("reports", "📊  Báo cáo", Role.MANAGER, () -> new ReportsView(session));

        Region push = new Region();
        VBox.setVgrow(push, Priority.ALWAYS);

        VBox userBox = new VBox(4);
        userBox.getStyleClass().add("user-box");
        Label nameLbl = new Label(session.user().fullName());
        nameLbl.getStyleClass().add("user-name");
        nameLbl.setWrapText(true);
        Label roleLbl = new Label(SessionContext.roleLabel(session.user().role()));
        roleLbl.getStyleClass().add("user-role");

        Button logoutBtn = new Button("Đăng xuất");
        logoutBtn.getStyleClass().add("btn-sidebar-ghost");
        logoutBtn.setOnAction(e -> {
            logoutBtn.setDisable(true);
            FxAsync.runVoid(
                    () -> session.api().postNoContent("/auth/logout", null),
                    () -> {
                        session.clear();
                        onLogout.run();
                    },
                    err -> {
                        session.clear();
                        onLogout.run();
                    }
            );
        });

        VBox who = new VBox(nameLbl, roleLbl);
        HBox.setHgrow(who, Priority.ALWAYS);
        HBox userRow = new HBox(6, who, Theme.toggleButton());
        userRow.setAlignment(Pos.CENTER_LEFT);
        userBox.getChildren().addAll(userRow, logoutBtn);
        sidebar.getChildren().addAll(brand, navBox, push, userBox);
        return sidebar;
    }

    /** Số đơn online chờ xác nhận hiện ngay trên menu Hóa đơn, ở màn hình nào cũng thấy đơn mới. */
    private void loadPendingCount() {
        String query = ApiClient.qs(Map.of("from", LocalDate.EPOCH, "status", "PENDING"));
        FxAsync.run(
                () -> session.api().get("/orders" + query, new TypeReference<List<Order>>() {}),
                list -> navButtons.get("orders").setText(ORDERS_LABEL + (list.isEmpty() ? "" : "  (" + list.size() + " mới)")),
                null
        );
    }

    private void addMenu(String key, String label, Role minRole, Supplier<Node> factory) {
        if (!session.can(minRole)) return;
        Button btn = new Button(label);
        btn.getStyleClass().add("nav-btn");
        btn.setOnAction(e -> navigate(key));
        navButtons.put(key, btn);
        routes.put(key, factory);
        navBox.getChildren().add(btn);
    }

    /**
     * Chuyển vùng nội dung trung tâm sang màn hình tương ứng với khóa route.
     *
     * @param key khóa định tuyến (ví dụ {@code products}, {@code pos}, {@code orders}, {@code reports})
     */
    public void navigate(String key) {
        Supplier<Node> factory = routes.get(key);
        if (factory == null) {
            if (routes.isEmpty()) return;
            key = routes.keySet().iterator().next();
            factory = routes.get(key);
        }

        for (var entry : navButtons.entrySet()) {
            entry.getValue().getStyleClass().remove("nav-btn-active");
            if (entry.getKey().equals(key)) {
                entry.getValue().getStyleClass().add("nav-btn-active");
            }
        }

        Node view = factory.get();
        VBox wrapper = new VBox(view);
        wrapper.getStyleClass().add("content-pane");
        VBox.setVgrow(view, Priority.ALWAYS);
        contentScroll.setContent(wrapper);
    }
}
