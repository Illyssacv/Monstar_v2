package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.JsonUtil;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.monstaring.dto.ScanRequest;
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
 * Chấm công (quét thẻ NV001/NV002/NV003) + Lịch làm 7 ngày tới + Phân ca (Manager) + Bảng chấm công (Manager).
 */
public class AttendanceView extends VBox {

    private final SessionContext session;
    private final boolean isManager;
    private final Label banner = UiHelper.banner();
    private final TextField cardField = new TextField();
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

        // Scan box
        cardField.setPromptText("Quét mã thẻ nhân viên (mẫu: NV001, NV002, NV003) rồi nhấn Enter...");
        HBox.setHgrow(cardField, Priority.ALWAYS);
        cardField.setOnAction(e -> scanCard());
        Button scanBtn = UiHelper.primaryBtn("Chấm công");
        scanBtn.setOnAction(e -> scanCard());

        VBox scanCard = UiHelper.card(new HBox(8, cardField, scanBtn));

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
                scanCard,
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
            attendanceTable.getColumns().add(UiHelper.textCol("Check-in", r -> FormatUtil.time(r.checkIn()), 120));
            attendanceTable.getColumns().add(UiHelper.textCol("Check-out", r -> FormatUtil.time(r.checkOut()), 120));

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

    private void scanCard() {
        UiHelper.hideBanner(banner);
        String code = cardField.getText() == null ? "" : cardField.getText().trim();
        if (code.isEmpty()) return;

        FxAsync.run(
                () -> session.api().post("/attendance/scan", new ScanRequest(code), JsonNode.class),
                res -> {
                    String action = res.path("action").asText("");
                    Attendance rec = JsonUtil.MAPPER.convertValue(res.path("record"), Attendance.class);
                    String verb = "CHECK_IN".equals(action) ? "Check-in" : "Check-out";
                    String t = "CHECK_IN".equals(action) ? FormatUtil.time(rec.checkIn()) : FormatUtil.time(rec.checkOut());
                    UiHelper.showSuccess(banner, verb + ": " + rec.employeeName() + " lúc " + t);
                    cardField.clear();
                    loadAll();
                },
                err -> {
                    UiHelper.showError(banner, err);
                    cardField.clear();
                }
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
                datePicker.getValue()
        );
        FxAsync.run(
                () -> session.api().post("/schedules", req, Schedule.class),
                created -> {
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
