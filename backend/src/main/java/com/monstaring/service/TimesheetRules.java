package com.monstaring.service;

import com.monstaring.model.Attendance;
import com.monstaring.model.Schedule;
import com.monstaring.model.Timesheet;
import com.monstaring.model.Timesheet.Day;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/** Cách tính giờ công, chỉ phụ thuộc dữ liệu đưa vào. Giờ làm theo múi giờ của máy chủ. */
final class TimesheetRules {

    private final int graceMinutes;
    private final LocalDateTime now;

    /** @param graceMinutes trễ hoặc về sớm không quá số phút này thì bỏ qua */
    TimesheetRules(int graceMinutes, LocalDateTime now) {
        this.graceMinutes = graceMinutes;
        this.now = now;
    }

    /** @param a null nếu ngày đó không vào ca */
    Day day(LocalDate date, List<Schedule> shifts, Attendance a, boolean onLeave) {
        List<Schedule> sorted = shifts.stream().sorted(Comparator.comparing(Schedule::startTime)).toList();
        List<String> names = sorted.stream().map(Schedule::shiftName).toList();
        LocalDateTime in = a == null ? null : local(a.checkIn()), out = a == null || a.checkOut() == null ? null : local(a.checkOut());
        // Hôm nay chưa ra ca là đang làm, từ ngày mai mới coi là quên
        boolean missing = in != null && out == null && date.isBefore(now.toLocalDate());

        int worked = 0, absent = 0, late = 0, early = 0;
        LocalDateTime firstStart = null, lastEnd = null;        // của các ca có mặt
        for (Schedule s : sorted) {
            LocalDateTime start = date.atTime(s.startTime()), end = date.atTime(s.endTime());
            boolean present = in != null && in.isBefore(end) && (out == null || out.isAfter(start));
            if (!present) {
                if (!onLeave && !end.isAfter(now)) absent++;    // ca chưa kết thúc thì chưa kết luận vắng
                continue;
            }
            if (out != null) worked += minutes(in.isAfter(start) ? in : start, out.isBefore(end) ? out : end);
            if (firstStart == null) firstStart = start;
            lastEnd = end;
        }
        if (firstStart != null && minutes(firstStart, in) > graceMinutes) late = minutes(firstStart, in);
        if (lastEnd != null && out != null && minutes(out, lastEnd) > graceMinutes) early = minutes(out, lastEnd);
        // Chưa ra ca thì các ca sau trong ngày chưa biết có làm hay không
        if (missing) absent = 0;
        int outside = sorted.isEmpty() && out != null ? minutes(in, out) : 0;
        return new Day(date, names, a == null ? null : a.checkIn(), a == null ? null : a.checkOut(), worked, outside, late, early,
                missing, absent, onLeave, a == null ? null : a.editReason());
    }

    static Timesheet total(int employeeId, String name, List<Day> days) {
        List<Day> shown = new ArrayList<>(days);
        shown.removeIf(d -> d.shifts().isEmpty() && d.checkIn() == null && !d.onLeave());
        return new Timesheet(employeeId, name, count(days, Day::workedMinutes), sum(days, Day::workedMinutes), sum(days, Day::outsideMinutes),
                count(days, Day::lateMinutes), sum(days, Day::lateMinutes), count(days, Day::earlyMinutes), sum(days, Day::earlyMinutes),
                count(days, d -> d.missingCheckOut() ? 1 : 0), sum(days, Day::absentShifts), count(days, d -> d.onLeave() ? 1 : 0), shown);
    }

    private static int sum(List<Day> days, ToIntFunction<Day> f) { return days.stream().mapToInt(f).sum(); }

    private static int count(List<Day> days, ToIntFunction<Day> f) { return (int) days.stream().filter(d -> f.applyAsInt(d) > 0).count(); }

    private static int minutes(LocalDateTime from, LocalDateTime to) { return (int) Math.max(0, Duration.between(from, to).toMinutes()); }

    private static LocalDateTime local(java.time.OffsetDateTime t) { return t.atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime(); }
}
