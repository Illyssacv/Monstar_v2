package com.monstaring.presentation.swing.view;

import com.monstaring.application.AppServices;
import com.monstaring.application.dto.ScheduleRequest;
import com.monstaring.domain.model.*;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;

/** Quét thẻ chấm công, lịch làm 7 ngày tới; Manager: phân ca + bảng chấm công 7 ngày qua. */
public class AttendanceView extends JPanel {

    private final AppServices s;
    private final boolean manager;
    private final JTextField card = Ui.field("Quét mã thẻ nhân viên (mẫu: NV001, NV002, NV003) rồi Enter...");
    private final BeanTable<Schedule> schedules = new BeanTable<Schedule>("Chưa có lịch làm")
            .col("Ngày", x -> Ui.date(x.workDate()))
            .col("Nhân viên", Schedule::employeeName)
            .col("Ca làm", Schedule::shiftName)
            .col("Giờ", x -> Ui.time(x.startTime()) + " – " + Ui.time(x.endTime()));
    private final BeanTable<Attendance> attendance = new BeanTable<Attendance>("Chưa có bản ghi chấm công")
            .col("Ngày", a -> Ui.date(a.workDate()))
            .col("Nhân viên", Attendance::employeeName)
            .col("Check-in", a -> Ui.time(a.checkIn()))
            .col("Check-out", a -> Ui.time(a.checkOut()));
    private final JComboBox<Employee> employee = Ui.combo(e -> e.fullName() + " (" + e.username() + ")", "-- Nhân viên --");
    private final JComboBox<ShiftType> shift = Ui.combo(t -> t.name() + " (" + Ui.time(t.startTime()) + "–" + Ui.time(t.endTime()) + ")", "-- Ca --");
    private final JSpinner workDate = Ui.dateSpinner(LocalDate.now());

    public AttendanceView(AppServices s) {
        super(new BorderLayout());
        this.s = s;
        this.manager = s.can(Role.MANAGER);

        card.setColumns(36);
        JButton scan = Ui.primary("Chấm công");
        scan.addActionListener(e -> scan());
        card.addActionListener(e -> scan());
        JPanel top = Ui.stack(Ui.header("Chấm công & Lịch làm"), Ui.card(Ui.row(card, scan)));

        JPanel scheduleBox = new JPanel(new BorderLayout(0, 8));
        scheduleBox.setOpaque(false);
        if (manager) {
            JButton assign = Ui.primary("+ Phân ca");
            JButton remove = Ui.danger("Xóa ca đã chọn");
            assign.addActionListener(e -> assign());
            remove.addActionListener(e -> { if (schedules.selected() != null) deleteSchedule(schedules.selected()); });
            scheduleBox.add(Ui.stack(Ui.section("Lịch làm 7 ngày tới"), Ui.row(employee, shift, workDate, assign, remove)), BorderLayout.NORTH);
        } else {
            scheduleBox.add(Ui.section("Lịch làm 7 ngày tới của bạn"), BorderLayout.NORTH);
        }
        scheduleBox.add(schedules.scroll());

        JComponent center = scheduleBox;
        if (manager) {
            JPanel attBox = new JPanel(new BorderLayout(0, 8));
            attBox.setOpaque(false);
            attBox.add(Ui.section("Bảng chấm công 7 ngày qua"), BorderLayout.NORTH);
            attBox.add(attendance.scroll());
            JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, scheduleBox, attBox);
            split.setResizeWeight(0.5);
            split.setBorder(null);
            center = split;
        }
        add(Ui.page(top, center));
        load();
        SwingUtilities.invokeLater(card::requestFocusInWindow);
    }

    private void scan() {
        String code = Ui.str(card);
        if (code == null) return;
        card.setText("");
        Ui.run(this, () -> s.attendance.scan(code), res -> {
            Attendance rec = (Attendance) res.get("record");
            boolean in = "CHECK_IN".equals(res.get("action"));
            String msg = (in ? "Check-in: " : "Check-out: ") + rec.employeeName() + " lúc "
                    + Ui.time(in ? rec.checkIn() : rec.checkOut());
            JOptionPane.showMessageDialog(this, msg, "Chấm công", JOptionPane.INFORMATION_MESSAGE);
            Ui.ok(msg);
            load();
        });
    }

    private void assign() {
        Employee e = Ui.selected(employee);
        ShiftType t = Ui.selected(shift);
        if (e == null || t == null) {
            Ui.error(this, "Vui lòng chọn nhân viên, ca làm và ngày làm.");
            return;
        }
        ScheduleRequest req = new ScheduleRequest(e.id(), t.id(), Ui.date(workDate));
        Ui.run(this, () -> s.schedules.create(req), created -> {
            Ui.ok("Đã phân ca " + created.shiftName() + " ngày " + Ui.date(created.workDate()) + " cho " + created.employeeName());
            loadSchedules();
        });
    }

    private void deleteSchedule(Schedule x) {
        if (!Ui.confirm(this, "Xóa ca " + x.shiftName() + " ngày " + Ui.date(x.workDate()) + " của " + x.employeeName() + "?")) return;
        Ui.exec(this, () -> s.schedules.delete(x.id()), () -> {
            Ui.ok("Đã xóa phân ca.");
            loadSchedules();
        });
    }

    private void load() {
        loadSchedules();
        if (manager) {
            LocalDate today = LocalDate.now();
            Ui.run(this, () -> s.attendance.list(today.minusDays(6), today, null), attendance::setRows);
            Ui.run(this, () -> s.employees.list(null, false), list -> Ui.setItems(employee, list, true));
            Ui.run(this, s.schedules::shiftTypes, list -> Ui.setItems(shift, list, true));
        }
    }

    private void loadSchedules() {
        LocalDate today = LocalDate.now();
        // Không phải Manager thì chỉ xem lịch của mình
        Integer emp = manager ? null : s.user().employeeId();
        Ui.run(this, () -> s.schedules.list(today, today.plusDays(6), emp), schedules::setRows);
    }
}
