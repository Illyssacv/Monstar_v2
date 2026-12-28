package com.example.demofx.ui;

import com.example.demofx.api.FormatUtil;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.CloseShiftRequest;
import com.monstaring.dto.ReturnRequest;
import com.monstaring.model.CashShift;
import com.monstaring.model.Customer;
import com.monstaring.model.CustomerHistory;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;
import com.monstaring.model.OrderStatus;
import com.monstaring.model.PaymentQr;
import com.monstaring.model.PointEntry;
import javafx.geometry.Pos;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Hộp thoại về tiền: mã VietQR, trả hàng, chốt ca. */
final class PaymentDialogs {

    private PaymentDialogs() {}

    /** Hiện mã cho khách quét. {@code confirm}: có nút "Đã nhận tiền", trả về true khi thu ngân bấm nút đó. */
    static boolean showQr(PaymentQr qr, boolean confirm) {
        ImageView image = new ImageView(new Image(new ByteArrayInputStream(qr.image())));
        image.setFitWidth(280);
        image.setPreserveRatio(true);
        image.setSmooth(false);
        Label amount = new Label(FormatUtil.money(qr.amount()));
        amount.getStyleClass().add("total-big");
        VBox box = new VBox(8, image, amount, new Label(qr.bankName() + " · " + qr.accountNumber()));
        if (!qr.accountName().isBlank()) box.getChildren().add(new Label(qr.accountName()));
        box.getChildren().add(new Label("Nội dung: " + qr.code()));
        if (confirm) box.getChildren().add(new Label("Kiểm tra tiền đã vào tài khoản rồi mới bấm \"Đã nhận tiền\"."));
        box.setAlignment(Pos.CENTER);

        ButtonType paid = new ButtonType("Đã nhận tiền", ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> dialog = dialog("Khách quét mã để chuyển khoản", box);
        if (confirm) dialog.getDialogPane().getButtonTypes().add(paid);
        dialog.getDialogPane().getButtonTypes().add(new ButtonType(confirm ? "Quay lại" : "Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
        return dialog.showAndWait().filter(b -> b == paid).isPresent();
    }

    static Optional<ReturnRequest> askReturn(Order order) {
        Map<Integer, Integer> quantities = new LinkedHashMap<>();
        Label refund = new Label(FormatUtil.money(BigDecimal.ZERO));
        refund.getStyleClass().add("total-big");
        Label pointsBack = new Label("Khách được trả lại 0 điểm đã đổi.");
        pointsBack.setVisible(order.pointsUsed() > 0);
        pointsBack.setManaged(order.pointsUsed() > 0);
        VBox box = new VBox(10);
        ButtonType ok = new ButtonType("Trả hàng và hoàn tiền", ButtonBar.ButtonData.OK_DONE);
        Dialog<ReturnRequest> dialog = dialog("Trả hàng " + order.code(), box);
        dialog.getDialogPane().getButtonTypes().addAll(ok, new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.getDialogPane().lookupButton(ok).setDisable(true);

        for (OrderItem i : order.items()) {
            int left = i.quantity() - i.returnedQuantity();
            if (left == 0) continue;
            Spinner<Integer> count = new Spinner<>(0, left, 0);
            count.setPrefWidth(80);
            count.valueProperty().addListener((obs, o, n) -> {
                if (n == 0) quantities.remove(i.productId());
                else quantities.put(i.productId(), n);
                refund.setText(FormatUtil.money(order.refundFor(quantities)));
                pointsBack.setText("Khách được trả lại " + order.pointsBackFor(quantities) + " điểm đã đổi.");
                dialog.getDialogPane().lookupButton(ok).setDisable(quantities.isEmpty());
            });
            Label name = new Label(i.productName() + "\n" + FormatUtil.money(i.unitPrice()) + " · còn " + left + " món chưa trả");
            HBox row = new HBox(10, name, UiHelper.spacer(), count);
            row.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(row);
        }
        ComboBox<String> method = new ComboBox<>();
        method.getItems().addAll("CASH", "TRANSFER");
        method.setValue("CASH".equals(order.paymentMethod()) ? "CASH" : "TRANSFER");
        method.setConverter(new StringConverter<>() {
            @Override public String toString(String s) { return FormatUtil.refundLabel(s); }
            @Override public String fromString(String s) { return s; }
        });
        TextField reason = new TextField();
        HBox total = new HBox(new Label("Hoàn khách"), UiHelper.spacer(), refund);
        total.setAlignment(Pos.CENTER_LEFT);
        Label hint = new Label("Hàng được cộng lại vào kho. Món hỏng thì xuất kho ở màn hình Kho hàng.");
        hint.getStyleClass().add("muted");
        hint.setWrapText(true);
        hint.setPrefWidth(420);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        box.getChildren().addAll(UiHelper.field("Hoàn tiền bằng", method), UiHelper.field("Lý do", reason), total, pointsBack, hint);

        dialog.setResultConverter(b -> b != ok ? null : new ReturnRequest(
                quantities.entrySet().stream().map(e -> new CheckoutRequest.Line(e.getKey(), e.getValue())).toList(),
                method.getValue(), reason.getText().isBlank() ? null : reason.getText().trim(), UUID.randomUUID().toString()));
        return dialog.showAndWait();
    }

    /** Hạng, hóa đơn và lịch sử điểm của một khách. */
    static void showHistory(Customer c, CustomerHistory history) {
        Label summary = new Label("Hạng " + c.tier() + ", đã mua " + FormatUtil.money(c.totalSpent()) + ", còn " + c.loyaltyPoints() + " điểm.");

        TableView<Order> orders = new TableView<>();
        orders.setPlaceholder(new Label("Chưa mua lần nào"));
        orders.getColumns().add(UiHelper.textCol("Mã HĐ", Order::code, 170));
        orders.getColumns().add(UiHelper.textCol("Thời gian", o -> FormatUtil.dateTime(o.createdAt()), 140));
        orders.getColumns().add(UiHelper.numCol("Thành tiền", o -> FormatUtil.money(o.finalAmount().subtract(o.refundedAmount())), 120));
        orders.getColumns().add(UiHelper.textCol("Trạng thái", o -> OrderStatus.labelOf(o.status()), 130));
        orders.getItems().setAll(history.orders());

        TableView<PointEntry> points = new TableView<>();
        points.setPlaceholder(new Label("Điểm chưa thay đổi lần nào"));
        points.getColumns().add(UiHelper.textCol("Thời gian", p -> FormatUtil.dateTime(p.at()), 140));
        points.getColumns().add(UiHelper.textCol("Lý do", p -> p.reason() + (p.orderCode() == null ? "" : " (" + p.orderCode() + ")"), 330));
        points.getColumns().add(UiHelper.numCol("Thay đổi", p -> (p.change() > 0 ? "+" : "") + p.change(), 80));
        points.getColumns().add(UiHelper.numCol("Còn", p -> String.valueOf(p.balance()), 70));
        points.getItems().setAll(history.points());

        orders.setPrefHeight(210);
        points.setPrefHeight(210);
        Dialog<Void> dialog = dialog(c.fullName(), new VBox(10, summary, UiHelper.sectionTitle("Hóa đơn"), orders, UiHelper.sectionTitle("Điểm"), points));
        dialog.getDialogPane().setPrefWidth(680);
        dialog.getDialogPane().getButtonTypes().add(new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.showAndWait();
    }

    static Optional<CloseShiftRequest> askClose(CashShift shift) {
        TextField counted = new TextField(), note = new TextField();
        Label difference = new Label("—");
        difference.getStyleClass().add("total-big");
        HBox expected = new HBox(new Label("Phải có"), UiHelper.spacer(), new Label(FormatUtil.money(shift.expectedCash())));
        HBox result = new HBox(new Label("Chênh lệch"), UiHelper.spacer(), difference);
        result.setAlignment(Pos.CENTER_LEFT);

        ButtonType ok = new ButtonType("Chốt ca", ButtonBar.ButtonData.OK_DONE);
        Dialog<CloseShiftRequest> dialog = dialog("Chốt ca của " + shift.employeeName(), new VBox(10,
                UiHelper.field("Tiền mặt đếm được trong ngăn (đ)", counted),
                UiHelper.field("Ghi chú (lý do chênh lệch, tiền đã lấy ra khỏi ngăn...)", note), expected, result));
        dialog.getDialogPane().getButtonTypes().addAll(ok, new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.getDialogPane().lookupButton(ok).setDisable(true);
        counted.textProperty().addListener((obs, o, text) -> {
            BigDecimal cash = FormatUtil.parseMoney(text);
            difference.setText(cash == null ? "—" : FormatUtil.difference(cash.subtract(shift.expectedCash())));
            dialog.getDialogPane().lookupButton(ok).setDisable(cash == null);
        });
        dialog.setResultConverter(b -> b != ok ? null : new CloseShiftRequest(FormatUtil.parseMoney(counted.getText()),
                note.getText().isBlank() ? null : note.getText().trim()));
        return dialog.showAndWait();
    }

    private static <T> Dialog<T> dialog(String title, VBox content) {
        Dialog<T> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(460);
        Theme.apply(dialog.getDialogPane());
        return dialog;
    }
}
