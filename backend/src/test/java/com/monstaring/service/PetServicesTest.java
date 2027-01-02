package com.monstaring.service;

import com.monstaring.dto.AppointmentRequest;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.FoodRequest;
import com.monstaring.dto.PetRequest;
import com.monstaring.dto.ReturnRequest;
import com.monstaring.dto.VaccinationRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.Appointment;
import com.monstaring.model.Order;
import com.monstaring.model.PetDetail;
import com.monstaring.model.PetService;
import com.monstaring.model.Role;
import com.monstaring.model.ShopAccount;
import com.monstaring.notify.Mailer;
import com.monstaring.security.Session;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/** Thú cưng, lịch hẹn, khách sạn, tính tiền dịch vụ và nhắc lịch. */
@Import(PetServicesTest.FakeMail.class)
class PetServicesTest extends DatabaseTest {

    /** Dịch vụ mẫu: tắm 60 phút, cắt tỉa 120 phút, vệ sinh 30 phút, khách sạn. Hai bé của khách 1 nặng 4,2 và 3,8 kg, bé Lu của khách 2 nặng 11 kg. */
    private static final int BATH = 1, TRIM = 2, EARS = 3, HOTEL = 4, MANAGER = 2, CASHIER = 3, GROOMER = 4, CUSTOMER = 1;
    private static final long MOCHI = 1, MIU = 2, LU = 3;
    private static final LocalDate DAY = LocalDate.now().plusDays(3);

    static class FakeMailer extends Mailer {
        final List<String> sent = new CopyOnWriteArrayList<>();
        boolean broken;

        FakeMailer() { super("", 587, "", "", "", true, "", "", "Mon Staring"); }

        @Override public boolean configured() { return true; }
        @Override public void send(String to, String subject, String text) throws Exception {
            if (broken) throw new java.io.IOException("máy chủ email không trả lời");
            sent.add(to + "|" + subject);
        }
    }

    @TestConfiguration
    static class FakeMail {
        @Bean @Primary FakeMailer fakeMailer() { return new FakeMailer(); }
    }

    @Autowired AppointmentService appointments;
    @Autowired PetProfiles pets;
    @Autowired PetServiceCatalog catalog;
    @Autowired PetReminders reminders;
    @Autowired OrderService orders;
    @Autowired ReportService reports;
    @Autowired LeaveService leaves;
    @Autowired FakeMailer mail;

    @BeforeEach
    void clean() throws Exception {
        execute("DELETE FROM shop_accounts");
        execute("DELETE FROM employee_leaves");
        execute("DELETE FROM schedules");
        execute("DELETE FROM inbox_messages");
        execute("DELETE FROM pet_vaccinations");
        execute("UPDATE pets SET weight_kg = 4.2, food_product_id = NULL, food_days = NULL, remind_food = FALSE, remind_vaccine = TRUE WHERE id = 1");
        execute("UPDATE employees SET departments = '{SALES}' WHERE id = 3");
        mail.sent.clear();
        mail.broken = false;
    }

    /** Lịch hẹn và thú cưng trỏ vào hóa đơn và khách, nên gỡ ra trước khi {@code DatabaseTest} xóa các bảng đó. */
    @AfterEach
    void removePets() throws SQLException {
        execute("DELETE FROM order_services");
        execute("DELETE FROM appointments");
        execute("DELETE FROM pets WHERE id > 3");
    }

    // ---------- Trùng giờ ----------

    @Test
    void oneGroomerNeverGetsTwoPetsAtOnce() throws Exception {
        assertEquals(1, together(8, i -> appointments.create(groom(i % 2 == 0 ? MOCHI : LU, "9:00", BATH), CASHIER)));
        execute("UPDATE employees SET departments = '{SALES,GROOMING}' WHERE id = 3");
        assertEquals(1, together(8, i -> appointments.create(groom(MIU, "9:30", BATH), CASHIER)), "người thứ hai còn rảnh");
        assertEquals(409, status(() -> appointments.create(groom(MIU, "9:30", EARS), CASHIER)));
        assertEquals(1, number("SELECT count(*) FROM appointments WHERE employee_id = 4"));
        appointments.create(groom(MIU, "10:00", EARS), CASHIER);        // người đầu xong lúc 10:00 nên nhận tiếp được
    }

    @Test
    void databaseItselfRefusesOverlaps() throws Exception {
        Appointment a = appointments.create(groom(MOCHI, "9:00", TRIM), CASHIER);
        String copy = "INSERT INTO appointments (pet_id, employee_id, starts_at, ends_at) SELECT pet_id, employee_id, starts_at + interval '%d minutes', ends_at + interval '%d minutes' FROM appointments WHERE id = " + a.id();
        assertEquals("23P01", assertThrows(SQLException.class, () -> execute(copy.formatted(60, 60))).getSQLState());
        execute(copy.formatted(120, 120));
    }

    @Test
    void movingAndCancellingFreesTheSlot() throws Exception {
        Appointment a = appointments.create(groom(MOCHI, "9:00", BATH), CASHIER);
        assertEquals(409, status(() -> appointments.create(groom(LU, "9:00", BATH), CASHIER)));
        appointments.update(a.id(), groom(MOCHI, "9:30", BATH), CASHIER);       // chồng lên chính nó thì được
        Appointment b = appointments.create(groom(LU, "8:30", BATH), CASHIER);
        assertEquals(409, status(() -> appointments.update(b.id(), groom(LU, "9:00", BATH), CASHIER)));
        assertEquals(400, status(() -> appointments.changeStatus(a.id(), "CANCELLED", " ", CASHIER)), "hủy phải có lý do");
        appointments.changeStatus(a.id(), "CANCELLED", "Khách bận", CASHIER);
        appointments.update(b.id(), groom(LU, "9:00", BATH), CASHIER);
        assertEquals(409, status(() -> appointments.changeStatus(a.id(), "CONFIRMED", null, CASHIER)));
    }

    @Test
    void badTimesAreRejected() {
        for (String time : List.of("7:00", "17:30", "9:10")) assertEquals(400, status(() -> appointments.create(groom(MOCHI, time, BATH), CASHIER)), time);
        assertEquals(400, status(() -> appointments.create(request(MOCHI, List.of(BATH), LocalDate.now().minusDays(1), "9:00", null, null, null), CASHIER)));
        assertEquals(400, status(() -> appointments.create(request(MOCHI, List.of(BATH, HOTEL), DAY, "9:00", DAY.plusDays(1), null, null), CASHIER)));
        assertEquals(400, status(() -> appointments.create(request(MOCHI, List.of(), DAY, "9:00", null, null, null), CASHIER)));
        assertEquals(404, status(() -> appointments.create(groom(999, "9:00", BATH), CASHIER)));
    }

    // ---------- Ca làm, nghỉ phép ----------

    @Test
    void shiftsAndLeavesLimitWhoIsOffered() throws Exception {
        execute("UPDATE employees SET departments = '{GROOMING}' WHERE id = 3");
        execute("INSERT INTO schedules (employee_id, shift_type_id, work_date) SELECT 3, id, CURRENT_DATE + 3 FROM shift_types WHERE name = 'Ca sáng'");
        Appointment a = appointments.create(groom(MOCHI, "9:00", BATH), CASHIER);
        assertEquals(CASHIER, a.employeeId(), "người không có ca thì không được xếp");
        assertEquals(409, status(() -> appointments.create(groom(LU, "9:00", BATH), CASHIER)));
        AppointmentRequest offShift = request(LU, List.of(BATH), DAY, "9:00", null, GROOMER, null);
        assertEquals(428, status(() -> appointments.create(offShift, CASHIER)));
        AppointmentRequest agreed = request(LU, List.of(BATH), DAY, "9:00", null, GROOMER, true);
        assertEquals(GROOMER, appointments.create(agreed, CASHIER).employeeId());
        execute("UPDATE employees SET departments = '{SALES}' WHERE id = 3");
        assertEquals(400, status(() -> appointments.create(request(MIU, List.of(BATH), DAY, "11:00", null, CASHIER, true), CASHIER)), "không thuộc bộ phận chăm sóc");
        assertEquals(2, appointments.day(DAY).groomers().size(), "người đã rời bộ phận còn lịch thì vẫn hiện");
    }

    @Test
    void approvedLeaveWarnsAboutBookings() throws Exception {
        appointments.create(groom(MOCHI, "9:00", BATH), CASHIER);
        execute("INSERT INTO employee_leaves (employee_id, start_date, end_date, reason) VALUES (4, CURRENT_DATE + 3, CURRENT_DATE + 3, 'x')");
        execute("DELETE FROM inbox_messages");
        leaves.decide(number("SELECT max(id) FROM employee_leaves"), new com.monstaring.dto.LeaveDecision(true, null), MANAGER);
        assertEquals(2, number("SELECT count(*) FROM inbox_messages WHERE kind = 'SERVICE' AND title LIKE 'Cần xếp lại 1 lịch hẹn%'"), "quản lý và thu ngân");
        assertEquals(409, status(() -> appointments.create(groom(LU, "13:00", BATH), CASHIER)));
        assertTrue(appointments.slots(BATH, DAY).stream().noneMatch(s -> s.free()));
    }

    // ---------- Khách sạn ----------

    @Test
    void hotelNeverOverfills() throws Exception {
        assertEquals(3, together(8, i -> appointments.create(stay(1 + i % 3, DAY, 2), CASHIER)), "có ba phòng");
        assertFalse(appointments.roomFree(DAY.plusDays(1), DAY.plusDays(3)));
        assertTrue(appointments.roomFree(DAY.plusDays(2), DAY.plusDays(3)), "trưa trả phòng, chiều nhận bé khác");
        Appointment next = appointments.create(stay(LU, DAY.plusDays(2), 3), CASHIER);
        assertEquals(3, next.services().getFirst().quantity());
        assertEquals(new BigDecimal("750000"), next.total());
        assertEquals(409, status(() -> catalog.deleteRoom(next.roomId())));
        assertEquals(400, status(() -> appointments.create(stay(LU, DAY, 0), CASHIER)));
        assertEquals(400, status(() -> appointments.create(stay(LU, DAY, 61), CASHIER)));
        assertEquals(400, status(() -> appointments.roomFree(DAY, DAY.plusDays(61))));
        assertEquals(400, status(() -> appointments.roomFree(DAY, java.time.LocalDate.MAX)), "ngày quá xa thì từ chối, không lỗi máy chủ");
    }

    // ---------- Người làm ----------

    @Test
    void workersSeeOnlyTheirJobsWithoutContacts() throws Exception {
        Appointment a = appointments.create(groom(MOCHI, "9:00", BATH), CASHIER);
        appointments.create(stay(LU, DAY, 1), CASHIER);
        List<Appointment> mine = appointments.mine(session(GROOMER, Role.ASSISTANT), DAY);
        assertEquals(2, mine.size());
        Appointment job = mine.stream().filter(x -> x.id().equals(a.id())).findFirst().orElseThrow();
        assertEquals("Sữa tắm yến mạch", job.allergies());
        for (Object hidden : new Object[]{job.ownerName(), job.ownerPhone(), job.customerId(), job.total(), job.services().getFirst().unitPrice()}) assertNull(hidden);

        execute("UPDATE employees SET departments = '{}' WHERE id = 4");
        assertEquals(1, appointments.mine(session(GROOMER, Role.ASSISTANT), DAY).size(), "ngoài bộ phận thì không thấy khách sạn");
        execute("UPDATE employees SET departments = '{PACKING,STOCK,DELIVERY,GROOMING}' WHERE id = 4");
        assertEquals(404, status(() -> appointments.work(a.id(), "DOING", null, session(MANAGER, Role.MANAGER))), "không phải lịch của người này");
        assertEquals(409, status(() -> appointments.work(a.id(), "DONE", null, session(GROOMER, Role.ASSISTANT))), "phải bắt đầu trước");
        appointments.work(a.id(), "DOING", null, session(GROOMER, Role.ASSISTANT));
        appointments.work(a.id(), "DONE", "Lông rối sau tai", session(GROOMER, Role.ASSISTANT));
        assertEquals("Lông rối sau tai", pets.get(MOCHI).history().getFirst().resultNote());
        assertEquals(List.of(a.id()), appointments.unpaid().stream().map(Appointment::id).toList());
    }

    // ---------- Tính tiền ----------

    @Test
    void oneInvoiceHoldsServicesAndProducts() throws Exception {
        Appointment a = done(MOCHI, "9:00", TRIM);
        BigDecimal before = spent();
        Order o = orders.checkout(sale(List.of(new CheckoutRequest.Line(PRODUCT, 1)), "0", List.of(a.id()), List.of(new CheckoutRequest.ServiceItem(EARS, "LARGE", 2))), CASHIER);
        assertEquals(new BigDecimal("1050000"), o.totalAmount());        // 420.000 + 430.000 + 2 × 100.000
        assertEquals(2, o.services().size());
        assertEquals("Mochi", o.services().getFirst().petName());
        assertEquals(before.add(o.totalAmount()), spent(), "dịch vụ cũng tính vào chi tiêu và hạng");
        assertEquals(19, stock(PRODUCT));
        assertTrue(appointments.unpaid().isEmpty());
        assertEquals(409, status(() -> orders.checkout(sale(List.of(), "0", List.of(a.id()), null), CASHIER)), "không tính tiền hai lần");
        assertEquals(409, status(() -> appointments.changeStatus(a.id(), "CANCELLED", "Nhầm", CASHIER)), "đã tính tiền thì hủy hóa đơn trước");

        orders.changeStatus(o.id(), "CANCELLED", null, CASHIER);
        assertEquals(before, spent());
        assertEquals(20, stock(PRODUCT));
        assertEquals(List.of(a.id()), appointments.unpaid().stream().map(Appointment::id).toList());
        assertEquals(new BigDecimal("430000"), orders.checkout(sale(List.of(), "0", List.of(a.id()), null), CASHIER).finalAmount(), "tính tiền lại được");
    }

    @Test
    void twoCountersCannotChargeTheSameVisit() throws Exception {
        Appointment a = done(MOCHI, "9:00", BATH);
        assertEquals(1, together(6, i -> orders.checkout(sale(List.of(new CheckoutRequest.Line(1 + i % 2, 1)), "0", List.of(a.id()), null), CASHIER)));
        assertEquals(1, count("order_services"));
        assertEquals(39, stock(PRODUCT) + stock(OTHER_PRODUCT), "lần bị từ chối thì trả lại kho");
    }

    @Test
    void unfinishedOrUnknownServicesCannotBeSold() throws Exception {
        Appointment a = appointments.create(groom(MOCHI, "9:00", BATH), CASHIER);
        assertEquals(409, status(() -> orders.checkout(sale(List.of(), "0", List.of(a.id()), null), CASHIER)));
        assertEquals(400, status(() -> orders.checkout(sale(List.of(), "0", List.of(999L), null), CASHIER)));
        assertEquals(400, status(() -> orders.checkout(sale(List.of(), "0", null, List.of(new CheckoutRequest.ServiceItem(BATH, "HUGE", 1))), CASHIER)));
        assertEquals(400, status(() -> orders.checkout(sale(List.of(), "0", null, List.of(new CheckoutRequest.ServiceItem(BATH, "SMALL", 0))), CASHIER)));
        assertEquals(400, status(() -> orders.checkout(sale(List.of(), "0", List.of(), List.of()), CASHIER)));
        assertEquals(0, count("orders"));
    }

    @Test
    void returnsAndReportsKeepServicesApart() throws Exception {
        execute("UPDATE stock_batches SET unit_cost = 300000 WHERE product_id = 1");
        // Hàng 840.000, dịch vụ 180.000 × 2 = 360.000, giảm 120.000 (10%)
        Order o = orders.checkout(sale(List.of(new CheckoutRequest.Line(PRODUCT, 2)), "120000", null, List.of(new CheckoutRequest.ServiceItem(BATH, "SMALL", 2))), CASHIER);
        assertReport("324000", "756000", "156000");
        Order after = orders.returnItems(o.id(), new ReturnRequest(List.of(new CheckoutRequest.Line(PRODUCT, 1)), "CASH", null, null), CASHIER);
        assertEquals(new BigDecimal("378000"), after.refundedAmount());
        assertReport("324000", "378000", "78000");
        orders.returnItems(o.id(), new ReturnRequest(List.of(new CheckoutRequest.Line(PRODUCT, 1)), "CASH", null, null), CASHIER);
        assertReport("324000", "0", "0");
        assertTrue(reports.excel(LocalDate.now(), LocalDate.now()).length > 1000);
        orders.changeStatus(o.id(), "CANCELLED", null, CASHIER);
        assertEquals(List.of(), reports.sales(LocalDate.now(), LocalDate.now()).get("services"));
    }

    // ---------- Giá ----------

    @Test
    void priceFollowsWeightUntilWorkIsDone() throws Exception {
        Appointment a = appointments.create(groom(MOCHI, "9:00", BATH), CASHIER);
        assertEquals(new BigDecimal("180000"), a.total());
        for (var e : Map.of("4.9", "180000", "5", "250000", "15", "250000", "15.1", "350000").entrySet()) {
            pets.update(MOCHI, pet(e.getKey()));
            assertEquals(new BigDecimal(e.getValue()), appointments.get(a.id()).total(), e.getKey() + " kg");
        }
        appointments.changeStatus(a.id(), "DOING", null, CASHIER);
        appointments.changeStatus(a.id(), "DONE", null, CASHIER);
        BigDecimal agreed = appointments.get(a.id()).total();
        pets.update(MOCHI, pet("4.9"));
        assertEquals(agreed, appointments.get(a.id()).total(), "làm xong rồi thì giữ giá");
    }

    @Test
    void newPricesDoNotTouchBookedVisits() throws Exception {
        Appointment a = appointments.create(groom(MOCHI, "9:00", BATH), CASHIER);
        PetService old = catalog.list().stream().filter(s -> s.id() == BATH).findFirst().orElseThrow();
        BigDecimal more = new BigDecimal("200000");
        catalog.update(BATH, new PetService(null, old.name(), "GROOM", 60, more, more, more, true));
        assertEquals(new BigDecimal("180000"), appointments.get(a.id()).total());
        catalog.update(BATH, old);
        assertEquals(409, status(() -> catalog.update(BATH, new PetService(null, "x", "HOTEL", null, more, more, more, true))));
        assertEquals(400, status(() -> catalog.create(new PetService(null, "Lẻ phút", "GROOM", 50, more, more, more, true))));
    }

    // ---------- Khách trên web ----------

    @Test
    void customersOnlyReachTheirOwnPets() throws Exception {
        ShopAccount an = account("an@example.com", "0912345678"), binh = account("binh@example.com", "0944555666");     // An khai đúng số của khách 1
        PetDetail own = pets.createFor(an, new PetRequest(2, "Bông", "CAT", null, null, null, new BigDecimal("4"), null, "Cá", "ghi chú giả", null, null));
        long id = own.pet().id();
        assertEquals(List.of(id), pets.ofAccount(an).stream().map(p -> p.pet().id()).toList(), "không thấy Mochi và Miu của cùng số điện thoại");
        assertEquals(CUSTOMER, pets.get(id).pet().customerId(), "không gắn được vào khách khác");
        assertNull(pets.get(id).pet().staffNote());
        pets.update(id, new PetRequest(null, "Bông", "CAT", null, null, null, new BigDecimal("4"), null, "Cá", "Hay cào", null, null));
        assertNull(pets.ofAccount(an).getFirst().pet().staffNote());
        assertNull(pets.ofAccount(an).getFirst().pet().ownerName(), "tên trong hồ sơ ở quầy có thể là của người khác");
        pets.updateFor(an, id, new PetRequest(null, "Bông", "CAT", null, null, null, new BigDecimal("4"), null, "Cá", null, null, null));
        assertEquals("Hay cào", pets.get(id).pet().staffNote(), "khách sửa không làm mất ghi chú nội bộ");

        for (long other : new long[]{id, MOCHI}) {
            assertEquals(404, status(() -> pets.updateFor(binh, other, pet("5"))));
            assertEquals(404, status(() -> { pets.deleteFor(binh, other); return 0; }));
            assertEquals(404, status(() -> appointments.book(binh, groom(other, "9:00", BATH))));
        }
        Appointment a = appointments.book(an, groom(id, "9:00", BATH));
        assertEquals(404, status(() -> appointments.cancelBy(binh, a.id())));
        assertEquals(List.of(), appointments.ofAccount(binh));
        assertNull(a.employeeName());
        assertEquals(409, status(() -> { pets.deleteFor(an, id); return 0; }), "còn lịch hẹn");
    }

    @Test
    void webBookingWaitsForConfirmation() throws Exception {
        ShopAccount an = account("an@example.com", "0933111222");
        long id = webPet(an);
        AppointmentRequest r = new AppointmentRequest(id, List.of(BATH), DAY, LocalTime.of(9, 0), null, 1, null, "Bé nhát", "lan-1", true);
        Appointment a = appointments.book(an, r);
        assertEquals(a.id(), appointments.book(an, r).id(), "gửi lại không đặt hai lần");
        assertEquals("PENDING", a.status());
        assertEquals(GROOMER, appointments.get(a.id()).employeeId(), "khách không tự chọn được nhân viên");
        assertEquals(2, number("SELECT count(*) FROM inbox_messages WHERE title LIKE 'Lịch hẹn mới từ web%'"));
        assertEquals(0, appointments.mine(session(GROOMER, Role.ASSISTANT), DAY).size());
        assertFalse(appointments.slots(BATH, DAY).stream().filter(s -> s.time().equals(LocalTime.of(9, 0))).findFirst().orElseThrow().free());

        appointments.changeStatus(a.id(), "CONFIRMED", null, CASHIER);
        waitForMail(1);
        assertTrue(mail.sent.getFirst().startsWith("an@example.com|Đã xác nhận"));
        assertEquals(1, number("SELECT count(*) FROM inbox_messages WHERE employee_id = 4 AND title = 'Bạn có lịch hẹn mới'"));
        assertEquals("CANCELLED", appointments.cancelBy(an, a.id()).status());
        assertTrue(appointments.slots(BATH, DAY).stream().allMatch(s -> s.free()));
    }

    @Test
    void webBookingLimits() throws Exception {
        ShopAccount an = account("an@example.com", "0933111222");
        long id = webPet(an);
        assertEquals(3, together(8, i -> appointments.book(an, request(id, List.of(EARS), DAY.plusDays(i), "9:00", null, null, null))), "mỗi tài khoản tối đa ba lịch");
        execute("DELETE FROM appointments");
        assertEquals(400, status(() -> appointments.book(an, request(id, List.of(BATH), LocalDate.now().plusDays(31), "9:00", null, null, null))));
        execute("UPDATE services SET online = FALSE WHERE id = " + EARS);
        assertEquals(400, status(() -> appointments.book(an, groom(id, "9:00", EARS))));
        assertTrue(appointments.shopServices().services().stream().noneMatch(s -> s.id() == EARS));
        execute("UPDATE services SET online = TRUE WHERE id = " + EARS);
        ShopAccount unnamed = new ShopAccount(an.id(), an.email(), null, null, null);
        assertEquals(400, status(() -> appointments.book(unnamed, groom(id, "9:00", BATH))), "cửa hàng phải gọi được cho khách");
        for (int i = 1; i < 10; i++) webPet(an);
        assertEquals(409, status(() -> webPet(an)));
    }

    // ---------- Nhắc lịch ----------

    @Test
    void remindersGoOutOnce() throws Exception {
        execute("UPDATE customers SET email = 'mai@example.com' WHERE id = 1");
        execute("UPDATE customers SET email = NULL WHERE id = 2");
        LocalDate today = LocalDate.now();
        pets.addVaccination(MOCHI, new VaccinationRequest("Dại", today.minusDays(400), today.minusDays(5)), CASHIER);
        pets.addVaccination(MOCHI, new VaccinationRequest("dại", today.minusDays(358), today.plusDays(7)), CASHIER);
        pets.addVaccination(MOCHI, new VaccinationRequest("5 bệnh", today.minusDays(100), today.plusDays(8)), CASHIER);
        pets.addVaccination(LU, new VaccinationRequest("Dại", today.minusDays(358), today.plusDays(7)), CASHIER);
        assertEquals(2, pets.get(MOCHI).pet().dueCount(), "mũi cũ cùng loại không tính");
        mail.broken = true;
        assertThrows(Exception.class, () -> reminders.sendEmails());
        mail.broken = false;
        assertEquals(1, reminders.sendEmails(), "lần gửi hỏng được gửi lại");
        assertEquals(0, reminders.sendEmails());
        assertEquals(List.of("mai@example.com|Mochi sắp tới lịch tiêm dại"), mail.sent);
        assertEquals(2, reminders.tellCounter(today));
        assertEquals(0, reminders.tellCounter(today));
        assertEquals(2, number("SELECT count(*) FROM inbox_messages WHERE body LIKE '%Lu: Dại còn 7 ngày%'"), "bé không có email thì quầy gọi");
        assertEquals(400, status(() -> pets.addVaccination(MOCHI, new VaccinationRequest("Dại", today.plusDays(1), null), CASHIER)));
        assertEquals(400, status(() -> pets.addVaccination(MOCHI, new VaccinationRequest("Dại", today, today), CASHIER)));
    }

    @Test
    void foodReminderFollowsPurchases() throws Exception {
        execute("UPDATE customers SET email = 'mai@example.com' WHERE id = 1");
        pets.setFood(MOCHI, new FoodRequest(PRODUCT, 30, true));
        assertEquals(0, reminders.sendEmails(), "chưa mua lần nào");
        buyFood(75);
        buyFood(28);
        PetDetail p = pets.get(MOCHI);
        assertEquals(LocalDate.now().plusDays(2), p.pet().food().nextOn());
        assertEquals(47, p.suggestedDays());
        assertEquals(List.of(MOCHI), pets.search(null, null, true).stream().map(x -> x.id()).toList());
        assertEquals(1, reminders.sendEmails());
        assertEquals(0, reminders.sendEmails());
        buyFood(27);
        assertEquals(1, reminders.sendEmails(), "mua lần mới thì nhắc lần mới");
        pets.setFood(MOCHI, new FoodRequest(PRODUCT, 30, false));
        assertEquals(0, reminders.sendEmails());
        assertNull(pets.setFood(MOCHI, new FoodRequest(null, null, true)).pet().food());
        assertEquals(400, status(() -> pets.setFood(MOCHI, new FoodRequest(PRODUCT, 2, true))));
    }

    // ---------- Helper ----------

    private void buyFood(int daysAgo) throws Exception {
        Order o = orders.checkout(sale(List.of(new CheckoutRequest.Line(PRODUCT, 1)), "0", null, null), CASHIER);
        execute("ALTER TABLE orders DISABLE TRIGGER trg_orders_upd");
        execute("UPDATE orders SET updated_at = now() - interval '" + daysAgo + " days' WHERE id = " + o.id());
        execute("ALTER TABLE orders ENABLE TRIGGER trg_orders_upd");
    }

    private void assertReport(String services, String goods, String profit) throws SQLException {
        var rows = (List<?>) reports.sales(LocalDate.now(), LocalDate.now()).get("services");
        assertEquals(new BigDecimal(services), ((Map<?, ?>) rows.getFirst()).get("revenue"));
        var t = reports.profit(LocalDate.now(), LocalDate.now()).summary();
        assertEquals(List.of(new BigDecimal(goods), new BigDecimal(profit)), List.of(t.revenue(), t.profit()));
    }

    private Appointment done(long pet, String time, int service) throws SQLException {
        Appointment a = appointments.create(groom(pet, time, service), CASHIER);
        appointments.changeStatus(a.id(), "DOING", null, CASHIER);
        return appointments.changeStatus(a.id(), "DONE", null, CASHIER);
    }

    private static CheckoutRequest sale(List<CheckoutRequest.Line> items, String discount, List<Long> visits, List<CheckoutRequest.ServiceItem> services) {
        return new CheckoutRequest(CUSTOMER, items, new BigDecimal(discount), "CASH", null, null, null, null, null, null, visits, services);
    }

    private BigDecimal spent() throws SQLException {
        return db.run(c -> {
            var rs = c.createStatement().executeQuery("SELECT COALESCE(sum(total_amount - discount), 0) FROM orders WHERE status = 'PAID' AND customer_id = 1");
            rs.next();
            return rs.getBigDecimal(1);
        });
    }

    private ShopAccount account(String email, String phone) throws SQLException {
        int id = db.run(c -> {
            var ps = c.prepareStatement("INSERT INTO shop_accounts (email, full_name, phone) VALUES (?, 'Người Web', ?) RETURNING id");
            ps.setString(1, email);
            ps.setString(2, phone);
            var rs = ps.executeQuery();
            rs.next();
            return rs.getInt(1);
        });
        return new ShopAccount((long) id, email, "Người Web", phone, null);
    }

    private long webPet(ShopAccount a) throws SQLException { return pets.createFor(a, pet("4")).pet().id(); }

    private static PetRequest pet(String weight) {
        return new PetRequest(null, "Mochi", "DOG", "Poodle", "MALE", null, new BigDecimal(weight), true, "Sữa tắm yến mạch", null, null, null);
    }

    private static AppointmentRequest groom(long pet, String time, int service) { return request(pet, List.of(service), DAY, time, null, null, null); }

    private static AppointmentRequest stay(long pet, LocalDate from, int nights) { return request(pet, List.of(HOTEL), from, null, from.plusDays(nights), null, null); }

    private static AppointmentRequest request(long pet, List<Integer> services, LocalDate date, String time, LocalDate end, Integer employee, Boolean confirmed) {
        return new AppointmentRequest(pet, services, date, time == null ? null : LocalTime.parse(time.length() == 4 ? "0" + time : time), end, employee, null, null, null, confirmed);
    }

    private static Session session(int employeeId, Role role) { return new Session("t", employeeId, "u", "U", role, false); }

    private void waitForMail(int expected) throws InterruptedException {
        for (int i = 0; i < 50 && mail.sent.size() < expected; i++) Thread.sleep(20);
        assertEquals(expected, mail.sent.size());
    }

    private interface Job { Object run(int i) throws Exception; }

    /** Chạy cùng lúc, trả về số lần thành công. Bị từ chối phải là 409, lỗi khác (kể cả deadlock) thì test hỏng. */
    private static int together(int n, Job job) throws Exception {
        List<Callable<Integer>> work = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int index = i;
            work.add(() -> {
                try {
                    job.run(index);
                    return 1;
                } catch (ApiException e) {
                    assertEquals(409, e.getStatus(), e.getMessage());
                    return 0;
                }
            });
        }
        int ok = 0;
        try (var pool = Executors.newFixedThreadPool(n)) {
            for (var f : pool.invokeAll(work)) ok += f.get();
        }
        return ok;
    }

    private interface Call { Object run() throws Exception; }

    private static int status(Call call) { return assertThrows(ApiException.class, call::run).getStatus(); }
}
