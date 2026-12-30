package com.monstaring.service;

import com.monstaring.dao.BatchDao;
import com.monstaring.dao.InboxDao;
import com.monstaring.dao.LeaveDao;
import com.monstaring.dao.OnlineOrderDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.dao.ReportDao;
import com.monstaring.dao.ScheduleDao;
import com.monstaring.db.Database;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Department;
import com.monstaring.model.Role;
import com.monstaring.model.Timesheet;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Sáng nào cũng gửi quản lý báo cáo của ngày hôm trước, và gửi bộ phận kiểm kho hàng cần xem. Kiểm tra định kỳ thay vì hẹn đúng giờ, nên máy chủ tắt lúc sáng
 * thì bật lên vẫn gửi; mỗi người chỉ nhận một lần cho mỗi ngày.
 */
@Component
public class DailyReport {

    private static final Log log = Log.of(DailyReport.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int FROM_HOUR = 6, EXPIRY_DAYS = 30;

    private final Database db;
    private final LiveUpdates live;
    private final InboxDao inboxDao;
    private final ReportDao reportDao;
    private final ProductDao productDao;
    private final BatchDao batchDao;
    private final OnlineOrderDao onlineOrderDao;
    private final LeaveDao leaveDao;
    private final ScheduleDao scheduleDao;
    private final TimesheetService timesheets;
    private final InboxService inbox;

    public DailyReport(Database db, LiveUpdates live, InboxDao inboxDao, ReportDao reportDao, ProductDao productDao, BatchDao batchDao,
                       OnlineOrderDao onlineOrderDao, LeaveDao leaveDao, ScheduleDao scheduleDao, TimesheetService timesheets, InboxService inbox) {
        this.db = db;
        this.live = live;
        this.inboxDao = inboxDao;
        this.reportDao = reportDao;
        this.productDao = productDao;
        this.batchDao = batchDao;
        this.onlineOrderDao = onlineOrderDao;
        this.leaveDao = leaveDao;
        this.scheduleDao = scheduleDao;
        this.timesheets = timesheets;
        this.inbox = inbox;
    }

    @Scheduled(fixedDelay = 10, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    void run() {
        LocalDateTime now = LocalDateTime.now();
        if (now.getHour() < FROM_HOUR) return;
        try {
            send(now.toLocalDate().minusDays(1));
            sendStockList(now.toLocalDate());
            inbox.deleteOld();
        } catch (Exception e) {
            log.warn("Chưa gửi được báo cáo ngày, sẽ thử lại sau", e);
        }
    }

    /** @return số quản lý vừa nhận báo cáo này */
    int send(LocalDate day) throws SQLException {
        if (db.run(c -> inboxDao.countBySource(c, "REPORT:" + day)) > 0) return 0;     // tính cả tháng công khá nặng, gửi rồi thì thôi
        String body = write(day);
        int sent = db.run(c -> inboxDao.insert(c, null, Role.MANAGER, "REPORT", "Báo cáo ngày " + DATE.format(day), body, "/reports", "REPORT:" + day));
        if (sent > 0) {
            live.publish(Topic.INBOX);
            log.info("Đã gửi báo cáo ngày {} cho {} quản lý", day, sent);
        }
        return sent;
    }

    /** Danh sách hàng cần xem cho bộ phận kiểm kho, không có gì thì không gửi. */
    int sendStockList(LocalDate day) throws SQLException {
        int sent = db.run(c -> {
            List<String> lines = new ArrayList<>();
            productDao.findLowStock(c).forEach(p -> lines.add("Sắp hết: " + p.name() + ", còn " + p.sellableQuantity() + " " + p.unit()));
            batchDao.findExpiring(c, EXPIRY_DAYS).forEach(b -> lines.add((b.expiresOn().isBefore(day) ? "Đã hết hạn: " : "Sắp hết hạn: ")
                    + b.productName() + ", " + b.remaining() + " " + b.unit() + ", hạn " + DATE.format(b.expiresOn())));
            if (lines.isEmpty()) return 0;
            return inboxDao.insertForDepartments(c, List.of(Department.STOCK), null, "STOCK", "Kiểm kho ngày " + DATE.format(day), Audit.cut(String.join("\n", lines), 1000), "/inventory", "STOCK:" + day);
        });
        if (sent > 0) live.publish(Topic.INBOX);
        return sent;
    }

    private String write(LocalDate day) throws SQLException {
        List<Timesheet.Day> work = timesheets.month(YearMonth.from(day), null).stream()
                .flatMap(t -> t.days().stream()).filter(d -> d.date().equals(day)).toList();
        return db.run(c -> {
            List<String> lines = new ArrayList<>();
            Map<String, Object> sales = reportDao.summary(c, day, day);
            lines.add("Doanh thu " + Audit.vnd((BigDecimal) sales.get("revenue")) + ", " + sales.get("orderCount") + " hóa đơn.");
            String top = reportDao.topProducts(c, day, day, 3).stream().map(p -> p.get("name") + " (" + p.get("quantity") + ")").collect(Collectors.joining(", "));
            if (!top.isEmpty()) lines.add("Bán chạy: " + top + ".");
            lines.add("Nhân viên: %d người đi làm, %d ca vắng, %d người quên ra ca.".formatted(work.stream().filter(d -> d.checkIn() != null).count(),
                    work.stream().mapToInt(Timesheet.Day::absentShifts).sum(), work.stream().filter(Timesheet.Day::missingCheckOut).count()));
            lines.add("Kho hiện tại: %d mặt hàng sắp hết, %d lô hết hạn hoặc còn dưới %d ngày.".formatted(
                    productDao.findLowStock(c).size(), batchDao.findExpiring(c, EXPIRY_DAYS).size(), EXPIRY_DAYS));
            lines.add("Đang chờ xử lý: %d đơn online, %d đơn nghỉ phép.".formatted(onlineOrderDao.findRecent(c, "PENDING", 200).size(),
                    leaveDao.findRecent(c, null, 200).stream().filter(l -> "PENDING".equals(l.status())).count()));
            int uncovered = scheduleDao.findUncovered(c, LocalDate.now()).size();
            if (uncovered > 0) lines.add("Còn " + uncovered + " ca sắp tới chưa có người thay.");
            return String.join("\n", lines);
        });
    }
}
