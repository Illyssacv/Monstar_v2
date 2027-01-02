package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.LiveUpdates;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.dto.ReturnRequest;
import com.monstaring.dto.StatusRequest;
import com.monstaring.dto.UpdateRequest;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;
import com.monstaring.model.OrderReturn;
import com.monstaring.model.OrderStatus;
import com.monstaring.model.ServiceLine;
import com.monstaring.model.OrderUpdate;
import com.monstaring.model.PaymentQr;
import com.monstaring.model.Role;
import com.monstaring.model.Shipment;
import com.monstaring.model.ShopInfo;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * UC-07 Quản lý hóa đơn (Cashier+ xem & hủy; Manager xóa mềm).
 */
public class OrdersView extends VBox {

    private static final String[] CANCEL_REASONS = {
            "Không liên lạc được khách", "Khách đổi ý", "Hết hàng", "Ngoài khu vực giao hàng", "Khách không nhận hàng"
    };

    private static final String[] CARRIERS = {
            "Cửa hàng tự giao", "GHTK", "Shopee Express", "GHN", "Viettel Post", "J&T Express", "VNPost", "Ahamove", "Grab"
    };
    private static final String[] PROGRESS = {
            "Đã lấy hàng", "Đang trên đường giao", "Sắp tới nơi, bạn để ý điện thoại nhé",
            "Chưa gặp được bạn, cửa hàng sẽ giao lại"
    };

    private final SessionContext session;
    private final Label banner = UiHelper.banner();
    private final DatePicker fromPicker = new DatePicker(LocalDate.now().withDayOfMonth(1));
    private final DatePicker toPicker = new DatePicker(LocalDate.now());
    private final ComboBox<String> statusCombo = new ComboBox<>();
    private final TextField queryField = new TextField();
    private final Button openBtn = UiHelper.ghostBtn("");
    private final TableView<Order> table = new TableView<>();
    private final VBox detailCard = new VBox(10);
    private boolean refreshing;
    private ShopInfo shop;      // null khi chưa tải xong

    public OrdersView(SessionContext session) {
        this.session = session;
        UiHelper.pad(this);

        statusCombo.getItems().addAll("", OrderStatus.OPEN);
        for (OrderStatus status : OrderStatus.values()) statusCombo.getItems().add(status.name());
        statusCombo.setValue("");
        statusCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String s) {
                if (OrderStatus.OPEN.equals(s)) return "Đơn chưa xong";
                return (s == null || s.isEmpty()) ? "Mọi trạng thái" : OrderStatus.labelOf(s);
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
        filterBtn.setMinWidth(USE_PREF_SIZE);

        HBox toolbar = new HBox(8, fromPicker, toPicker, statusCombo, queryField, filterBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        // Lọc đơn chưa xong thì hiện hết bất kể ngày, để đơn từ tháng trước không bị bỏ sót
        statusCombo.valueProperty().addListener((obs, o, status) -> {
            fromPicker.setDisable(ignoresDates());
            toPicker.setDisable(ignoresDates());
        });
        openBtn.setOnAction(e -> {
            statusCombo.setValue(OrderStatus.OPEN);
            queryField.clear();
            load();
        });
        openBtn.setVisible(false);

        buildTable();
        detailCard.getStyleClass().add("card");
        detailCard.setPrefWidth(390);
        detailCard.setMinWidth(350);
        showEmptyDetail();

        HBox split = new HBox(16, table, detailCard);
        HBox.setHgrow(table, Priority.ALWAYS);
        VBox.setVgrow(split, Priority.ALWAYS);

        getChildren().addAll(UiHelper.pageHeader("Hóa đơn", openBtn), toolbar, banner, split);
        FxAsync.run(() -> session.api().get("/shop-info", ShopInfo.class), info -> shop = info, err -> UiHelper.showError(banner, err));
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
                setGraphic(UiHelper.badge(OrderStatus.labelOf(status), cls));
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
                + " · " + FormatUtil.paymentLabel(d.paymentMethod())
                + " · " + OrderStatus.labelOf(d.status()));
        meta.getStyleClass().add("muted");
        meta.setWrapText(true);

        TableView<OrderItem> itemTable = new TableView<>();
        itemTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        itemTable.setPrefHeight(220);
        itemTable.getColumns().add(UiHelper.textCol("Sản phẩm, dịch vụ", OrderItem::productName, 170));
        itemTable.getColumns().add(UiHelper.numCol("SL", i -> "x" + i.quantity() + (i.returnedQuantity() > 0 ? " (trả " + i.returnedQuantity() + ")" : ""), 80));
        itemTable.getColumns().add(UiHelper.numCol("Thành tiền", i -> FormatUtil.money(i.subtotal()), 100));
        if (d.items() != null) {
            List<OrderItem> rows = new ArrayList<>(d.items());
            // Dịch vụ thú cưng chỉ để xem ở đây; đặt lịch và tính tiền dịch vụ làm trên web nhân viên
            for (ServiceLine s : d.services()) {
                rows.add(new OrderItem(null, s.name() + (s.petName() == null ? "" : " (" + s.petName() + ")"), s.quantity(), s.unitPrice(), s.subtotal(), 0));
            }
            itemTable.setItems(FXCollections.observableArrayList(rows));
        }

        HBox rowTotal = new HBox(new Label("Tổng"), UiHelper.spacer(), new Label(FormatUtil.money(d.totalAmount())));
        VBox rowDiscount = new VBox(4);
        FormatUtil.discounts(d).forEach((label, amount) -> rowDiscount.getChildren().add(
                new HBox(new Label(label), UiHelper.spacer(), new Label("-" + FormatUtil.money(amount)))));
        HBox rowShipping = new HBox(new Label("Phí giao hàng"), UiHelper.spacer(), new Label(FormatUtil.money(d.shippingFee())));
        rowShipping.setVisible(d.online());
        rowShipping.setManaged(d.online());
        Label finTitle = new Label("Thành tiền");
        finTitle.getStyleClass().add("total-big");
        Label finVal = new Label(FormatUtil.money(d.finalAmount()));
        finVal.getStyleClass().add("total-big");
        HBox rowFinal = new HBox(finTitle, UiHelper.spacer(), finVal);

        VBox returns = new VBox(4);
        if (d.pointsEarned() > 0) {
            returns.getChildren().add(new HBox(new Label("Điểm khách tích được"), UiHelper.spacer(), new Label(String.valueOf(d.pointsEarned()))));
        }
        if (d.refundedAmount().signum() > 0) {
            returns.getChildren().add(new HBox(new Label("Đã hoàn khách"), UiHelper.spacer(), new Label("-" + FormatUtil.money(d.refundedAmount()))));
        }
        for (OrderReturn r : d.returns()) {
            Label l = new Label(FormatUtil.dateTime(r.createdAt()) + ": khách trả "
                    + r.items().stream().map(i -> i.quantity() + " × " + i.productName()).collect(Collectors.joining(", "))
                    + ", hoàn " + FormatUtil.money(r.refundAmount()) + " " + FormatUtil.refundLabel(r.refundMethod()).toLowerCase()
                    + (r.reason() == null ? "" : " (" + r.reason() + ")"));
            l.getStyleClass().add("muted");
            l.setWrapText(true);
            l.setMinHeight(USE_PREF_SIZE);
            returns.getChildren().add(l);
        }

        HBox tools = new HBox(8);
        Button printBtn = UiHelper.smallGhostBtn(OrderStatus.isOpen(d.status()) ? "In phiếu giao hàng" : "In hóa đơn");
        printBtn.setOnAction(e -> print(d));
        tools.getChildren().add(printBtn);
        if ("PAID".equals(d.status()) && d.items().stream().anyMatch(i -> i.returnedQuantity() < i.quantity())) {
            Button returnBtn = UiHelper.smallGhostBtn("Trả hàng");
            returnBtn.setOnAction(e -> returnItems(d));
            tools.getChildren().add(returnBtn);
        }
        if (needsTransfer(d)) {
            Button qrBtn = UiHelper.smallGhostBtn("Mã chuyển khoản");
            qrBtn.setOnAction(e -> FxAsync.run(() -> session.api().get("/orders/" + d.id() + "/qr", PaymentQr.class),
                    qr -> PaymentDialogs.showQr(qr, false), err -> UiHelper.showError(banner, err)));
            tools.getChildren().add(qrBtn);
        }

        HBox actions = new HBox(8);
        VBox delivery = new VBox(4);
        HBox deliveryActions = new HBox(8);
        if (d.online()) loadDelivery(d.id(), delivery);
        // Đơn khách đặt trên web: gọi xác nhận → giao hàng → thu tiền, hoặc hủy kèm lý do
        switch (OrderStatus.valueOf(d.status())) {
            case PENDING -> actions.getChildren().add(stepButton(d, OrderStatus.CONFIRMED, "Xác nhận đơn"));
            case CONFIRMED -> actions.getChildren().add(startDeliveryButton(d));
            case SHIPPING -> actions.getChildren().add(stepButton(d, OrderStatus.PAID, "Đã giao, đã thu tiền"));
            default -> { }
        }
        if ("SHIPPING".equals(d.status())) {
            Button updateBtn = UiHelper.smallGhostBtn("Cập nhật tiến độ");
            updateBtn.setOnAction(e -> addUpdate(d));
            deliveryActions.getChildren().add(updateBtn);
        }
        if (!"CANCELLED".equals(d.status())) {
            Button cancelBtn = UiHelper.dangerBtn(d.online() ? "Hủy đơn" : "Hủy hóa đơn");
            cancelBtn.setOnAction(e -> cancelOrder(d));
            actions.getChildren().add(cancelBtn);
        }
        if (session.can(Role.MANAGER) && !OrderStatus.isOpen(d.status())) {
            Button delBtn = UiHelper.ghostBtn("Xóa (ẩn)");
            delBtn.setOnAction(e -> deleteOrder(d));
            actions.getChildren().add(delBtn);
        }

        detailCard.getChildren().addAll(
                UiHelper.sectionTitle(d.code()),
                meta,
                delivery,
                deliveryActions,
                itemTable,
                rowTotal,
                rowDiscount,
                rowShipping,
                rowFinal,
                returns,
                tools,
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
                        box.getChildren().add(new Label("Tự hủy lúc " + FormatUtil.dateTime(o.expiresAt()) + " nếu chưa xác nhận"));
                    }
                    if (o.cancelReason() != null) box.getChildren().add(new Label("Lý do hủy: " + o.cancelReason()));
                    if (o.note() != null) box.getChildren().add(new Label("Khách ghi chú: " + o.note()));
                    if (o.shipment() != null) {
                        Shipment s = o.shipment();
                        box.getChildren().add(new Label("Người giao: " + Stream.of(s.carrier(), s.phone(), s.trackingCode())
                                .filter(Objects::nonNull).collect(Collectors.joining(" – "))));
                    }
                    if (o.attention() != null) {
                        Label warn = new Label("Cần xử lý: " + o.attention());
                        warn.getStyleClass().add("text-danger");
                        box.getChildren().add(warn);
                    }
                    for (OrderUpdate u : o.updates().stream().limit(3).toList()) {    // mới nhất trước, đủ chỗ cho 3 mốc
                        box.getChildren().add(new Label("• " + FormatUtil.dateTime(u.at()) + "  " + u.message()));
                    }
                    box.getChildren().forEach(n -> {
                        if (!(n instanceof Label l)) return;
                        l.setWrapText(true);
                        l.setMinHeight(USE_PREF_SIZE);
                    });
                },
                err -> UiHelper.showError(banner, "Không tải được thông tin giao hàng: " + err)
        );
    }

    private Button stepButton(Order o, OrderStatus next, String text) {
        Button btn = UiHelper.primaryBtn(text);
        btn.setOnAction(e -> {
            // Chỉ hỏi lại ở bước thu tiền; các bước trước làm liền tay
            if (next == OrderStatus.PAID && !UiHelper.confirm("Hoàn tất đơn", "Đã giao đơn " + o.code() + " và thu đủ "
                    + FormatUtil.money(o.finalAmount()) + "?")) return;
            changeStatus(o, next, null, "Đơn " + o.code() + ": " + next.label().toLowerCase());
        });
        return btn;
    }

    /** Hỏi ai giao rồi mới chuyển sang Đang giao. Số điện thoại và link vận đơn nhập ở web nhân viên. */
    private Button startDeliveryButton(Order o) {
        Button btn = UiHelper.primaryBtn("Bắt đầu giao");
        btn.setOnAction(e -> UiHelper.askShipment("Giao đơn " + o.code(), CARRIERS).ifPresent(answer -> {
            UiHelper.hideBanner(banner);
            FxAsync.run(
                    () -> session.api().put("/online-orders/" + o.id() + "/shipment",
                            new Shipment(answer[0], null, answer[1], null), OnlineOrder.class),
                    saved -> changeStatus(o, OrderStatus.SHIPPING, null, "Đơn " + o.code() + ": đang giao"),
                    err -> UiHelper.showError(banner, err)
            );
        }));
        return btn;
    }

    private void addUpdate(Order o) {
        UiHelper.askText("Cập nhật tiến độ " + o.code(), "Khách sẽ thấy mốc này trên trang đơn hàng.", "Thêm", "Đóng", PROGRESS)
                .ifPresent(message -> FxAsync.run(
                        () -> session.api().post("/online-orders/" + o.id() + "/updates", new UpdateRequest(message), OnlineOrder.class),
                        saved -> loadDetail(o.id()),
                        err -> UiHelper.showError(banner, err)
                ));
    }

    private void cancelOrder(Order o) {
        String done = "Đã hủy hóa đơn " + o.code() + " và hoàn kho.";
        if (o.online()) {
            UiHelper.askText("Hủy đơn " + o.code(), "Lý do hủy (khách xem được). Hàng sẽ được hoàn lại kho.",
                    "Hủy đơn", "Không hủy", CANCEL_REASONS).ifPresent(reason -> changeStatus(o, OrderStatus.CANCELLED, reason, done));
        } else if (UiHelper.confirm("Hủy hóa đơn", "Hủy hóa đơn " + o.code() + ", hoàn lại khách "
                + FormatUtil.money(o.finalAmount().subtract(o.refundedAmount())) + "? Hàng sẽ được hoàn lại kho.")) {
            changeStatus(o, OrderStatus.CANCELLED, null, done);
        }
    }

    private boolean needsTransfer(Order o) {
        return shop != null && shop.qrEnabled() && "QR".equals(o.paymentMethod()) && OrderStatus.isOpen(o.status());
    }

    /** Đơn online thì in kèm người nhận, còn chờ chuyển khoản thì kèm mã QR để khách quét khi nhận hàng. */
    private void print(Order o) {
        UiHelper.hideBanner(banner);
        if (shop == null) {
            UiHelper.showError(banner, "Chưa tải được thông tin cửa hàng, hãy mở lại màn hình này");
            return;
        }
        FxAsync.run(() -> new Object[]{
                        o.online() ? session.api().get("/online-orders/" + o.id(), OnlineOrder.class) : null,
                        needsTransfer(o) ? session.api().get("/orders/" + o.id() + "/qr", PaymentQr.class) : null},
                extra -> {
                    try {
                        String printer = ReceiptPrinter.print(o, (OnlineOrder) extra[0], (PaymentQr) extra[1], shop);
                        UiHelper.showSuccess(banner, "Đã gửi " + o.code() + " tới " + printer);
                    } catch (IllegalStateException e) {
                        UiHelper.showError(banner, e.getMessage());
                    }
                },
                err -> UiHelper.showError(banner, err));
    }

    private void returnItems(Order o) {
        PaymentDialogs.askReturn(o).ifPresent(request -> sendReturn(o, request));
    }

    private void sendReturn(Order o, ReturnRequest request) {
        UiHelper.hideBanner(banner);
        FxAsync.run(() -> session.api().post("/orders/" + o.id() + "/returns", request, Order.class),
                updated -> {
                    UiHelper.showSuccess(banner, "Đã nhận hàng trả của " + o.code() + ", hoàn khách "
                            + FormatUtil.money(updated.refundedAmount().subtract(o.refundedAmount())));
                    renderDetail(updated);
                    load();
                },
                err -> {
                    // Mạng rớt giữa chừng thì chưa biết đã trả hay chưa: tải lại để thu ngân thấy đúng trước khi làm lại
                    UiHelper.showError(banner, err);
                    loadDetail(o.id());
                });
    }

    private void changeStatus(Order o, OrderStatus next, String reason, String done) {
        UiHelper.hideBanner(banner);
        FxAsync.run(
                () -> session.api().put("/orders/" + o.id() + "/status", new StatusRequest(next.name(), reason), Order.class),
                updated -> {
                    UiHelper.showSuccess(banner, done);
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
        loadOpenCount();
        if (ignoresDates()) {
            loadOrders(LocalDate.EPOCH, LocalDate.now());
        } else {
            loadOrders(fromPicker.getValue(), toPicker.getValue());
        }
    }

    private boolean ignoresDates() {
        String status = statusCombo.getValue();
        return OrderStatus.OPEN.equals(status) || (status != null && !status.isEmpty() && OrderStatus.isOpen(status));
    }

    private void loadOpenCount() {
        String query = ApiClient.qs(Map.of("from", LocalDate.EPOCH, "status", OrderStatus.OPEN));
        FxAsync.run(
                () -> session.api().get("/orders" + query, new TypeReference<List<Order>>() {}),
                list -> {
                    openBtn.setText(list.size() + " đơn online chưa xong");
                    openBtn.setVisible(!list.isEmpty());
                },
                err -> openBtn.setVisible(false)   // lỗi kết nối đã được báo khi tải danh sách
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
