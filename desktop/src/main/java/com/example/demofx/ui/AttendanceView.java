package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.ApiClientException;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.monstaring.dto.CodeRequest;
import com.monstaring.dto.PunchRequest;
import com.monstaring.dto.ScheduleRequest;
import com.monstaring.model.*;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Vào ca bằng mã gửi vào hộp thư và email, ra ca + Lịch làm 7 ngày tới + Phân ca (Manager) + Bảng chấm công (Manager).
 */
public class AttendanceView extends VBox {

    private final SessionContext session;
    private final boolean isManager;
    private final Label banner = UiHelper.banner();
    private final ComboBox<StaffToday> staffCombo = new ComboBox<>();
    private final TextField codeField = new TextField();
    private final Button sendCodeBtn = UiHelper.ghostBtn("Gửi mã");
    private final Button punchBtn = UiHelper.primaryBtn("Vào ca");
    private final Label punchState = new Label();
    private final TableView<Schedule> scheduleTable = new TableView<>();
    private final TableView<Attendance> attendanceTable = new TableView<>();

    // Manager schedule form
    private final ComboBox<Employee> empCombo = new ComboBox<>();
    private final ComboBox<ShiftType> shiftCombo = new ComboBox<>();
    private final DatePicker datePicker = new DatePicker(LocalDate.now());

    public AttendanceView(SessionContext session) {
        this.session = session;
        this.isManager = session.can(Role.MANAGER);
        UiHelper.pad(this);

        // Vào ca, ra ca
        staffCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(StaffToday s) {
                return s == null ? "-- Chọn nhân viên --" : s.fullName();
            }

            @Override
            public StaffToday fromString(String s) {
                return null;
            }
        });
        staffCombo.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(staffCombo, Priority.ALWAYS);
        staffCombo.valueProperty().addListener((obs, o, n) -> {
            if (n == null || o == null || !n.employeeId().equals(o.employeeId())) codeField.clear();
            showPunchState();
        });
        codeField.setPromptText("Mã 6 số vừa nhận");
        codeField.setPrefWidth(190);
        codeField.setOnAction(e -> punch());
        sendCodeBtn.setOnAction(e -> sendCode());
        punchBtn.setOnAction(e -> punch());
        punchState.getStyleClass().add("muted");
        VBox punchCard = UiHelper.card(new HBox(8, staffCombo, sendCodeBtn, codeField, punchBtn), punchState);

        // Schedule table
        scheduleTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        scheduleTable.setPrefHeight(210);
        scheduleTable.setPlaceholder(new Label("Chưa có lịch làm"));
        scheduleTable.getColumns().add(UiHelper.textCol("Ngày", s -> FormatUtil.date(s.workDate()), 110));
        scheduleTable.getColumns().add(UiHelper.textCol("Nhân viên", Schedule::employeeName, 180));
        scheduleTable.getColumns().add(UiHelper.textCol("Ca làm", Schedule::shiftName, 130));
        scheduleTable.getColumns().add(UiHelper.textCol("Giờ", s -> FormatUtil.time(s.startTime()) + " – " + FormatUtil.time(s.endTime()), 130));

        if (isManager) {
            TableColumn<Schedule, Void> delCol = new TableColumn<>("Thao tác");
            delCol.setPrefWidth(90);
            delCol.setCellFactory(col -> new TableCell<>() {
                private final Button delBtn = UiHelper.smallDangerBtn("Xóa");

                {
                    delBtn.setOnAction(e -> deleteSchedule(getTableView().getItems().get(getIndex())));
                }

                @Override
                protected void updateItem(Void item, boolean empty) {
                    super.updateItem(item, empty);
                    setGraphic(empty ? null : delBtn);
                }
            });
            scheduleTable.getColumns().add(delCol);
        }

        getChildren().addAll(
                UiHelper.pageHeader("Chấm công & Lịch làm"),
                punchCard,
                banner,
                UiHelper.sectionTitle("Lịch làm 7 ngày tới")
        );

        if (isManager) {
            getChildren().add(buildScheduleAssignBar());
        }

        getChildren().add(scheduleTable);

        if (isManager) {
            attendanceTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            attendanceTable.setPrefHeight(220);
            attendanceTable.setPlaceholder(new Label("Chưa có bản ghi chấm công"));
            attendanceTable.getColumns().add(UiHelper.textCol("Ngày", r -> FormatUtil.date(r.workDate()), 110));
            attendanceTable.getColumns().add(UiHelper.textCol("Nhân viên", Attendance::employeeName, 200));
            attendanceTable.getColumns().add(UiHelper.textCol("Giờ vào", r -> FormatUtil.time(r.checkIn()), 120));
            attendanceTable.getColumns().add(UiHelper.textCol("Giờ ra", r -> FormatUtil.time(r.checkOut()), 120));

            getChildren().addAll(UiHelper.sectionTitle("Bảng chấm công 7 ngày qua"), attendanceTable);
        }

        loadAll();
    }

    private HBox buildScheduleAssignBar() {
        empCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Employee e) {
                return e == null ? "-- Chọn nhân viên --" : e.fullName() + " (" + e.username() + ")";
            }

            @Override
            public Employee fromString(String s) {
                return null;
            }
        });
        shiftCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(ShiftType s) {
                return s == null ? "-- Chọn ca --" : s.name() + " (" + FormatUtil.time(s.startTime()) + "-" + FormatUtil.time(s.endTime()) + ")";
            }

            @Override
            public ShiftType fromString(String s) {
                return null;
            }
        });
        Button assignBtn = UiHelper.primaryBtn("+ Phân ca");
        assignBtn.setOnAction(e -> assignSchedule());

        HBox bar = new HBox(8, empCombo, shiftCombo, datePicker, assignBtn);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    private boolean working() {
        StaffToday s = staffCombo.getValue();
        return s != null && s.checkIn() != null && s.checkOut() == null;
    }

    /** Tự ra ca bằng tài khoản của mình thì không cần mã. */
    private boolean needsCode() {
        StaffToday s = staffCombo.getValue();
        return s != null && (!working() || !s.employeeId().equals(session.user().employeeId()));
    }

    private void showPunchState() {
        StaffToday s = staffCombo.getValue();
        boolean done = s != null && s.checkOut() != null;
        for (Control c : List.of(sendCodeBtn, codeField)) {
            c.setVisible(needsCode() && !done);
            c.setManaged(needsCode() && !done);
        }
        punchBtn.setDisable(s == null || done);
        punchBtn.setText(working() ? "Ra ca" : "Vào ca");
        if (s == null) punchState.setText("");
        else if (done) punchState.setText("Đã vào ca " + FormatUtil.time(s.checkIn()) + ", ra ca " + FormatUtil.time(s.checkOut()) + " hôm nay.");
        else if (working()) punchState.setText("Đang trong ca từ " + FormatUtil.time(s.checkIn()) + ".");
        else punchState.setText("Mã gửi vào Hộp thư trên web nhân viên" + (s.contact() == null ? "." : " và " + s.contact() + "."));
    }

    private void sendCode() {
        UiHelper.hideBanner(banner);
        StaffToday s = staffCombo.getValue();
        if (s == null) return;
        sendCodeBtn.setDisable(true);
        FxAsync.run(
                () -> session.api().post("/attendance/code", new CodeRequest(s.employeeId()), JsonNode.class),
                res -> {
                    sendCodeBtn.setDisable(false);
                    String email = res.path("email").isTextual() ? " và " + res.path("email").asText() : "";
                    UiHelper.showInfo(banner, "Đã gửi mã vào Hộp thư trên web của " + s.fullName() + email + ", dùng được trong " + res.path("minutes").asInt() + " phút."
                            + (res.path("emailFailed").asBoolean() ? " Không gửi được email." : ""));
                    codeField.requestFocus();
                },
                err -> {
                    sendCodeBtn.setDisable(false);
                    UiHelper.showError(banner, err);
                }
        );
    }

    private void punch() {
        UiHelper.hideBanner(banner);
        StaffToday s = staffCombo.getValue();
        if (s == null || punchBtn.isDisabled()) return;
        boolean out = working();
        PunchRequest req = new PunchRequest(s.employeeId(), out ? "CHECK_OUT" : "CHECK_IN", needsCode() ? codeField.getText() : null);
        punchBtn.setDisable(true);
        FxAsync.run(
                () -> session.api().post("/attendance/punch", req, Attendance.class),
                a -> {
                    UiHelper.showSuccess(banner, a.employeeName() + (out ? " ra ca lúc " + FormatUtil.time(a.checkOut()) : " vào ca lúc " + FormatUtil.time(a.checkIn())));
                    codeField.clear();
                    loadAll();
                },
                err -> {
                    punchBtn.setDisable(false);
                    UiHelper.showError(banner, err);
                }
        );
    }

    private void loadStaff() {
        FxAsync.run(
                () -> session.api().get("/attendance/today", new TypeReference<List<StaffToday>>() {}),
                list -> {
                    Integer id = staffCombo.getValue() == null ? session.user().employeeId() : staffCombo.getValue().employeeId();
                    staffCombo.setItems(FXCollections.observableArrayList(list));
                    staffCombo.setValue(list.stream().filter(s -> s.employeeId().equals(id)).findFirst().orElse(null));
                    showPunchState();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void assignSchedule() {
        UiHelper.hideBanner(banner);
        if (empCombo.getValue() == null || shiftCombo.getValue() == null || datePicker.getValue() == null) {
            UiHelper.showError(banner, "Vui lòng chọn nhân viên, ca làm và ngày làm.");
            return;
        }
        ScheduleRequest req = new ScheduleRequest(
                empCombo.getValue().id(),
                shiftCombo.getValue().id(),
                datePicker.getValue(),
                false
        );
        assign(req);
    }

    private void assign(ScheduleRequest req) {
        FxAsync.run(
                () -> {
                    try {
                        return session.api().post("/schedules", req, Schedule.class);
                    } catch (ApiClientException e) {
                        if (e.getStatus() != 428) throw e;
                        return null;        // trùng ngày nghỉ đã duyệt, hỏi lại quản lý
                    }
                },
                created -> {
                    if (created == null) {
                        if (UiHelper.confirm("Trùng ngày nghỉ phép", "Nhân viên này đã được duyệt nghỉ phép ngày đó. Vẫn phân ca?")) {
                            assign(new ScheduleRequest(req.employeeId(), req.shiftTypeId(), req.workDate(), true));
                        }
                        return;
                    }
                    UiHelper.showSuccess(banner, "Đã phân ca " + created.shiftName() + " cho " + created.employeeName());
                    loadSchedules();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void deleteSchedule(Schedule s) {
        if (!UiHelper.confirm("Xóa ca làm", "Xóa lịch " + s.shiftName() + " ngày " + FormatUtil.date(s.workDate()) + " của " + s.employeeName() + "?")) return;
        FxAsync.runVoid(
                () -> session.api().delete("/schedules/" + s.id()),
                () -> {
                    UiHelper.showSuccess(banner, "Đã xóa phân ca.");
                    loadSchedules();
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void loadAll() {
        loadStaff();
        loadSchedules();
        if (isManager) {
            FxAsync.run(
                    () -> session.api().get("/attendance", new TypeReference<List<Attendance>>() {}),
                    list -> attendanceTable.setItems(FXCollections.observableArrayList(list)),
                    err -> UiHelper.showError(banner, err)
            );
            FxAsync.run(
                    () -> session.api().get("/employees", new TypeReference<List<Employee>>() {}),
                    list -> empCombo.setItems(FXCollections.observableArrayList(list)),
                    err -> {}
            );
            FxAsync.run(
                    () -> session.api().get("/shift-types", new TypeReference<List<ShiftType>>() {}),
                    list -> shiftCombo.setItems(FXCollections.observableArrayList(list)),
                    err -> {}
            );
        }
    }

    private void loadSchedules() {
        String q = ApiClient.qs(Map.of("from", LocalDate.now().toString()));
        FxAsync.run(
                () -> session.api().get("/schedules" + q, new TypeReference<List<Schedule>>() {}),
                list -> scheduleTable.setItems(FXCollections.observableArrayList(list)),
                err -> UiHelper.showError(banner, err)
        );
    }
}
