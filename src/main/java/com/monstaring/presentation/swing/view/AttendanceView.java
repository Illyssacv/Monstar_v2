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
    private final JTextField card = Ui.field("Mã thẻ, vd. NV001");
    private final BeanTable<Schedule> schedules = new BeanTable<Schedule>("Chưa có lịch làm")
            .col("Ngày", x -> Ui.date(x.workDate())).width(110)
            .col("Nhân viên", Schedule::employeeName).width(140)
            .col("Ca làm", Schedule::shiftName).width(80)
            .col("Giờ", x -> Ui.time(x.startTime()) + " – " + Ui.time(x.endTime())).width(120);
    private final BeanTable<Attendance> attendance = new BeanTable<Attendance>("Chưa có bản ghi chấm công")
            .col("Ngày", a -> Ui.date(a.workDate())).width(110)
            .col("Nhân viên", Attendance::employeeName).width(150)
            .col("Giờ vào", a -> Ui.time(a.checkIn())).width(80)
            .col("Giờ ra", a -> Ui.time(a.checkOut())).width(80);
    private final JComboBox<Employee> employee = Ui.combo(e -> e.fullName() + " (" + e.username() + ")", "-- Nhân viên --");
    private final JComboBox<ShiftType> shift = Ui.combo(t -> t.name() + " (" + Ui.time(t.startTime()) + "–" + Ui.time(t.endTime()) + ")", "-- Ca --");
    private final JSpinner workDate = Ui.dateSpinner(LocalDate.now());

    public AttendanceView(AppServices s) {
        super(new BorderLayout());
        this.s = s;
        this.manager = s.can(Role.MANAGER);

        card.setColumns(14);
        JButton scan = Ui.primary("Chấm công");
        scan.addActionListener(e -> scan());
        card.addActionListener(e -> scan());
        JPanel top = new JPanel(new BorderLayout(20, 0));
        top.setOpaque(false);
        top.add(Ui.titled(Ui.section("Quét thẻ vào / ra ca"), Ui.card(Ui.stack(card, Ui.row(scan)))), BorderLayout.WEST);

        JPanel tables = new JPanel(new GridLayout(1, 0, 20, 0));
        tables.setOpaque(false);
        if (manager) {
            JButton assign = Ui.primary("Phân ca");
            assign.addActionListener(e -> assign());
            top.add(Ui.titled(Ui.section("Phân ca cho nhân viên"), Ui.card(Ui.stack(
                    Ui.fields(3, "Nhân viên", employee, "Ca làm", shift, "Ngày làm", workDate), Ui.row(assign)))));

            JButton remove = Ui.danger("Xóa ca");
            remove.addActionListener(e -> deleteSchedule(schedules.selected()));
            schedules.enableWhenSelected(remove);
            tables.add(Ui.titled(Ui.bar(Ui.section("Lịch làm 7 ngày tới"), remove), schedules.scroll()));
            JPanel attHead = Ui.bar(Ui.section("Chấm công 7 ngày qua"), Ui.row());
            attHead.setPreferredSize(new Dimension(0, remove.getPreferredSize().height)); // hai bảng thẳng mép trên
            tables.add(Ui.titled(attHead, attendance.scroll()));
        } else {
            tables.add(Ui.titled(Ui.section("Lịch làm 7 ngày tới của bạn"), schedules.scroll()));
        }
        add(Ui.page(Ui.stack(Ui.header("Chấm công & lịch làm"), top), tables));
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
            String msg = (in ? "Vào ca: " : "Ra ca: ") + rec.employeeName() + " lúc "
                    + Ui.time(in ? rec.checkIn() : rec.checkOut());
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
        if (!Ui.confirm(this, "Xóa ca " + x.shiftName() + " ngày " + Ui.date(x.workDate()) + " của " + x.employeeName() + "?", "Xóa ca")) return;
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
