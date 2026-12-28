package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.model.Customer;
import com.monstaring.model.CustomerHistory;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Map;

/**
 * UC-06 Quản lý khách hàng (Cashier+).
 */
public class CustomersView extends VBox {

    private final SessionContext session;
    private final Label banner = UiHelper.banner();
    private final TextField searchField = new TextField();
    private final TableView<Customer> table = new TableView<>();
    private final VBox formCard = new VBox(12);

    private Customer editing = null;
    private final Label formTitle = UiHelper.sectionTitle("Thêm khách hàng");
    private final TextField nameField = new TextField();
    private final TextField phoneField = new TextField();
    private final TextField emailField = new TextField();
    private final TextField addressField = new TextField();

    public CustomersView(SessionContext session) {
        this.session = session;
        UiHelper.pad(this);

        Button addBtn = UiHelper.primaryBtn("+ Thêm khách");
        addBtn.setOnAction(e -> openForm(null));
        HBox header = UiHelper.pageHeader("Khách hàng", addBtn);

        searchField.setPromptText("Tìm theo tên hoặc số điện thoại...");
        HBox.setHgrow(searchField, Priority.ALWAYS);
        searchField.setOnAction(e -> load());
        Button searchBtn = UiHelper.primaryBtn("Tìm");
        searchBtn.setOnAction(e -> load());
        HBox toolbar = new HBox(8, searchField, searchBtn);

        buildForm();
        buildTable();

        VBox.setVgrow(table, Priority.ALWAYS);
        getChildren().addAll(header, toolbar, banner, formCard, table);
        load();
    }

    private void buildForm() {
        formCard.getStyleClass().add("card");
        formCard.setVisible(false);
        formCard.setManaged(false);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.add(UiHelper.field("Họ tên *", nameField), 0, 0);
        grid.add(UiHelper.field("Số điện thoại *", phoneField), 1, 0);
        grid.add(UiHelper.field("Email", emailField), 0, 1);
        grid.add(UiHelper.field("Địa chỉ", addressField), 1, 1);

        Button saveBtn = UiHelper.primaryBtn("Lưu");
        saveBtn.setOnAction(e -> save());
        Button cancelBtn = UiHelper.ghostBtn("Hủy");
        cancelBtn.setOnAction(e -> closeForm());
        formCard.getChildren().addAll(formTitle, grid, new HBox(8, saveBtn, cancelBtn));
    }

    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Chưa có khách hàng"));
        table.getColumns().add(UiHelper.textCol("Họ tên", Customer::fullName, 180));
        table.getColumns().add(UiHelper.textCol("SĐT", Customer::phone, 120));
        table.getColumns().add(UiHelper.textCol("Email", Customer::email, 150));
        table.getColumns().add(UiHelper.textCol("Địa chỉ", Customer::address, 170));
        table.getColumns().add(UiHelper.textCol("Hạng", Customer::tier, 100));
        table.getColumns().add(UiHelper.numCol("Đã mua", c -> FormatUtil.money(c.totalSpent()), 110));
        table.getColumns().add(UiHelper.numCol("Điểm", c -> String.valueOf(c.loyaltyPoints()), 60));

        TableColumn<Customer, Void> actionCol = new TableColumn<>("Thao tác");
        actionCol.setMinWidth(200);
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = UiHelper.smallGhostBtn("Sửa");
            private final Button delBtn = UiHelper.smallDangerBtn("Xóa");
            private final Button historyBtn = UiHelper.smallGhostBtn("Lịch sử");
            private final HBox box = new HBox(6, historyBtn, editBtn, delBtn);

            {
                box.setAlignment(Pos.CENTER_RIGHT);
                for (Button b : List.of(historyBtn, editBtn, delBtn)) b.setMinWidth(Region.USE_PREF_SIZE);
                historyBtn.setOnAction(e -> showHistory(getTableView().getItems().get(getIndex())));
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

    private void showHistory(Customer c) {
        UiHelper.hideBanner(banner);
        FxAsync.run(
                () -> session.api().get("/customers/" + c.id() + "/history", CustomerHistory.class),
                history -> PaymentDialogs.showHistory(c, history),
                err -> UiHelper.showError(banner, err)
        );
    }

    private void openForm(Customer c) {
        UiHelper.hideBanner(banner);
        this.editing = c;
        if (c == null) {
            formTitle.setText("Thêm khách hàng");
            nameField.clear();
            phoneField.clear();
            emailField.clear();
            addressField.clear();
        } else {
            formTitle.setText("Sửa khách hàng #" + c.id());
            nameField.setText(c.fullName());
            phoneField.setText(c.phone());
            emailField.setText(c.email() == null ? "" : c.email());
            addressField.setText(c.address() == null ? "" : c.address());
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
        Customer payload = new Customer(
                nameField.getText().trim(),
                phoneField.getText().trim(),
                emailField.getText().trim().isEmpty() ? null : emailField.getText().trim(),
                addressField.getText().trim().isEmpty() ? null : addressField.getText().trim()
        );
        FxAsync.run(
                () -> editing == null
                        ? session.api().post("/customers", payload, Customer.class)
                        : session.api().put("/customers/" + editing.id(), payload, Customer.class),
                saved -> {
                    closeForm();
                    UiHelper.showSuccess(banner, "Đã lưu khách hàng: " + saved.fullName());
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void delete(Customer c) {
        if (!UiHelper.confirm("Xóa khách hàng", "Xóa khách hàng " + c.fullName() + "?")) return;
        FxAsync.runVoid(
                () -> session.api().delete("/customers/" + c.id()),
                () -> {
                    UiHelper.showSuccess(banner, "Đã xóa khách hàng: " + c.fullName());
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void load() {
        String q = ApiClient.qs(Map.of("q", searchField.getText() == null ? "" : searchField.getText()));
        FxAsync.run(
                () -> session.api().get("/customers" + q, new TypeReference<List<Customer>>() {}),
                list -> table.setItems(FXCollections.observableArrayList(list)),
                err -> UiHelper.showError(banner, err)
        );
    }
}
