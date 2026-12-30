package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.dto.EmployeeRequest;
import com.monstaring.model.Department;
import com.monstaring.model.Employee;
import com.monstaring.model.Role;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * UC-04 Quản lý nhân viên (Manager).
 */
public class EmployeesView extends VBox {

    private final SessionContext session;
    private final Label banner = UiHelper.banner();
    private final CheckBox showAllCheck = new CheckBox("Hiện cả tài khoản đã khóa");
    private final TableView<Employee> table = new TableView<>();
    private final VBox formCard = new VBox(12);

    private Employee editing = null;
    private final Label formTitle = UiHelper.sectionTitle("Thêm nhân viên");
    private final TextField fullNameField = new TextField();
    private final TextField usernameField = new TextField();
    private final PasswordField passwordField = new PasswordField();
    private final Map<Department, CheckBox> departmentChecks = new EnumMap<>(Department.class);
    private final ComboBox<Role> roleCombo = new ComboBox<>();
    private final TextField phoneField = new TextField();
    private final TextField emailField = new TextField();
    private final ComboBox<String> statusCombo = new ComboBox<>();
    private final VBox statusBox;

    public EmployeesView(SessionContext session) {
        this.session = session;
        UiHelper.pad(this);

        statusCombo.getItems().addAll("ACTIVE", "INACTIVE");
        statusCombo.setValue("ACTIVE");
        statusCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String s) {
                return "ACTIVE".equals(s) ? "Đang làm" : "Đã khóa";
            }

            @Override
            public String fromString(String s) {
                return s;
            }
        });
        statusBox = UiHelper.field("Trạng thái", statusCombo);

        Button addBtn = UiHelper.primaryBtn("+ Thêm nhân viên");
        addBtn.setOnAction(e -> openForm(null));
        HBox header = UiHelper.pageHeader("Nhân viên", addBtn);

        showAllCheck.setOnAction(e -> load());

        buildForm();
        buildTable();

        VBox.setVgrow(table, Priority.ALWAYS);
        getChildren().addAll(header, showAllCheck, banner, formCard, table);
        load();
    }

    private void buildForm() {
        formCard.getStyleClass().add("card");
        formCard.setVisible(false);
        formCard.setManaged(false);

        roleCombo.setItems(FXCollections.observableArrayList(Role.values()));
        roleCombo.setValue(Role.ASSISTANT);
        roleCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Role r) {
                return SessionContext.roleLabel(r);
            }

            @Override
            public Role fromString(String s) {
                return null;
            }
        });

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.add(UiHelper.field("Họ tên *", fullNameField), 0, 0);
        grid.add(UiHelper.field("Tên đăng nhập *", usernameField), 1, 0);
        grid.add(UiHelper.field("Mật khẩu (để trống = giữ khi sửa)", passwordField), 2, 0);
        grid.add(UiHelper.field("Vai trò", roleCombo), 0, 1);
        grid.add(UiHelper.field("Số điện thoại", phoneField), 1, 1);
        grid.add(UiHelper.field("Email (nhận thêm mã vào ca)", emailField), 2, 1);
        grid.add(statusBox, 0, 2);
        FlowPane departments = new FlowPane(14, 8);
        for (Department d : Department.values()) {
            CheckBox box = new CheckBox(d.label());
            departmentChecks.put(d, box);
            departments.getChildren().add(box);
        }
        grid.add(new VBox(4, new Label("Bộ phận"), departments), 1, 2, 2, 1);

        Button saveBtn = UiHelper.primaryBtn("Lưu");
        saveBtn.setOnAction(e -> save());
        Button cancelBtn = UiHelper.ghostBtn("Hủy");
        cancelBtn.setOnAction(e -> closeForm());

        formCard.getChildren().addAll(formTitle, grid, new HBox(8, saveBtn, cancelBtn));
    }

    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Chưa có nhân viên"));
        table.getColumns().add(UiHelper.textCol("Họ tên", Employee::fullName, 180));
        table.getColumns().add(UiHelper.textCol("Tài khoản", Employee::username, 130));
        table.getColumns().add(UiHelper.textCol("Vai trò", e -> SessionContext.roleLabel(e.role()), 110));
        table.getColumns().add(UiHelper.textCol("Bộ phận", e -> e.departments().stream().map(Department::label).collect(Collectors.joining(", ")), 180));
        table.getColumns().add(UiHelper.textCol("SĐT", Employee::phone, 120));

        TableColumn<Employee, String> statusCol = new TableColumn<>("Trạng thái");
        statusCol.setPrefWidth(110);
        statusCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().status()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setGraphic(null);
                    return;
                }
                boolean active = "ACTIVE".equals(status);
                setGraphic(UiHelper.badge(active ? "Đang làm" : "Đã khóa", active ? "badge-ok" : "badge-danger"));
            }
        });
        table.getColumns().add(statusCol);

        TableColumn<Employee, Void> actionCol = new TableColumn<>("Thao tác");
        actionCol.setPrefWidth(140);
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = UiHelper.smallGhostBtn("Sửa");
            private final Button lockBtn = UiHelper.smallDangerBtn("Khóa");
            private final HBox box = new HBox(6, editBtn, lockBtn);

            {
                box.setAlignment(Pos.CENTER_RIGHT);
                editBtn.setOnAction(e -> openForm(getTableView().getItems().get(getIndex())));
                lockBtn.setOnAction(e -> deactivate(getTableView().getItems().get(getIndex())));
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                Employee emp = getTableView().getItems().get(getIndex());
                lockBtn.setVisible("ACTIVE".equals(emp.status()));
                lockBtn.setManaged("ACTIVE".equals(emp.status()));
                setGraphic(box);
            }
        });
        table.getColumns().add(actionCol);
    }

    private void openForm(Employee e) {
        UiHelper.hideBanner(banner);
        this.editing = e;
        departmentChecks.forEach((d, box) -> box.setSelected(e != null && e.departments().contains(d)));
        if (e == null) {
            formTitle.setText("Thêm nhân viên");
            fullNameField.clear();
            usernameField.clear();
            usernameField.setDisable(false);
            passwordField.clear();
            roleCombo.setValue(Role.ASSISTANT);
            phoneField.clear();
            emailField.clear();
            statusCombo.setValue("ACTIVE");
            statusBox.setVisible(false);
            statusBox.setManaged(false);
        } else {
            formTitle.setText("Sửa nhân viên #" + e.id());
            fullNameField.setText(e.fullName());
            usernameField.setText(e.username());
            usernameField.setDisable(true);
            passwordField.clear();
            roleCombo.setValue(e.role());
            phoneField.setText(e.phone() == null ? "" : e.phone());
            emailField.setText(e.email() == null ? "" : e.email());
            statusCombo.setValue(e.status());
            statusBox.setVisible(true);
            statusBox.setManaged(true);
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
        EmployeeRequest req = new EmployeeRequest(
                fullNameField.getText().trim(),
                usernameField.getText().trim(),
                passwordField.getText().isEmpty() ? null : passwordField.getText(),
                roleCombo.getValue(),
                phoneField.getText().trim().isEmpty() ? null : phoneField.getText().trim(),
                emailField.getText().trim().isEmpty() ? null : emailField.getText().trim(),
                editing == null ? "ACTIVE" : statusCombo.getValue(),
                departmentChecks.entrySet().stream().filter(d -> d.getValue().isSelected()).map(Map.Entry::getKey).toList()
        );
        FxAsync.run(
                () -> editing == null
                        ? session.api().post("/employees", req, Employee.class)
                        : session.api().put("/employees/" + editing.id(), req, Employee.class),
                saved -> {
                    closeForm();
                    UiHelper.showSuccess(banner, "Đã lưu nhân viên: " + saved.fullName());
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void deactivate(Employee emp) {
        if (!UiHelper.confirm("Khóa tài khoản", "Khóa tài khoản " + emp.username() + "?")) return;
        FxAsync.runVoid(
                () -> session.api().delete("/employees/" + emp.id()),
                () -> {
                    UiHelper.showSuccess(banner, "Đã khóa tài khoản " + emp.username());
                    load();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void load() {
        String q = showAllCheck.isSelected() ? ApiClient.qs(Map.of("all", "true")) : "";
        FxAsync.run(
                () -> session.api().get("/employees" + q, new TypeReference<List<Employee>>() {}),
                list -> table.setItems(FXCollections.observableArrayList(list)),
                err -> UiHelper.showError(banner, err)
        );
    }
}
