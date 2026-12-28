package com.example.demofx.ui;

import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.dto.InventoryRequest;
import com.monstaring.model.Batch;
import com.monstaring.model.InventoryTransaction;
import com.monstaring.model.Product;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * UC-08 Quản lý kho (Nhập / Xuất / Điều chỉnh kiểm kê + Cảnh báo sắp hết hàng + Lịch sử kho).
 */
public class InventoryView extends VBox {

    private static final Map<String, String> TYPE_LABELS = Map.of(
            "IMPORT", "Nhập kho",
            "EXPORT", "Xuất kho",
            "ADJUST", "Điều chỉnh",
            "SALE", "Bán hàng"
    );

    private final SessionContext session;
    private final Label banner = UiHelper.banner();
    private final ComboBox<Product> productCombo = new ComboBox<>();
    private final ComboBox<String> typeCombo = new ComboBox<>();
    private final TextField qtyField = new TextField("1");
    private final TextField noteField = new TextField();
    private final TextField costField = new TextField();
    private final DatePicker expiryPicker = new DatePicker();
    private final ListView<String> lowStockList = new ListView<>();
    private final ListView<String> expiringList = new ListView<>();
    private final TableView<InventoryTransaction> historyTable = new TableView<>();

    public InventoryView(SessionContext session) {
        this.session = session;
        UiHelper.pad(this);

        HBox header = UiHelper.pageHeader("Quản lý kho");

        // Form card
        productCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Product p) {
                return p == null ? "-- Chọn sản phẩm --" : p.name() + " (tồn " + p.stockQuantity() + ")";
            }

            @Override
            public Product fromString(String s) {
                return null;
            }
        });

        typeCombo.setItems(FXCollections.observableArrayList("IMPORT", "EXPORT", "ADJUST"));
        typeCombo.setValue("IMPORT");
        typeCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String s) {
                if (s == null) return "";
                return switch (s) {
                    case "IMPORT" -> "Nhập kho (+)";
                    case "EXPORT" -> "Xuất kho (hỏng, trả NCC) (-)";
                    case "ADJUST" -> "Điều chỉnh kiểm kê (+/-)";
                    default -> s;
                };
            }

            @Override
            public String fromString(String s) {
                return s;
            }
        });

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.add(UiHelper.field("Sản phẩm *", productCombo), 0, 0);
        grid.add(UiHelper.field("Loại phiếu", typeCombo), 1, 0);
        grid.add(UiHelper.field("Số lượng", qtyField), 0, 1);
        grid.add(UiHelper.field("Ghi chú", noteField), 1, 1);
        VBox costBox = UiHelper.field("Giá nhập (đ)", costField), expiryBox = UiHelper.field("Hạn sử dụng", expiryPicker);
        for (VBox box : List.of(costBox, expiryBox)) {      // chỉ hàng nhập mới có
            box.visibleProperty().bind(typeCombo.valueProperty().isEqualTo("IMPORT"));
            box.managedProperty().bind(box.visibleProperty());
        }
        grid.add(costBox, 0, 2);
        grid.add(expiryBox, 1, 2);

        Button submitBtn = UiHelper.primaryBtn("Ghi phiếu kho");
        submitBtn.setOnAction(e -> submitAdjustment());

        VBox formCard = UiHelper.card(UiHelper.sectionTitle("Phiếu kho"), grid, banner, submitBtn);
        HBox.setHgrow(formCard, Priority.ALWAYS);

        // Low stock card
        lowStockList.setPrefHeight(100);
        expiringList.setPrefHeight(100);
        expiringList.setPlaceholder(new Label("Không có hàng hết hạn trong 30 ngày tới"));
        lowStockList.setPlaceholder(new Label("Không có sản phẩm sắp hết hàng"));
        VBox lowStockCard = UiHelper.card(UiHelper.sectionTitle("Hạn sử dụng"), expiringList, UiHelper.sectionTitle("Sắp hết hàng"), lowStockList);
        lowStockCard.setPrefWidth(340);

        HBox topSplit = new HBox(16, formCard, lowStockCard);

        // History table
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        historyTable.setPlaceholder(new Label("Chưa có giao dịch kho"));
        historyTable.getColumns().add(UiHelper.textCol("Thời gian", t -> FormatUtil.dateTime(t.createdAt()), 140));
        historyTable.getColumns().add(UiHelper.textCol("Sản phẩm", InventoryTransaction::productName, 240));
        historyTable.getColumns().add(UiHelper.textCol("Loại", t -> TYPE_LABELS.getOrDefault(t.type(), t.type()), 100));
        historyTable.getColumns().add(UiHelper.numCol("SL", t -> (t.quantity() > 0 ? "+" : "") + t.quantity(), 70));
        historyTable.getColumns().add(UiHelper.textCol("Người thực hiện", InventoryTransaction::employeeName, 160));
        historyTable.getColumns().add(UiHelper.textCol("Ghi chú", InventoryTransaction::note, 200));
        VBox.setVgrow(historyTable, Priority.ALWAYS);

        getChildren().addAll(header, topSplit, UiHelper.sectionTitle("Lịch sử kho"), historyTable);
        loadAll();
    }

    private void submitAdjustment() {
        UiHelper.hideBanner(banner);
        Product p = productCombo.getValue();
        if (p == null) {
            UiHelper.showError(banner, "Vui lòng chọn sản phẩm.");
            return;
        }
        int qty;
        try {
            qty = Integer.parseInt(qtyField.getText().trim());
        } catch (NumberFormatException ex) {
            UiHelper.showError(banner, "Số lượng phải là số nguyên.");
            return;
        }

        boolean importing = "IMPORT".equals(typeCombo.getValue());
        BigDecimal cost = importing ? FormatUtil.parseMoney(costField.getText()) : null;
        if (importing && cost == null && !costField.getText().isBlank()) {
            UiHelper.showError(banner, "Giá nhập phải là số tiền, ví dụ 50.000.");
            return;
        }

        InventoryRequest req = new InventoryRequest(
                p.id(),
                typeCombo.getValue(),
                qty,
                noteField.getText().trim().isEmpty() ? null : noteField.getText().trim(),
                null,
                cost,
                importing ? expiryPicker.getValue() : null
        );

        FxAsync.run(
                () -> session.api().post("/inventory/adjust", req, Product.class),
                updated -> {
                    UiHelper.showSuccess(banner, updated.name() + ": tồn kho mới " + updated.stockQuantity());
                    qtyField.setText("1");
                    noteField.clear();
                    costField.clear();
                    expiryPicker.setValue(null);
                    loadAll();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void loadAll() {
        FxAsync.run(
                () -> session.api().get("/products", new TypeReference<List<Product>>() {}),
                products -> {
                    Integer selectedId = productCombo.getValue() == null ? null : productCombo.getValue().id();
                    productCombo.setItems(FXCollections.observableArrayList(products));
                    if (selectedId != null) {
                        products.stream().filter(p -> p.id().equals(selectedId)).findFirst()
                                .ifPresent(productCombo::setValue);
                    }
                },
                err -> UiHelper.showError(banner, err)
        );

        FxAsync.run(
                () -> session.api().get("/products/low-stock", new TypeReference<List<Product>>() {}),
                lows -> lowStockList.setItems(FXCollections.observableArrayList(
                        lows.stream().map(p -> p.name() + ": " + p.sellableQuantity() + " " + p.unit()).toList()
                )),
                err -> UiHelper.showError(banner, err)
        );

        FxAsync.run(
                () -> session.api().get("/inventory/expiring?days=30", new TypeReference<List<Batch>>() {}),
                list -> expiringList.setItems(FXCollections.observableArrayList(list.stream().map(b ->
                        (b.expiresOn().isBefore(LocalDate.now()) ? "Đã hết hạn " : "") + FormatUtil.date(b.expiresOn())
                                + ": " + b.remaining() + " " + b.unit() + " " + b.productName()).toList())),
                err -> UiHelper.showError(banner, err)
        );

        FxAsync.run(
                () -> session.api().get("/inventory/transactions", new TypeReference<List<InventoryTransaction>>() {}),
                list -> historyTable.setItems(FXCollections.observableArrayList(list)),
                err -> UiHelper.showError(banner, err)
        );
    }
}
