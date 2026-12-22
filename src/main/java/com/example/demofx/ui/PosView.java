package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.model.Customer;
import com.monstaring.model.Order;
import com.monstaring.model.Product;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * UC-05 Bán hàng (POS). Gửi giỏ hàng lên POST /api/orders/checkout.
 */
public class PosView extends HBox {

    private static final class CartLine {
        final Product product;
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
    private final Label totalLbl = new Label("0 ₫");
    private final Label finalLbl = new Label("0 ₫");
    private final Label banner = UiHelper.banner();
    private final Button checkoutBtn = UiHelper.primaryBtn("Thanh toán");

    private final List<CartLine> cart = new ArrayList<>();

    public PosView(SessionContext session) {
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
        // -fx-background phải là màu thật: JavaFX dựa vào nó để chọn màu chữ, để transparent thì ra chữ trắng
        gridScroll.setStyle("-fx-background-color: transparent; -fx-background: #f6f7fb;");
        VBox.setVgrow(gridScroll, Priority.ALWAYS);

        leftPane.getChildren().addAll(UiHelper.pageTitle("Bán hàng (POS)"), toolbar, gridScroll);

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
                if (s == null) return "";
                return switch (s) {
                    case "CASH" -> "Tiền mặt";
                    case "QR" -> "Chuyển khoản QR";
                    case "CARD" -> "Thẻ";
                    default -> s;
                };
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
        cartScroll.setStyle("-fx-background-color: transparent; -fx-background: #ffffff;");

        cartCard.getChildren().addAll(
                UiHelper.sectionTitle("Giỏ hàng"),
                cartScroll,
                new Separator(),
                UiHelper.field("Khách hàng", customerCombo),
                UiHelper.field("Giảm giá (₫)", discountField),
                UiHelper.field("Thanh toán", paymentCombo),
                UiHelper.field("Ghi chú", noteField),
                totalRow,
                finalRow,
                banner,
                checkoutBtn
        );

        getChildren().addAll(leftPane, cartCard);

        renderCart();
        loadCustomers();
        searchProducts();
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
                    renderProductTiles(list);
                },
                err -> UiHelper.showError(banner, err)
        );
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
            price.setStyle("-fx-text-fill: #2f6fed; -fx-font-weight: bold;");
            Label stock = new Label("Còn " + p.stockQuantity() + " " + p.unit());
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
        checkoutBtn.setDisable(cart.isEmpty());
        updateTotals();
    }

    private void updateTotals() {
        BigDecimal total = BigDecimal.ZERO;
        for (CartLine line : cart) {
            total = total.add(line.product.price().multiply(BigDecimal.valueOf(line.quantity)));
        }
        BigDecimal discount = parseDiscount();
        BigDecimal finalAmt = total.subtract(discount);
        if (finalAmt.compareTo(BigDecimal.ZERO) < 0) finalAmt = BigDecimal.ZERO;

        totalLbl.setText(FormatUtil.money(total));
        finalLbl.setText(FormatUtil.money(finalAmt));
    }

    private BigDecimal parseDiscount() {
        try {
            String t = discountField.getText() == null ? "" : discountField.getText().trim();
            if (t.isEmpty()) return BigDecimal.ZERO;
            BigDecimal d = new BigDecimal(t);
            return d.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : d;
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private void checkout() {
        UiHelper.hideBanner(banner);
        if (cart.isEmpty()) return;

        Customer c = customerCombo.getValue();
        List<CheckoutRequest.Line> lines = cart.stream()
                .map(i -> new CheckoutRequest.Line(i.product.id(), i.quantity))
                .toList();

        CheckoutRequest req = new CheckoutRequest(
                c == null ? null : c.id(),
                lines,
                parseDiscount(),
                paymentCombo.getValue(),
                noteField.getText().trim().isEmpty() ? null : noteField.getText().trim()
        );

        checkoutBtn.setDisable(true);
        FxAsync.run(
                () -> session.api().post("/orders/checkout", req, Order.class),
                order -> {
                    UiHelper.showSuccess(banner, "Đã thanh toán hóa đơn " + order.code() + " – " + FormatUtil.money(order.finalAmount()));
                    cart.clear();
                    discountField.setText("0");
                    customerCombo.setValue(null);
                    noteField.clear();
                    renderCart();
                    searchProducts();
                },
                err -> {
                    checkoutBtn.setDisable(false);
                    UiHelper.showError(banner, err);
                }
        );
    }
}
