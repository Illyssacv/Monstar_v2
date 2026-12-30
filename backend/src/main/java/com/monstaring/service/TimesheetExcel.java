package com.monstaring.service;

import com.monstaring.model.Timesheet;
import com.monstaring.model.Timesheet.Day;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Bảng công tháng thành file .xlsx: trang tổng hợp và trang chi tiết từng ngày. Giờ công ghi dạng số thập phân để cộng được. */
final class TimesheetExcel {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private TimesheetExcel() {}

    static byte[] write(YearMonth month, List<Timesheet> rows) {
        var out = new ByteArrayOutputStream();
        try (var book = new Workbook(out, "Mon Staring", null)) {
            Worksheet s = sheet(book, "Tháng %02d-%d".formatted(month.getMonthValue(), month.getYear()), "Nhân viên", "Ngày công", "Giờ công", "Giờ ngoài lịch",
                    "Số lần trễ", "Phút trễ", "Số lần về sớm", "Phút về sớm", "Thiếu giờ ra", "Ca vắng", "Ngày nghỉ phép");
            int r = 1;
            for (Timesheet t : rows) {
                s.value(r, 0, t.employeeName());
                s.value(r, 1, t.workDays());
                hours(s, r, 2, t.workedMinutes());
                hours(s, r, 3, t.outsideMinutes());
                int[] rest = {t.lateCount(), t.lateMinutes(), t.earlyCount(), t.earlyMinutes(), t.missingCheckOuts(), t.absentShifts(), t.leaveDays()};
                for (int i = 0; i < rest.length; i++) s.value(r, i + 4, rest[i]);
                r++;
            }

            Worksheet d = sheet(book, "Chi tiết", "Nhân viên", "Ngày", "Ca", "Giờ vào", "Giờ ra", "Giờ công", "Giờ ngoài lịch", "Phút trễ", "Phút về sớm", "Ghi chú");
            r = 1;
            for (Timesheet t : rows) {
                for (Day day : t.days()) {
                    d.value(r, 0, t.employeeName());
                    d.value(r, 1, day.date());
                    d.style(r, 1).format("dd/mm/yyyy").set();
                    d.value(r, 2, String.join(", ", day.shifts()));
                    d.value(r, 3, time(day.checkIn()));
                    d.value(r, 4, time(day.checkOut()));
                    hours(d, r, 5, day.workedMinutes());
                    hours(d, r, 6, day.outsideMinutes());
                    d.value(r, 7, day.lateMinutes());
                    d.value(r, 8, day.earlyMinutes());
                    d.value(r, 9, note(day));
                    r++;
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Không ghi được file Excel", e);
        }
        return out.toByteArray();
    }

    private static String note(Day d) {
        List<String> notes = new ArrayList<>();
        if (d.onLeave()) notes.add("nghỉ phép");
        if (d.missingCheckOut()) notes.add("thiếu giờ ra");
        if (d.absentShifts() > 0) notes.add("vắng " + d.absentShifts() + " ca");
        if (d.editReason() != null) notes.add("quản lý sửa: " + d.editReason());
        return String.join("; ", notes);
    }

    private static Worksheet sheet(Workbook book, String name, String... columns) {
        Worksheet s = book.newWorksheet(name);
        for (int i = 0; i < columns.length; i++) {
            s.value(0, i, columns[i]);
            s.width(i, i == 0 ? 28 : columns[i].equals("Ghi chú") ? 40 : 15);
        }
        s.range(0, 0, 0, columns.length - 1).style().bold().set();
        s.freezePane(0, 1);
        return s;
    }

    private static void hours(Worksheet s, int row, int col, int minutes) {
        s.value(row, col, minutes / 60.0);
        s.style(row, col).format("0.00").set();
    }

    private static String time(OffsetDateTime t) { return t == null ? "" : TIME.format(t.atZoneSameInstant(ZoneId.systemDefault())); }
}
