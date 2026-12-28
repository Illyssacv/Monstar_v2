package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.LiveUpdates;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.dto.ProductRequest;
import com.monstaring.model.Category;
import com.monstaring.model.Product;
import com.monstaring.model.Role;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UC-09 Tra cứu sản phẩm (mọi nhân viên) + UC-02 Thêm/Sửa/Xóa (Manager).
 */
public class ProductsView extends VBox {

    private final SessionContext session;
    private final boolean isManager;
    private final Label banner = UiHelper.banner();
    private final TextField searchField = new TextField();
    private final ComboBox<Category> filterCategory = new ComboBox<>();
    private final TableView<Product> table = new TableView<>();
    private final VBox formCard = new VBox(12);

    private List<Category> categories = List.of();
    private Product editingProduct = null;
    private String shownQuery = "";     // điều kiện của danh sách đang hiện, không phải chữ đang gõ dở

    // Form controls
    private final Label formTitle = UiHelper.sectionTitle("Thêm sản phẩm");
    private final TextField nameField = new TextField();
    private final ComboBox<Category> categoryCombo = new ComboBox<>();
    private final TextField barcodeField = new TextField();
    private final TextField priceField = new TextField();
    private final TextField salePriceField = new TextField();
    private final DatePicker saleEndPicker = new DatePicker();
    private final TextField lowStockField = new TextField("10");
    private final TextField stockField = new TextField("0");
    private final VBox stockBox;
    private final TextField unitField = new TextField("cái");
    private final TextField descField = new TextField();

    public ProductsView(SessionContext session) {
        this.session = session;
        this.isManager = session.can(Role.MANAGER);
        UiHelper.pad(this);

        this.stockBox = UiHelper.field("Tồn kho ban đầu", stockField);

        Button addBtn = UiHelper.primaryBtn("+ Thêm sản phẩm");
        addBtn.setOnAction(e -> openForm(null));
        HBox header = isManager
                ? UiHelper.pageHeader("Sản phẩm", addBtn)
                : UiHelper.pageHeader("Sản phẩm");

        // Toolbar
        searchField.setPromptText("Tìm theo tên hoặc quét barcode...");
        HBox.setHgrow(searchField, Priority.ALWAYS);
        searchField.setOnAction(e -> loadProducts());

        configureCategoryCombo(filterCategory, true);
        filterCategory.setPrefWidth(210);
        filterCategory.setOnAction(e -> loadProducts());

        Button searchBtn = UiHelper.primaryBtn("Tìm");
        searchBtn.setOnAction(e -> loadProducts());

        HBox toolbar = new HBox(8, searchField, filterCategory, searchBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        buildForm();
        buildTable();

        VBox.setVgrow(table, Priority.ALWAYS);
        getChildren().addAll(header, toolbar, banner, formCard, table);

        loadCategoriesAndProducts();
        session.live().refresh(this, this::reloadProducts, LiveUpdates.PRODUCTS);
    }

    private void configureCategoryCombo(ComboBox<Category> combo, boolean includeAll) {
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Category c) {
                if (c == null) return includeAll ? "Tất cả danh mục" : "-- Chọn danh mục --";
                return c.name();
            }

            @Override
            public Category fromString(String s) {
                return null;
            }
        });
    }

    private void buildForm() {
        formCard.getStyleClass().add("card");
        formCard.setVisible(false);
        formCard.setManaged(false);
        configureCategoryCombo(categoryCombo, false);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);

        grid.add(UiHelper.field("Tên sản phẩm *", nameField), 0, 0);
        grid.add(UiHelper.field("Danh mục *", categoryCombo), 1, 0);
        grid.add(UiHelper.field("Barcode", barcodeField), 2, 0);
        grid.add(UiHelper.field("Giá bán (đ) *", priceField), 0, 1);
        grid.add(stockBox, 1, 1);
        grid.add(UiHelper.field("Đơn vị", unitField), 2, 1);
        grid.add(UiHelper.field("Giá giảm (đ), trống = không giảm", salePriceField), 0, 2);
        grid.add(UiHelper.field("Giảm tới hết ngày", saleEndPicker), 1, 2);
        grid.add(UiHelper.field("Báo sắp hết khi còn", lowStockField), 2, 2);
        grid.add(UiHelper.field("Mô tả", descField), 0, 3, 3, 1);

        Button saveBtn = UiHelper.primaryBtn("Lưu");
        saveBtn.setOnAction(e -> saveProduct());
        Button cancelBtn = UiHelper.ghostBtn("Hủy");
        cancelBtn.setOnAction(e -> closeForm());

        HBox actions = new HBox(8, saveBtn, cancelBtn);
        formCard.getChildren().addAll(formTitle, grid, actions);
    }

    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Không có sản phẩm"));
        table.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(Product item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("low-stock-row");
                if (!empty && item != null && item.lowStock()) {
                    getStyleClass().add("low-stock-row");
                }
            }
        });

        table.getColumns().add(UiHelper.textCol("Tên sản phẩm", Product::name, 260));
        table.getColumns().add(UiHelper.textCol("Danh mục", Product::categoryName, 160));
        table.getColumns().add(UiHelper.textCol("Barcode", Product::barcode, 140));
        table.getColumns().add(UiHelper.numCol("Giá bán", p -> FormatUtil.money(p.sellingPrice())
                + (p.sellingPrice().compareTo(p.price()) < 0 ? " (giảm)" : ""), 150));
        table.getColumns().add(UiHelper.numCol("Tồn kho", p -> p.stockQuantity() + " " + (p.unit() == null ? "" : p.unit())
                + (p.sellableQuantity() < p.stockQuantity() ? " (" + (p.stockQuantity() - p.sellableQuantity()) + " hết hạn)" : ""), 130));

        if (isManager) {
            TableColumn<Product, Void> actionCol = new TableColumn<>("Thao tác");
            actionCol.setPrefWidth(140);
            actionCol.setCellFactory(col -> new TableCell<>() {
                private final Button editBtn = UiHelper.smallGhostBtn("Sửa");
                private final Button delBtn = UiHelper.smallDangerBtn("Xóa");
                private final HBox box = new HBox(6, editBtn, delBtn);

                {
                    box.setAlignment(Pos.CENTER_RIGHT);
                    editBtn.setOnAction(e -> openForm(getTableView().getItems().get(getIndex())));
                    delBtn.setOnAction(e -> deleteProduct(getTableView().getItems().get(getIndex())));
                }

                @Override
                protected void updateItem(Void item, boolean empty) {
                    super.updateItem(item, empty);
                    setGraphic(empty ? null : box);
                }
            });
            table.getColumns().add(actionCol);
        }
    }

    private void openForm(Product p) {
        UiHelper.hideBanner(banner);
        this.editingProduct = p;
        if (p == null) {
            formTitle.setText("Thêm sản phẩm");
            nameField.clear();
            categoryCombo.setValue(categories.isEmpty() ? null : categories.get(0));
            barcodeField.clear();
            priceField.clear();
            salePriceField.clear();
            saleEndPicker.setValue(null);
            stockField.setText("0");
            lowStockField.setText("10");
            stockBox.setVisible(true);
            stockBox.setManaged(true);
            unitField.setText("cái");
            descField.clear();
        } else {
            formTitle.setText("Sửa sản phẩm #" + p.id());
            nameField.setText(p.name());
            Category matched = categories.stream().filter(c -> c.id().equals(p.categoryId())).findFirst().orElse(null);
            categoryCombo.setValue(matched);
            barcodeField.setText(p.barcode() == null ? "" : p.barcode());
            priceField.setText(p.price() == null ? "" : p.price().toPlainString());
            salePriceField.setText(p.salePrice() == null ? "" : p.salePrice().toPlainString());
            saleEndPicker.setValue(p.saleEndsOn());
            lowStockField.setText(String.valueOf(p.lowStockAt()));
            stockBox.setVisible(false);
            stockBox.setManaged(false);
            unitField.setText(p.unit() == null ? "cái" : p.unit());
            descField.setText(p.description() == null ? "" : p.description());
        }
        formCard.setVisible(true);
        formCard.setManaged(true);
    }

    private void closeForm() {
        editingProduct = null;
        formCard.setVisible(false);
        formCard.setManaged(false);
    }

    private void saveProduct() {
        UiHelper.hideBanner(banner);
        Category cat = categoryCombo.getValue();
        if (cat == null) {
            UiHelper.showError(banner, "Vui lòng chọn danh mục.");
            return;
        }
        BigDecimal price = FormatUtil.parseMoney(priceField.getText());
        if (price == null) {
            UiHelper.showError(banner, "Giá bán phải là số tiền, ví dụ 50.000.");
            return;
        }
        BigDecimal salePrice = salePriceField.getText().isBlank() ? null : FormatUtil.parseMoney(salePriceField.getText());
        if (salePrice == null && !salePriceField.getText().isBlank()) {
            UiHelper.showError(banner, "Giá giảm phải là số tiền, ví dụ 50.000.");
            return;
        }
        int stock = 0, lowStockAt;
        try {
            lowStockAt = Integer.parseInt(lowStockField.getText().trim());
            if (editingProduct == null) {
                stock = Integer.parseInt(stockField.getText().trim().isEmpty() ? "0" : stockField.getText().trim());
            }
        } catch (NumberFormatException ex) {
            UiHelper.showError(banner, "Tồn kho và mức báo sắp hết phải là số nguyên.");
            return;
        }

        ProductRequest req = new ProductRequest(
                cat.id(),
                nameField.getText().trim(),
                barcodeField.getText().trim().isEmpty() ? null : barcodeField.getText().trim(),
                price,
                salePrice,
                saleEndPicker.getValue(),
                editingProduct == null ? stock : editingProduct.stockQuantity(),
                lowStockAt,
                unitField.getText().trim().isEmpty() ? "cái" : unitField.getText().trim(),
                descField.getText().trim().isEmpty() ? null : descField.getText().trim(),
                null,
                editingProduct == null ? null : editingProduct.version()
        );

        FxAsync.run(
                () -> editingProduct == null
                        ? session.api().post("/products", req, Product.class)
                        : session.api().put("/products/" + editingProduct.id(), req, Product.class),
                saved -> {
                    closeForm();
                    UiHelper.showSuccess(banner, "Đã lưu sản phẩm: " + saved.name());
                    loadProducts();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void deleteProduct(Product p) {
        if (!UiHelper.confirm("Xóa sản phẩm", "Bạn có chắc muốn xóa sản phẩm \"" + p.name() + "\"?")) return;
        UiHelper.hideBanner(banner);
        FxAsync.runVoid(
                () -> session.api().delete("/products/" + p.id()),
                () -> {
                    UiHelper.showSuccess(banner, "Đã xóa sản phẩm: " + p.name());
                    loadProducts();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void loadCategoriesAndProducts() {
        FxAsync.run(
                () -> session.api().get("/categories", new TypeReference<List<Category>>() {}),
                cats -> {
                    this.categories = cats;
                    filterCategory.getItems().clear();
                    filterCategory.getItems().add(null);
                    filterCategory.getItems().addAll(cats);
                    filterCategory.setValue(null);

                    categoryCombo.setItems(FXCollections.observableArrayList(cats));
                    loadProducts();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void loadProducts() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("q", searchField.getText());
        if (filterCategory.getValue() != null) {
            params.put("categoryId", filterCategory.getValue().id());
        }
        shownQuery = ApiClient.qs(params);
        reloadProducts();
    }

    private void reloadProducts() {
        String query = shownQuery;
        FxAsync.run(
                () -> session.api().get("/products" + query, new TypeReference<List<Product>>() {}),
                list -> {
                    if (query.equals(shownQuery) && !list.equals(table.getItems())) table.getItems().setAll(list);
                },
                err -> UiHelper.showError(banner, err)
        );
    }
}
