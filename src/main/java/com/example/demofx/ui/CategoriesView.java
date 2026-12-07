package com.example.demofx.ui;

import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.model.Category;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * UC-03 Quản lý danh mục sản phẩm (Manager).
 */
public class CategoriesView extends VBox {

    private final SessionContext session;
    private final Label banner = UiHelper.banner();
    private final TableView<Category> table = new TableView<>();
    private final VBox formCard = new VBox(12);
    private final Label formTitle = UiHelper.sectionTitle("Thêm danh mục");
    private final TextField nameField = new TextField();
    private final TextField descField = new TextField();

    private Category editing = null;

    public CategoriesView(SessionContext session) {
        this.session = session;
        UiHelper.pad(this);

        Button addBtn = UiHelper.primaryBtn("+ Thêm danh mục");
        addBtn.setOnAction(e -> openForm(null));
        HBox header = UiHelper.pageHeader("Danh mục sản phẩm", addBtn);

        buildForm();
        buildTable();

        VBox.setVgrow(table, Priority.ALWAYS);
        getChildren().addAll(header, banner, formCard, table);
        load();
    }

    private void buildForm() {
        formCard.getStyleClass().add("card");
        formCard.setVisible(false);
        formCard.setManaged(false);

        HBox fields = new HBox(12,
                UiHelper.field("Tên danh mục *", nameField),
                UiHelper.field("Mô tả", descField));

        Button saveBtn = UiHelper.primaryBtn("Lưu");
        saveBtn.setOnAction(e -> save());
        Button cancelBtn = UiHelper.ghostBtn("Hủy");
        cancelBtn.setOnAction(e -> closeForm());

        formCard.getChildren().addAll(formTitle, fields, new HBox(8, saveBtn, cancelBtn));
    }

    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Chưa có danh mục"));
        table.getColumns().add(UiHelper.numCol("ID", c -> String.valueOf(c.id()), 60));
        table.getColumns().add(UiHelper.textCol("Tên danh mục", Category::name, 220));
        table.getColumns().add(UiHelper.textCol("Mô tả", Category::description, 320));

        TableColumn<Category, Void> actionCol = new TableColumn<>("Thao tác");
        actionCol.setPrefWidth(140);
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = UiHelper.smallGhostBtn("Sửa");
            private final Button delBtn = UiHelper.smallDangerBtn("Xóa");
            private final HBox box = new HBox(6, editBtn, delBtn);

            {
                box.setAlignment(Pos.CENTER_RIGHT);
                editBtn.setOnAction(e -> openForm(getTableView().getItems().get(getIndex())));
                delBtn.setOnAction(e -> delete(getTableView().getItems().get(getIndex())));
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });
        table.getColumns().add(actionCol);
    }

    private void openForm(Category c) {
        UiHelper.hideBanner(banner);
        this.editing = c;
        if (c == null) {
            formTitle.setText("Thêm danh mục");
            nameField.clear();
            descField.clear();
        } else {
            formTitle.setText("Sửa danh mục #" + c.id());
            nameField.setText(c.name());
            descField.setText(c.description() == null ? "" : c.description());
        }
        formCard.setVisible(true);
        formCard.setManaged(true);
    }

    private void closeForm() {
        editing = null;
        formCard.setVisible(false);
        formCard.setManaged(false);
    }

    private void save() {
        UiHelper.hideBanner(banner);
        Category payload = new Category(
                editing == null ? null : editing.id(),
                nameField.getText().trim(),
                descField.getText().trim().isEmpty() ? null : descField.getText().trim()
        );
        FxAsync.run(
                () -> editing == null
                        ? session.api().post("/categories", payload, Category.class)
                        : session.api().put("/categories/" + editing.id(), payload, Category.class),
                saved -> {
                    closeForm();
                    UiHelper.showSuccess(banner, "Đã lưu danh mục: " + saved.name());
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void delete(Category c) {
        if (!UiHelper.confirm("Xóa danh mục", "Xóa danh mục \"" + c.name() + "\"?")) return;
        FxAsync.runVoid(
                () -> session.api().delete("/categories/" + c.id()),
                () -> {
                    UiHelper.showSuccess(banner, "Đã xóa danh mục: " + c.name());
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void load() {
        FxAsync.run(
                () -> session.api().get("/categories", new TypeReference<List<Category>>() {}),
                list -> table.setItems(FXCollections.observableArrayList(list)),
                err -> UiHelper.showError(banner, err)
        );
    }
}
