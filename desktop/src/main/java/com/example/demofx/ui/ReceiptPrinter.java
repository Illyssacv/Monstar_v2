package com.example.demofx.ui;

import com.monstaring.log.Log;
import com.example.demofx.api.FormatUtil;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.Order;
import com.monstaring.model.OrderItem;
import com.monstaring.model.OrderStatus;
import com.monstaring.model.ServiceLine;
import com.monstaring.model.PaymentQr;
import com.monstaring.model.ShopInfo;
import javafx.geometry.Pos;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;

/** In hóa đơn thẳng ra máy in mặc định của máy tính, không hỏi lại. */
public final class ReceiptPrinter {

    private static final Log log = Log.of(ReceiptPrinter.class);

    private static final double POINTS_PER_MM = 72 / 25.4;
    private static final double MARGIN_MM = 4;      // phần mép đầu in nhiệt không in tới

    private ReceiptPrinter() {}

    /**
     * @param delivery thông tin người nhận nếu là đơn online, hoặc null
     * @param qr       mã để khách chuyển khoản khi nhận hàng, hoặc null
     * @return tên máy in đã nhận
     * @throws IllegalStateException kèm câu báo lỗi cho người dùng nếu không in được
     */
    public static String print(Order order, OnlineOrder delivery, PaymentQr qr, ShopInfo shop) {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            log.warn("Không in được {}: máy tính chưa có máy in", order.code());
            throw new IllegalStateException("Không tìm thấy máy in. Cài máy in nhiệt làm máy in mặc định rồi thử lại.");
        }
        job.getJobSettings().setJobName(order.code());
        Printer printer = job.getPrinter();
        PageLayout page = printer.createPageLayout(job.getJobSettings().getPageLayout().getPaper(), PageOrientation.PORTRAIT,
                Printer.MarginType.HARDWARE_MINIMUM);
        Region receipt = build(order, delivery, qr, shop, page.getPrintableWidth());

        // Giấy ngắn hơn hóa đơn thì in tiếp sang trang sau
        double pageHeight = page.getPrintableHeight();
        Pane window = new Pane(receipt);
        window.setClip(new Rectangle(page.getPrintableWidth(), pageHeight));
        boolean ok = true;
        for (double y = 0; ok && y < receipt.getHeight(); y += pageHeight) {
            receipt.setLayoutY(-y);
            ok = job.printPage(page, window);
        }
        boolean printed = ok && job.endJob();
        if (!printed) {
            log.error("Máy in {} không nhận hóa đơn {}", printer.getName(), order.code());
            throw new IllegalStateException("Máy in " + printer.getName() + " không nhận hóa đơn, hãy kiểm tra máy in.");
        }
        log.info("Đã gửi hóa đơn {} tới máy in {}", order.code(), printer.getName());
        return printer.getName();
    }

    /** Dựng hóa đơn đúng khổ giấy và tính xong kích thước. Đơn vị là point (1/72 inch) như khi in. */
    static Region build(Order o, OnlineOrder delivery, PaymentQr qr, ShopInfo shop, double maxWidth) {
        double width = Math.min(maxWidth, (shop.receiptWidthMm() - 2 * MARGIN_MM) * POINTS_PER_MM);
        VBox box = new VBox(2);
        box.setMinWidth(width);
        box.setMaxWidth(width);
        box.setStyle("-fx-background-color: white; -fx-font-size: 9px;");

        boolean unpaid = OrderStatus.isOpen(o.status());
        box.getChildren().add(center(shop.name(), "-fx-font-size: 13px; -fx-font-weight: bold;"));
        if (!shop.address().isBlank()) box.getChildren().add(center(shop.address(), ""));
        if (!shop.phone().isBlank()) box.getChildren().add(center("ĐT: " + shop.phone(), ""));
        box.getChildren().add(center(unpaid ? "Phiếu giao hàng" : "Hóa đơn bán hàng", "-fx-font-size: 12px; -fx-font-weight: bold; -fx-padding: 5 0 5 0;"));

        box.getChildren().addAll(text("Số: " + o.code()), text("Ngày: " + FormatUtil.dateTime(o.createdAt())));
        if (delivery == null) {
            box.getChildren().add(text("Thu ngân: " + o.employeeName()));
            if (o.customerName() != null) box.getChildren().add(text("Khách hàng: " + o.customerName()));
            if (o.pointsEarned() > 0) box.getChildren().add(text("Điểm tích được: " + o.pointsEarned()));
        } else {
            box.getChildren().addAll(text("Người nhận: " + delivery.recipientName()), text("SĐT: " + delivery.phone()),
                    text("Địa chỉ: " + delivery.address()));
        }
        box.getChildren().addAll(text("Thanh toán: " + FormatUtil.paymentLabel(o.paymentMethod())), line(width));

        for (OrderItem i : o.items()) {
            box.getChildren().addAll(text(i.productName()),
                    row(i.quantity() + " × " + FormatUtil.money(i.unitPrice()), FormatUtil.money(i.subtotal())));
            if (i.returnedQuantity() > 0) box.getChildren().add(text("Đã trả lại " + i.returnedQuantity()));
        }
        for (ServiceLine s : o.services()) {
            box.getChildren().addAll(text(s.name() + (s.petName() == null ? "" : " (" + s.petName() + ")")),
                    row(s.quantity() + " × " + FormatUtil.money(s.unitPrice()), FormatUtil.money(s.subtotal())));
        }
        box.getChildren().addAll(line(width), row(o.services().isEmpty() ? "Tiền hàng" : "Tổng", FormatUtil.money(o.totalAmount())));
        FormatUtil.discounts(o).forEach((label, amount) -> box.getChildren().add(row(label, "-" + FormatUtil.money(amount))));
        if (o.shippingFee().signum() > 0) box.getChildren().add(row("Phí giao hàng", FormatUtil.money(o.shippingFee())));
        if (o.refundedAmount().signum() > 0) box.getChildren().add(row("Đã hoàn trả", "-" + FormatUtil.money(o.refundedAmount())));
        BigDecimal total = o.finalAmount().subtract(o.refundedAmount());
        HBox totalRow = row(unpaid ? "Cần thu" : "Khách trả", FormatUtil.money(total));
        totalRow.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 4 0 4 0;");
        box.getChildren().add(totalRow);
        if (o.note() != null) box.getChildren().add(text("Ghi chú: " + o.note()));

        if (qr != null) {
            ImageView image = new ImageView(new Image(new ByteArrayInputStream(qr.image())));
            image.setFitWidth(38 * POINTS_PER_MM);
            image.setPreserveRatio(true);
            image.setSmooth(false);
            VBox qrBox = new VBox(2, image, center(qr.bankName() + " " + qr.accountNumber(), ""), center("Nội dung: " + qr.code(), ""));
            qrBox.setAlignment(Pos.CENTER);
            box.getChildren().add(qrBox);
        }
        box.getChildren().add(center("Cảm ơn quý khách!", "-fx-padding: 8 0 0 0;"));

        new Scene(new Pane(box));       // phải nằm trong một Scene thì CSS và kích thước mới được tính
        box.applyCss();
        box.resize(width, box.prefHeight(width));
        box.layout();
        return box;
    }

    private static Label text(String s) {
        Label l = new Label(s);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.setStyle("-fx-text-fill: black;");
        return l;
    }

    private static Label center(String s, String style) {
        Label l = text(s);
        l.setMaxWidth(Double.MAX_VALUE);
        l.setAlignment(Pos.CENTER);
        l.setStyle("-fx-text-fill: black; -fx-text-alignment: center; " + style);
        return l;
    }

    private static HBox row(String left, String right) {
        Label amount = text(right);
        amount.setMinWidth(Region.USE_PREF_SIZE);
        return new HBox(6, text(left), UiHelper.spacer(), amount);
    }

    private static Line line(double width) {
        Line l = new Line(0, 0, width - 1, 0);
        l.getStrokeDashArray().addAll(3.0, 3.0);
        l.setStrokeWidth(0.7);
        return l;
    }
}
