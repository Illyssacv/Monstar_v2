package com.monstaring.service;

import com.monstaring.dao.InboxDao;
import com.monstaring.dao.PetDao;
import com.monstaring.dao.PetDao.Reminder;
import com.monstaring.db.Database;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Role;
import com.monstaring.notify.Mailer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Nhắc lịch tiêm và nhắc mua lại thức ăn: gửi email cho chủ, và mỗi sáng gửi quầy danh sách bé vừa tới hạn để gọi những người không có email.
 * Mỗi mũi tiêm, mỗi lần mua thức ăn chỉ nhắc một lần. Khách tắt được từng loại nhắc cho từng bé.
 */
@Component
public class PetReminders {

    private static final Log log = Log.of(PetReminders.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int VACCINE_DAYS = 7, FOOD_DAYS = 3, FROM_HOUR = 8, TO_HOUR = 20;

    private final Database db;
    private final LiveUpdates live;
    private final PetDao dao;
    private final InboxDao inboxDao;
    private final Mailer mailer;
    private final String shopUrl;

    public PetReminders(Database db, LiveUpdates live, PetDao dao, InboxDao inboxDao, Mailer mailer, @Value("${shop.url}") String shopUrl) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.inboxDao = inboxDao;
        this.mailer = mailer;
        this.shopUrl = shopUrl.trim().replaceAll("/+$", "");
    }

    @Scheduled(fixedDelay = 30, initialDelay = 3, timeUnit = TimeUnit.MINUTES)
    void run() {
        LocalDateTime now = LocalDateTime.now();
        if (now.getHour() < FROM_HOUR || now.getHour() >= TO_HOUR) return;
        try {
            tellCounter(now.toLocalDate());
            int sent = sendEmails();
            if (sent > 0) log.info("Đã gửi {} email nhắc lịch thú cưng", sent);
        } catch (Exception e) {
            log.warn("Chưa nhắc được lịch thú cưng, sẽ thử lại sau", e);
        }
    }

    /** @return số người ở quầy vừa nhận danh sách của ngày này */
    int tellCounter(LocalDate day) throws SQLException {
        int sent = db.run(c -> {
            List<String> lines = dao.findDueToday(c, day);
            return lines.isEmpty() ? 0 : inboxDao.insert(c, null, Role.CASHIER, "SERVICE", lines.size() + " bé tới lịch cần nhắc", Audit.cut(String.join("\n", lines), 1000), "/pets?due=1", "PETS:" + day);
        });
        if (sent > 0) live.publish(Topic.INBOX);
        return sent;
    }

    /** @return số email đã gửi; máy chủ email lỗi thì dừng, phần còn lại để lần sau */
    int sendEmails() throws Exception {
        if (!mailer.configured()) return 0;
        int sent = 0;
        for (Reminder r : db.run(c -> dao.findVaccineReminders(c, VACCINE_DAYS))) {
            if (!db.run(c -> dao.claimVaccine(c, r.sourceId()))) continue;
            try {
                send(r, r.petName() + " sắp tới lịch tiêm " + r.what(), "Bé " + r.petName() + " có lịch " + r.what() + " vào ngày " + DATE.format(r.dueOn()) + ".\nBạn sắp xếp đưa bé đi đúng hẹn nhé.");
            } catch (Exception e) {
                db.run(c -> { dao.releaseVaccine(c, r.sourceId()); return null; });
                throw e;
            }
            sent++;
        }
        for (Reminder r : db.run(c -> dao.findFoodReminders(c, FOOD_DAYS))) {
            if (!db.run(c -> dao.claimFood(c, r.sourceId(), r.lastOn()))) continue;
            try {
                send(r, "Thức ăn của " + r.petName() + " sắp hết", r.what() + " của bé " + r.petName() + " có thể hết vào khoảng ngày " + DATE.format(r.dueOn()) + ".\nBạn đặt sớm để bé không bị thiếu bữa nhé.");
            } catch (Exception e) {
                db.run(c -> { dao.releaseFood(c, r.sourceId()); return null; });
                throw e;
            }
            sent++;
        }
        return sent;
    }

    private void send(Reminder r, String subject, String text) throws Exception {
        String site = shopUrl.isEmpty() ? "" : "\n\nXem thêm: " + shopUrl;
        mailer.send(r.email(), subject, text + site + "\n\nKhông muốn nhận nhắc lịch nữa: tắt trong hồ sơ của bé trên web, hoặc báo cửa hàng.\n\n" + mailer.shopName());
    }
}
