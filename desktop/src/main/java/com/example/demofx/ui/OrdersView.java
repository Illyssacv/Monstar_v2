package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.LiveUpdates;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.dto.StatusRequest;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;
import com.monstaring.model.Role;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UC-07 Quản lý hóa đơn (Cashier+ xem & hủy; Manager xóa mềm).
 */
public class OrdersView extends VBox {

    private static final Map<String, String> STATUS_LABELS = Map.of(
            "PAID", "Đã thanh toán",
            "PENDING", "Chờ",
            "CANCELLED", "Đã hủy"
    );

    private final SessionContext session;
    private final Label banner = UiHelper.banner();
    private final DatePicker fromPicker = new DatePicker(LocalDate.now().withDayOfMonth(1));
    private final DatePicker toPicker = new DatePicker(LocalDate.now());
    private final ComboBox<String> statusCombo = new ComboBox<>();
    private final TextField queryField = new TextField();
    private final Button pendingBtn = UiHelper.ghostBtn("");
    private final TableView<Order> table = new TableView<>();
    private final VBox detailCard = new VBox(10);
    private boolean refreshing;

    public OrdersView(SessionContext session) {
        this.session = session;
        UiHelper.pad(this);

        statusCombo.getItems().addAll("", "PAID", "PENDING", "CANCELLED");
        statusCombo.setValue("");
        statusCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String s) {
                return (s == null || s.isEmpty()) ? "Mọi trạng thái" : STATUS_LABELS.getOrDefault(s, s);
            }

            @Override
            public String fromString(String s) {
                return s;
            }
        });

        queryField.setPromptText("Mã HĐ, tên/SĐT khách...");
        HBox.setHgrow(queryField, Priority.ALWAYS);
        queryField.setOnAction(e -> load());

        Button filterBtn = UiHelper.primaryBtn("Lọc");
        filterBtn.setOnAction(e -> load());

        HBox toolbar = new HBox(8, fromPicker, toPicker, statusCombo, queryField, filterBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        // Lọc "Chờ" thì hiện mọi đơn chờ bất kể ngày, để đơn từ tháng trước không bị bỏ sót
        statusCombo.valueProperty().addListener((obs, o, status) -> {
            fromPicker.setDisable("PENDING".equals(status));
            toPicker.setDisable("PENDING".equals(status));
        });
        pendingBtn.setOnAction(e -> {
            statusCombo.setValue("PENDING");
            queryField.clear();
            load();
        });
        pendingBtn.setVisible(false);

        buildTable();
        detailCard.getStyleClass().add("card");
        detailCard.setPrefWidth(390);
        detailCard.setMinWidth(350);
        showEmptyDetail();

        HBox split = new HBox(16, table, detailCard);
        HBox.setHgrow(table, Priority.ALWAYS);
        VBox.setVgrow(split, Priority.ALWAYS);

        getChildren().addAll(UiHelper.pageHeader("Hóa đơn", pendingBtn), toolbar, banner, split);
        load();
        session.live().refresh(this, this::load, LiveUpdates.ORDERS);
    }

    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Không có hóa đơn"));
        table.getColumns().add(UiHelper.textCol("Mã HĐ", Order::code, 140));
        table.getColumns().add(UiHelper.textCol("Thời gian", o -> FormatUtil.dateTime(o.createdAt()), 130));
        table.getColumns().add(UiHelper.textCol("Khách", o -> o.customerName() == null ? "Khách lẻ" : o.customerName(), 130));
        table.getColumns().add(UiHelper.textCol("Thu ngân", Order::employeeName, 130));
        table.getColumns().add(UiHelper.numCol("Thành tiền", o -> FormatUtil.money(o.finalAmount()), 110));

        TableColumn<Order, String> statusCol = new TableColumn<>("Trạng thái");
        statusCol.setPrefWidth(120);
        statusCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().status()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setGraphic(null);
                    return;
                }
                String cls = switch (status) {
                    case "PAID" -> "badge-ok";
                    case "CANCELLED" -> "badge-danger";
                    default -> "badge-neutral";
                };
                setGraphic(UiHelper.badge(STATUS_LABELS.getOrDefault(status, status), cls));
            }
        });
        table.getColumns().add(statusCol);

        table.getSelectionModel().selectedItemProperty().addListener((obs, o, selected) -> {
            if (selected != null && !refreshing) loadDetail(selected.id());
        });
    }

    private void showEmptyDetail() {
        detailCard.getChildren().setAll(
                UiHelper.sectionTitle("Chi tiết hóa đơn"),
                new Label("Chọn một hóa đơn bên trái để xem chi tiết.")
        );
    }

    private void loadDetail(int orderId) {
        FxAsync.run(
                () -> session.api().get("/orders/" + orderId, Order.class),
                this::renderDetail,
                err -> UiHelper.showError(banner, err)
        );
    }

    private void renderDetail(Order d) {
        detailCard.getChildren().clear();

        Label meta = new Label(FormatUtil.dateTime(d.createdAt())
                + " · " + d.paymentMethod()
                + " · " + STATUS_LABELS.getOrDefault(d.status(), d.status()));
        meta.getStyleClass().add("muted");
        meta.setWrapText(true);

        TableView<OrderItem> itemTable = new TableView<>();
        itemTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        itemTable.setPrefHeight(220);
        itemTable.getColumns().add(UiHelper.textCol("Sản phẩm", OrderItem::productName, 170));
        itemTable.getColumns().add(UiHelper.numCol("SL", i -> "x" + i.quantity(), 50));
        itemTable.getColumns().add(UiHelper.numCol("Thành tiền", i -> FormatUtil.money(i.subtotal()), 100));
        if (d.items() != null) {
            itemTable.setItems(FXCollections.observableArrayList(d.items()));
        }

        HBox rowTotal = new HBox(new Label("Tổng"), UiHelper.spacer(), new Label(FormatUtil.money(d.totalAmount())));
        HBox rowDiscount = new HBox(new Label("Giảm giá"), UiHelper.spacer(), new Label("-" + FormatUtil.money(d.discount())));
        Label finTitle = new Label("Thành tiền");
        finTitle.getStyleClass().add("total-big");
        Label finVal = new Label(FormatUtil.money(d.finalAmount()));
        finVal.getStyleClass().add("total-big");
        HBox rowFinal = new HBox(finTitle, UiHelper.spacer(), finVal);

        HBox actions = new HBox(8);
        // Đơn chờ là đơn khách đặt trên web: gọi xác nhận, giao hàng rồi hoàn tất hoặc hủy
        VBox delivery = new VBox(4);
        if ("PENDING".equals(d.status())) {
            loadDelivery(d.id(), delivery);
            Button completeBtn = UiHelper.primaryBtn("Đã giao, đã thu tiền");
            completeBtn.setOnAction(e -> completeOrder(d));
            Button cancelBtn = UiHelper.dangerBtn("Hủy đơn");
            cancelBtn.setOnAction(e -> cancelOrder(d));
            actions.getChildren().addAll(completeBtn, cancelBtn);
        }
        if ("PAID".equals(d.status())) {
            Button cancelBtn = UiHelper.dangerBtn("Hủy hóa đơn");
            cancelBtn.setOnAction(e -> cancelOrder(d));
            actions.getChildren().add(cancelBtn);
        }
        if (session.can(Role.MANAGER) && !"PENDING".equals(d.status())) {
            Button delBtn = UiHelper.ghostBtn("Xóa (ẩn)");
            delBtn.setOnAction(e -> deleteOrder(d));
            actions.getChildren().add(delBtn);
        }

        detailCard.getChildren().addAll(
                UiHelper.sectionTitle(d.code()),
                meta,
                delivery,
                itemTable,
                rowTotal,
                rowDiscount,
                rowFinal,
                actions
        );
    }

    private void loadDelivery(int orderId, VBox box) {
        FxAsync.run(
                () -> session.api().get("/online-orders/" + orderId, OnlineOrder.class),
                o -> {
                    Label name = new Label(o.recipientName() + " – " + o.phone());
                    name.setStyle("-fx-font-weight: bold;");
                    box.getChildren().addAll(name, new Label(o.address()));
                    if (o.expiresAt() != null) {
                        box.getChildren().add(new Label("Tự hủy lúc " + FormatUtil.dateTime(o.expiresAt()) + " nếu chưa hoàn tất"));
                    }
                    if (o.note() != null) box.getChildren().add(new Label("Khách ghi chú: " + o.note()));
                    box.getChildren().forEach(n -> {
                        ((Label) n).setWrapText(true);
                        ((Label) n).setMinHeight(USE_PREF_SIZE);
                    });
                },
                err -> UiHelper.showError(banner, "Không tải được thông tin giao hàng: " + err)
        );
    }

    private void completeOrder(Order o) {
        if (!UiHelper.confirm("Hoàn tất đơn", "Đã giao đơn " + o.code() + " và thu đủ "
                + FormatUtil.money(o.finalAmount()) + "?")) return;
        UiHelper.hideBanner(banner);
        FxAsync.run(
                () -> session.api().put("/orders/" + o.id() + "/status", new StatusRequest("PAID"), Order.class),
                updated -> {
                    UiHelper.showSuccess(banner, "Đã hoàn tất đơn " + updated.code());
                    renderDetail(updated);
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void cancelOrder(Order o) {
        if (!UiHelper.confirm("Hủy hóa đơn", "Hủy hóa đơn " + o.code() + "? Hàng sẽ được hoàn lại kho.")) return;
        UiHelper.hideBanner(banner);
        FxAsync.run(
                () -> session.api().put("/orders/" + o.id() + "/status", new StatusRequest("CANCELLED"), Order.class),
                updated -> {
                    UiHelper.showSuccess(banner, "Đã hủy hóa đơn " + updated.code() + " và hoàn kho.");
                    renderDetail(updated);
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void deleteOrder(Order o) {
        if (!UiHelper.confirm("Xóa hóa đơn", "Xóa (ẩn) hóa đơn " + o.code() + "?")) return;
        UiHelper.hideBanner(banner);
        FxAsync.runVoid(
                () -> session.api().delete("/orders/" + o.id()),
                () -> {
                    UiHelper.showSuccess(banner, "Đã xóa hóa đơn " + o.code());
                    showEmptyDetail();
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void load() {
        loadPendingCount();
        if ("PENDING".equals(statusCombo.getValue())) {
            loadOrders(LocalDate.EPOCH, LocalDate.now());
        } else {
            loadOrders(fromPicker.getValue(), toPicker.getValue());
        }
    }

    private void loadPendingCount() {
        String query = ApiClient.qs(Map.of("from", LocalDate.EPOCH, "status", "PENDING"));
        FxAsync.run(
                () -> session.api().get("/orders" + query, new TypeReference<List<Order>>() {}),
                list -> {
                    pendingBtn.setText(list.size() + " đơn online chờ xử lý");
                    pendingBtn.setVisible(!list.isEmpty());
                },
                err -> pendingBtn.setVisible(false)   // lỗi kết nối đã được báo khi tải danh sách
        );
    }

    /** Thay danh sách nhưng giữ dòng đang chọn; chi tiết chỉ tải lại nếu chính hóa đơn đó vừa đổi. */
    private void showOrders(List<Order> list) {
        if (list.equals(table.getItems())) return;
        Order selected = table.getSelectionModel().getSelectedItem();
        refreshing = true;
        table.getItems().setAll(list);
        table.getSelectionModel().clearSelection();
        if (selected != null) {
            list.stream().filter(o -> o.id().equals(selected.id())).findFirst().ifPresent(o -> {
                table.getSelectionModel().select(o);
                if (!o.equals(selected)) loadDetail(o.id());
            });
        }
        refreshing = false;
    }

    private void loadOrders(LocalDate from, LocalDate to) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("from", FormatUtil.isoDate(from));
        params.put("to", FormatUtil.isoDate(to));
        params.put("status", statusCombo.getValue());
        params.put("q", queryField.getText());

        FxAsync.run(
                () -> session.api().get("/orders" + ApiClient.qs(params), new TypeReference<List<Order>>() {}),
                this::showOrders,
                err -> UiHelper.showError(banner, err)
        );
    }
}
