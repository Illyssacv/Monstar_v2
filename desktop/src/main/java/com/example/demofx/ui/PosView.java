package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.LiveUpdates;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.QrRequest;
import com.monstaring.model.CashShift;
import com.monstaring.model.Customer;
import com.monstaring.model.Order;
import com.monstaring.model.PaymentQr;
import com.monstaring.model.Product;
import com.monstaring.model.ShopInfo;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * UC-05 Bán hàng (POS). Gửi giỏ hàng lên POST /api/orders/checkout.
 */
public class PosView extends HBox {

    private static final class CartLine {
        Product product;        // cập nhật theo giá và tồn kho mới nhất
        int quantity;

        CartLine(Product product, int quantity) {
            this.product = product;
            this.quantity = quantity;
        }
    }

    private final SessionContext session;
    private final TextField keywordField = new TextField();
    private final FlowPane productGrid = new FlowPane(10, 10);
    private final VBox cartItemsBox = new VBox(8);
    private final ComboBox<Customer> customerCombo = new ComboBox<>();
    private final TextField discountField = new TextField("0");
    private final ComboBox<String> paymentCombo = new ComboBox<>();
    private final TextField noteField = new TextField();
    private final Label totalLbl = new Label("0 đ");
    private final Label finalLbl = new Label("0 đ");
    private final Label banner = UiHelper.banner();
    private final Button checkoutBtn = UiHelper.primaryBtn("Thanh toán");

    private final List<CartLine> cart = new ArrayList<>();
    private List<Product> shownProducts = List.of();
    private String shownQuery = "";             // điều kiện của lưới đang hiện, không phải chữ đang gõ dở
    private boolean paying;                     // đang chờ backend trả lời thanh toán
    private CheckoutRequest unconfirmedSale;    // lần thanh toán chưa rõ kết quả
    private ShopInfo shop;                      // null khi chưa tải xong
    private PaymentQr lastQr;                   // mã đã cấp nhưng chưa thành hóa đơn
    private final Button printBtn = UiHelper.ghostBtn("In hóa đơn");

    /** @param openShift chuyển sang màn hình ca thu ngân */
    public PosView(SessionContext session, Runnable openShift) {
        this.session = session;
        setSpacing(20);
        setAlignment(Pos.TOP_LEFT);

        // Left: Search + product tiles
        VBox leftPane = new VBox(12);
        HBox.setHgrow(leftPane, Priority.ALWAYS);

        keywordField.setPromptText("Quét barcode hoặc gõ tên sản phẩm rồi nhấn Enter...");
        HBox.setHgrow(keywordField, Priority.ALWAYS);
        keywordField.setOnAction(e -> searchProducts());

        Button searchBtn = UiHelper.primaryBtn("Tìm");
        searchBtn.setOnAction(e -> searchProducts());
        HBox toolbar = new HBox(8, keywordField, searchBtn);

        ScrollPane gridScroll = new ScrollPane(productGrid);
        gridScroll.setFitToWidth(true);
        gridScroll.getStyleClass().add("page-scroll");
        VBox.setVgrow(gridScroll, Priority.ALWAYS);

        Button openShiftBtn = UiHelper.smallGhostBtn("Mở ca");
        openShiftBtn.setOnAction(e -> openShift.run());
        openShiftBtn.setMinWidth(Region.USE_PREF_SIZE);
        Label shiftText = new Label("Bạn chưa mở ca thu ngân, tiền mặt bán lúc này sẽ không được đối chiếu.");
        shiftText.setWrapText(true);
        HBox.setHgrow(shiftText, Priority.ALWAYS);
        HBox shiftNotice = new HBox(10, shiftText, openShiftBtn);
        shiftNotice.setMinHeight(Region.USE_PREF_SIZE);
        shiftNotice.setAlignment(Pos.CENTER_LEFT);
        shiftNotice.getStyleClass().add("banner-info");
        show(shiftNotice, false);

        leftPane.getChildren().addAll(UiHelper.pageTitle("Bán hàng (POS)"), shiftNotice, toolbar, gridScroll);

        // Right: Cart card
        VBox cartCard = new VBox(10);
        cartCard.getStyleClass().add("card");
        cartCard.setPrefWidth(390);
        cartCard.setMinWidth(360);

        customerCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Customer c) {
                return c == null ? "Khách lẻ" : c.fullName() + " – " + c.phone();
            }

            @Override
            public Customer fromString(String s) {
                return null;
            }
        });

        paymentCombo.getItems().addAll("CASH", "QR", "CARD");
        paymentCombo.setValue("CASH");
        paymentCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String s) {
                return s == null ? "" : FormatUtil.paymentLabel(s);
            }

            @Override
            public String fromString(String s) {
                return s;
            }
        });

        discountField.textProperty().addListener((obs, o, n) -> updateTotals());

        HBox totalRow = new HBox(new Label("Tổng"), UiHelper.spacer(), totalLbl);
        Label finalTitle = new Label("Khách trả");
        finalTitle.getStyleClass().add("total-big");
        finalLbl.getStyleClass().add("total-big");
        HBox finalRow = new HBox(finalTitle, UiHelper.spacer(), finalLbl);

        checkoutBtn.setMaxWidth(Double.MAX_VALUE);
        checkoutBtn.setDisable(true);
        checkoutBtn.setOnAction(e -> checkout());

        ScrollPane cartScroll = new ScrollPane(cartItemsBox);
        cartScroll.setFitToWidth(true);
        cartScroll.setPrefHeight(200);
        cartScroll.getStyleClass().add("surface-scroll");

        cartCard.getChildren().addAll(
                UiHelper.sectionTitle("Giỏ hàng"),
                cartScroll,
                new Separator(),
                UiHelper.field("Khách hàng", customerCombo),
                UiHelper.field("Giảm giá (đ)", discountField),
                UiHelper.field("Thanh toán", paymentCombo),
                UiHelper.field("Ghi chú", noteField),
                totalRow,
                finalRow,
                banner,
                printBtn,
                checkoutBtn
        );

        getChildren().addAll(leftPane, cartCard);

        printBtn.setMaxWidth(Double.MAX_VALUE);
        show(printBtn, false);
        FxAsync.run(() -> session.api().get("/shop-info", ShopInfo.class), info -> shop = info, err -> UiHelper.showError(banner, err));
        FxAsync.run(() -> session.api().get("/cash-shifts/current", CashShift.class), shift -> show(shiftNotice, shift == null), null);

        renderCart();
        loadCustomers();
        searchProducts();
        session.live().refresh(this, this::refreshProducts, LiveUpdates.PRODUCTS);
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private void loadCustomers() {
        FxAsync.run(
                () -> session.api().get("/customers", new TypeReference<List<Customer>>() {}),
                list -> {
                    customerCombo.getItems().clear();
                    customerCombo.getItems().add(null);
                    customerCombo.getItems().addAll(list);
                    customerCombo.setValue(null);
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void searchProducts() {
        String kw = keywordField.getText() == null ? "" : keywordField.getText().trim();
        String query = ApiClient.qs(Map.of("q", kw));
        FxAsync.run(
                () -> session.api().get("/products" + query, new TypeReference<List<Product>>() {}),
                list -> {
                    // Quét barcode khớp đúng 1 sản phẩm -> cho thẳng vào giỏ
                    if (!kw.isEmpty() && list.size() == 1 && kw.equals(list.get(0).barcode())) {
                        addToCart(list.get(0));
                        keywordField.clear();
                        return;
                    }
                    shownQuery = query;
                    showProducts(list);
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    /** Tải lại đúng lưới đang hiện, chạy ngầm khi giá hoặc tồn kho vừa đổi ở máy khác. */
    private void refreshProducts() {
        String query = shownQuery;
        FxAsync.run(
                () -> session.api().get("/products" + query, new TypeReference<List<Product>>() {}),
                list -> {
                    if (query.equals(shownQuery)) showProducts(list);
                },
                null    // lỗi mạng thoáng qua: giữ lưới cũ, lần thanh toán vẫn kiểm tra lại tồn kho
        );
    }

    private void showProducts(List<Product> list) {
        if (list.equals(shownProducts)) return;
        shownProducts = list;
        renderProductTiles(list);
        for (CartLine line : cart) {
            list.stream().filter(p -> p.id().equals(line.product.id())).findFirst().ifPresent(p -> line.product = p);
        }
        renderCart();
    }

    private void renderProductTiles(List<Product> products) {
        productGrid.getChildren().clear();
        if (products.isEmpty()) {
            Label empty = new Label("Không tìm thấy sản phẩm");
            empty.getStyleClass().add("muted");
            productGrid.getChildren().add(empty);
            return;
        }
        for (Product p : products) {
            VBox tileContent = new VBox(4);
            Label name = new Label(p.name());
            name.setStyle("-fx-font-weight: bold;");
            name.setWrapText(true);
            // Chiều cao cố định đủ 2 dòng: để tự tính thì nhãn xuống dòng làm ô bị kéo rất dài
            name.setMinHeight(38);
            name.setPrefHeight(38);
            name.setMaxHeight(38);
            name.setAlignment(Pos.TOP_LEFT);
            Label price = new Label(FormatUtil.money(p.price()));
            price.getStyleClass().add("tile-price");
            Label stock = new Label(p.stockQuantity() > 0 ? "Còn " + p.stockQuantity() + " " + p.unit() : "Hết hàng");
            stock.getStyleClass().addAll("muted", "small");
            tileContent.getChildren().addAll(name, price, stock);

            Button tile = new Button();
            tile.setGraphic(tileContent);
            tile.getStyleClass().add("product-tile");
            tile.setPrefWidth(180);
            tile.setTooltip(new Tooltip(p.name()));
            tile.setDisable(p.stockQuantity() <= 0);
            tile.setOnAction(e -> addToCart(p));
            productGrid.getChildren().add(tile);
        }
    }

    private void addToCart(Product p) {
        UiHelper.hideBanner(banner);
        show(printBtn, false);
        for (CartLine line : cart) {
            if (line.product.id().equals(p.id())) {
                line.quantity++;
                renderCart();
                return;
            }
        }
        cart.add(new CartLine(p, 1));
        renderCart();
    }

    private void renderCart() {
        cartItemsBox.getChildren().clear();
        if (cart.isEmpty()) {
            Label empty = new Label("Chưa có sản phẩm trong giỏ");
            empty.getStyleClass().add("muted");
            cartItemsBox.getChildren().add(empty);
        } else {
            for (CartLine line : cart) {
                Label name = new Label(line.product.name());
                name.setWrapText(true);
                name.setMaxWidth(150);
                HBox.setHgrow(name, Priority.ALWAYS);

                Button minus = UiHelper.smallGhostBtn("-");
                minus.setOnAction(e -> {
                    if (line.quantity > 1) {
                        line.quantity--;
                        renderCart();
                    }
                });

                Label qtyLbl = new Label(String.valueOf(line.quantity));
                qtyLbl.setMinWidth(24);
                qtyLbl.setAlignment(Pos.CENTER);

                Button plus = UiHelper.smallGhostBtn("+");
                plus.setOnAction(e -> {
                    line.quantity++;
                    renderCart();
                });

                BigDecimal sub = line.product.price().multiply(BigDecimal.valueOf(line.quantity));
                Label subLbl = new Label(FormatUtil.money(sub));
                subLbl.setMinWidth(80);
                subLbl.setAlignment(Pos.CENTER_RIGHT);

                Button rem = UiHelper.smallGhostBtn("✕");
                rem.setOnAction(e -> {
                    cart.remove(line);
                    renderCart();
                });

                HBox row = new HBox(6, name, minus, qtyLbl, plus, subLbl, rem);
                row.setAlignment(Pos.CENTER_LEFT);
                cartItemsBox.getChildren().add(row);
            }
        }
        checkoutBtn.setDisable(paying || cart.isEmpty());
        updateTotals();
    }

    private void updateTotals() {
        BigDecimal total = BigDecimal.ZERO;
        for (CartLine line : cart) {
            total = total.add(line.product.price().multiply(BigDecimal.valueOf(line.quantity)));
        }
        totalLbl.setText(FormatUtil.money(total));
        BigDecimal discount = parseDiscount();
        finalLbl.setText(discount == null ? "—" : FormatUtil.money(total.subtract(discount).max(BigDecimal.ZERO)));
    }

    /** Để trống là không giảm; trả null nếu gõ sai để không âm thầm bán nguyên giá. */
    private BigDecimal parseDiscount() {
        String t = discountField.getText();
        return t == null || t.isBlank() ? BigDecimal.ZERO : FormatUtil.parseMoney(t);
    }

    /** Mạng rớt rồi bấm lại đúng giỏ đó thì dùng lại mã cũ, để backend không bán hai lần. */
    private CheckoutRequest withRequestId(CheckoutRequest sale) {
        if (unconfirmedSale == null || !withRequestId(sale, unconfirmedSale.requestId()).equals(unconfirmedSale)) {
            unconfirmedSale = withRequestId(sale, UUID.randomUUID().toString());
        }
        return unconfirmedSale;
    }

    private static CheckoutRequest withRequestId(CheckoutRequest s, String id) {
        return new CheckoutRequest(s.customerId(), s.items(), s.discount(), s.paymentMethod(), s.note(), id, s.code(), s.expectedTotal());
    }

    private void checkout() {
        UiHelper.hideBanner(banner);
        show(printBtn, false);
        if (cart.isEmpty()) return;
        BigDecimal discount = parseDiscount();
        if (discount == null) {
            UiHelper.showError(banner, "Giảm giá phải là số tiền, ví dụ 50.000.");
            return;
        }

        Customer c = customerCombo.getValue();
        List<CheckoutRequest.Line> lines = cart.stream()
                .map(i -> new CheckoutRequest.Line(i.product.id(), i.quantity))
                .toList();

        Integer customerId = c == null ? null : c.id();
        String method = paymentCombo.getValue();
        String note = noteField.getText().isBlank() ? null : noteField.getText().trim();
        BigDecimal amount = cart.stream().map(i -> i.product.price().multiply(BigDecimal.valueOf(i.quantity)))
                .reduce(BigDecimal.ZERO, BigDecimal::add).subtract(discount);

        if (!"QR".equals(method) || shop == null || !shop.qrEnabled() || amount.signum() <= 0) {
            pay(new CheckoutRequest(customerId, lines, discount, method, note, null, null, null));
            return;
        }
        // Khách có thể đã quét mã cũ rồi: cùng số tiền thì hiện lại đúng mã đó thay vì cấp mã mới
        setPaying(true);
        FxAsync.run(
                () -> lastQr != null && lastQr.amount().compareTo(amount) == 0 ? lastQr
                        : session.api().post("/orders/qr", new QrRequest(amount), PaymentQr.class),
                qr -> {
                    lastQr = qr;
                    setPaying(false);
                    if (PaymentDialogs.showQr(qr, true)) {
                        pay(new CheckoutRequest(customerId, lines, discount, method, note, null, qr.code(), qr.amount()));
                    }
                },
                err -> {
                    setPaying(false);
                    UiHelper.showError(banner, err);
                }
        );
    }

    private void setPaying(boolean value) {
        paying = value;
        checkoutBtn.setDisable(value || cart.isEmpty());
    }

    private void pay(CheckoutRequest request) {
        CheckoutRequest sent = withRequestId(request);
        setPaying(true);
        FxAsync.run(
                () -> session.api().post("/orders/checkout", sent, Order.class),
                order -> {
                    UiHelper.showSuccess(banner, "Đã thanh toán hóa đơn " + order.code() + " – " + FormatUtil.money(order.finalAmount()));
                    printBtn.setOnAction(e -> print(order));
                    show(printBtn, shop != null);
                    unconfirmedSale = null;
                    lastQr = null;
                    cart.clear();
                    discountField.setText("0");
                    customerCombo.setValue(null);
                    noteField.clear();
                    setPaying(false);
                    renderCart();
                    searchProducts();
                },
                err -> {
                    setPaying(false);
                    UiHelper.showError(banner, err);
                    refreshProducts();
                }
        );
    }

    private void print(Order order) {
        try {
            UiHelper.showSuccess(banner, "Đã gửi hóa đơn " + order.code() + " tới " + ReceiptPrinter.print(order, null, null, shop));
        } catch (IllegalStateException e) {
            UiHelper.showError(banner, e.getMessage());
        }
    }
}
