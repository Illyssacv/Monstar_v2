package com.monstaring.service;

import com.monstaring.dao.AppointmentDao;
import com.monstaring.dao.EmployeeDao;
import com.monstaring.dao.LeaveDao;
import com.monstaring.dao.PetDao;
import com.monstaring.dao.PetServiceDao;
import com.monstaring.dao.ScheduleDao;
import com.monstaring.db.Database;
import com.monstaring.dto.AppointmentRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Appointment;
import com.monstaring.model.Department;
import com.monstaring.model.Employee;
import com.monstaring.model.HotelBoard;
import com.monstaring.model.HotelRoom;
import com.monstaring.model.Leave;
import com.monstaring.model.Pet;
import com.monstaring.model.PetService;
import com.monstaring.model.Role;
import com.monstaring.model.Schedule;
import com.monstaring.model.ServiceDay;
import com.monstaring.model.ServiceDay.Groomer;
import com.monstaring.model.ServiceDay.Hours;
import com.monstaring.model.ServiceLine;
import com.monstaring.model.ShopAccount;
import com.monstaring.model.ShopServices;
import com.monstaring.model.ShopServices.Slot;
import com.monstaring.notify.CustomerMail;
import com.monstaring.notify.Mailer;
import com.monstaring.security.Session;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lịch hẹn dịch vụ và khách sạn thú cưng. Người nhận được lịch là nhân viên thuộc bộ phận Chăm sóc thú cưng.
 * Giờ làm theo ca đã phân; ngày chưa phân ca cho ai trong bộ phận thì coi như mọi người làm hết giờ mở cửa.
 * Trùng giờ được chặn hai lớp: khóa nhân viên (phòng) trước khi chọn, và ràng buộc EXCLUDE trong database.
 */
@Service
public class AppointmentService {

    private static final Log log = Log.of(AppointmentService.class);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("H:mm 'ngày' dd/MM/yyyy"), DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Giờ nhận và trả phòng khách sạn: phòng trả buổi trưa thì chiều nhận bé khác được. */
    static final LocalTime CHECK_IN = LocalTime.of(14, 0), CHECK_OUT = LocalTime.of(12, 0);
    private static final int SLOT_MINUTES = 60, LEAD_HOURS = 2, SHOP_DAYS_AHEAD = 30, STAFF_DAYS_AHEAD = 365, MAX_NIGHTS = 60, MAX_OPEN_PER_ACCOUNT = 3, HISTORY = 50, LIST_LIMIT = 100;
    private static final Map<String, Set<String>> NEXT = Map.of(
            "PENDING", Set.of("CONFIRMED", "CANCELLED"), "CONFIRMED", Set.of("DOING", "CANCELLED"),
            "DOING", Set.of("DONE", "CANCELLED"), "DONE", Set.of("CANCELLED"), "CANCELLED", Set.of());
    private static final Map<String, String> LABELS = Map.of("PENDING", "Chờ xác nhận", "CONFIRMED", "Đã xác nhận", "DOING", "Đang làm", "DONE", "Xong", "CANCELLED", "Đã hủy");

    private final Database db;
    private final LiveUpdates live;
    private final AppointmentDao dao;
    private final PetServiceDao serviceDao;
    private final PetDao petDao;
    private final PetProfiles pets;
    private final EmployeeDao employeeDao;
    private final ScheduleDao scheduleDao;
    private final LeaveDao leaveDao;
    private final InboxService inbox;
    private final Audit audit;
    private final CustomerMail customerMail;
    private final Mailer mailer;
    private final LocalTime opens, closes;

    public AppointmentService(Database db, LiveUpdates live, AppointmentDao dao, PetServiceDao serviceDao, PetDao petDao, PetProfiles pets, EmployeeDao employeeDao,
                              ScheduleDao scheduleDao, LeaveDao leaveDao, InboxService inbox, Audit audit, CustomerMail customerMail, Mailer mailer,
                              @Value("${services.open}") String open, @Value("${services.close}") String close) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.serviceDao = serviceDao;
        this.petDao = petDao;
        this.pets = pets;
        this.employeeDao = employeeDao;
        this.scheduleDao = scheduleDao;
        this.leaveDao = leaveDao;
        this.inbox = inbox;
        this.audit = audit;
        this.customerMail = customerMail;
        this.mailer = mailer;
        this.opens = LocalTime.parse(open.trim());
        this.closes = LocalTime.parse(close.trim());
        if (!closes.isAfter(opens)) throw new IllegalArgumentException("services.close phải sau services.open");
    }

    // ---------- Xem ----------

    public ServiceDay day(LocalDate date) throws SQLException {
        return db.run(c -> {
            List<Appointment> list = dao.findBetween(c, false, startOf(date), startOf(date.plusDays(1)));
            List<Groomer> groomers = new ArrayList<>(groomers(c, date));
            // Người đã rời bộ phận hoặc bị khóa mà còn lịch thì vẫn phải thấy để xếp lại
            for (Appointment a : list) {
                if (groomers.stream().noneMatch(g -> g.employeeId().equals(a.employeeId()))) groomers.add(new Groomer(a.employeeId(), a.employeeName(), false, List.of()));
            }
            return new ServiceDay(opens, closes, groomers, list);
        });
    }

    public HotelBoard hotel(LocalDate from, LocalDate to) throws SQLException {
        if (to.isBefore(from) || from.plusDays(62).isBefore(to)) throw ApiException.badRequest("Khoảng ngày không hợp lệ, tối đa 62 ngày");
        return db.run(c -> new HotelBoard(serviceDao.findRooms(c), dao.findBetween(c, true, startOf(from), startOf(to.plusDays(1)))));
    }

    public List<Appointment> pending() throws SQLException { return db.run(c -> dao.findPending(c, LIST_LIMIT)); }

    public List<Appointment> unpaid() throws SQLException { return db.run(c -> dao.findUnpaid(c, LIST_LIMIT)); }

    public Appointment get(long id) throws SQLException { return db.run(c -> dao.findById(c, id)).orElseThrow(() -> notFound(id)); }

    /** Việc trong ngày của người đang đăng nhập; người chăm sóc thấy thêm các bé đang ở khách sạn. */
    public List<Appointment> mine(Session s, LocalDate date) throws SQLException {
        return db.run(c -> dao.findForWorker(c, s.employeeId(), seesHotel(c, s), startOf(date), startOf(date.plusDays(1)))).stream().map(Appointment::forWorker).toList();
    }

    // ---------- Nhân viên đặt và đổi lịch ----------

    public Appointment create(AppointmentRequest r, int actorId) throws SQLException {
        String key = key("S" + actorId, r.requestId());
        long petId = Validate.required(r.petId(), "Thú cưng");
        long id = db.tx(c -> {
            Appointment sent = dao.findByRequest(c, key).orElse(null);
            if (sent != null) return sent.id();
            Plan plan = plan(c, pets.lock(c, petId), r, 0, false);
            long newId = dao.insert(c, petId, null, plan.employeeId, plan.roomId, plan.from, plan.to, "CONFIRMED", plan.note, key);
            dao.replaceServices(c, newId, plan.lines);
            tellGroomer(c, dao.findById(c, newId).orElseThrow(), "Bạn có lịch hẹn mới", actorId);
            return newId;
        });
        return published(id, "Đặt lịch hẹn");
    }

    /** Đổi giờ, người làm, phòng hoặc dịch vụ. Giá tính lại theo bảng giá và cân nặng hiện tại. */
    public Appointment update(long id, AppointmentRequest r, int actorId) throws SQLException {
        Appointment old = get(id);
        db.tx(c -> {
            Pet pet = pets.lock(c, old.petId());
            Plan plan = plan(c, pet, r, id, false);
            Appointment now = dao.lock(c, id).orElseThrow();        // khóa sau nhân viên và phòng, cùng thứ tự với lúc đặt
            if (!Set.of("PENDING", "CONFIRMED", "DOING").contains(now.status())) throw ApiException.conflict("Lịch này đã xong hoặc đã hủy, không đổi được");
            if (now.hotel() != (plan.roomId != null)) throw ApiException.badRequest("Không đổi giữa dịch vụ theo giờ và khách sạn. Hãy hủy rồi đặt lịch mới");
            dao.reschedule(c, id, plan.employeeId, plan.roomId, plan.from, plan.to, plan.note);
            dao.replaceServices(c, id, plan.lines);
            Appointment after = dao.findById(c, id).orElseThrow();
            boolean moved = !after.startsAt().isEqual(now.startsAt()) || !java.util.Objects.equals(after.employeeId(), now.employeeId());
            if (moved && !"PENDING".equals(now.status())) {
                if (now.employeeId() != null && !now.employeeId().equals(after.employeeId())) tellGroomer(c, now, "Lịch hẹn đã chuyển cho người khác", actorId);
                tellGroomer(c, after, "Lịch hẹn vừa đổi", actorId);
            }
            return null;
        });
        Appointment after = published(id, "Đổi lịch hẹn");
        if (!"PENDING".equals(after.status()) && (!after.startsAt().isEqual(old.startsAt()) || !after.endsAt().isEqual(old.endsAt()))) mail(after, "Lịch hẹn của " + after.petName() + " đã đổi giờ", "Cửa hàng vừa đổi lịch hẹn của bạn:");
        return after;
    }

    public Appointment changeStatus(long id, String status, String input, int actorId) throws SQLException {
        String next = Validate.oneOf(status, "Trạng thái", "CONFIRMED", "DOING", "DONE", "CANCELLED");
        String note = Validate.maxLength(Validate.trimToNull(input), "Ghi chú", 200);
        boolean changed = db.tx(c -> {
            Appointment a = dao.lock(c, id).orElseThrow(() -> notFound(id));
            if (a.status().equals(next)) return false;
            move(c, a, next, note);
            if ("CONFIRMED".equals(next)) tellGroomer(c, a, "Bạn có lịch hẹn mới", actorId);
            if ("CANCELLED".equals(next)) {
                if (note == null) throw ApiException.badRequest("Hãy ghi lý do hủy");
                audit.record(c, "Hủy lịch hẹn", a.petName() + ", " + when(a), names(a) + ", trước đó: " + LABELS.get(a.status()).toLowerCase() + " – " + note);
                if ("CONFIRMED".equals(a.status())) tellGroomer(c, a, "Lịch hẹn đã hủy", actorId);
            }
            return true;
        });
        Appointment after = published(id, "Lịch hẹn chuyển sang " + LABELS.get(next));
        if (changed && "CONFIRMED".equals(next)) mail(after, "Đã xác nhận lịch hẹn của " + after.petName(), "Cửa hàng đã nhận lịch hẹn của bạn:");
        if (changed && "CANCELLED".equals(next)) mail(after, "Lịch hẹn của " + after.petName() + " đã hủy", "Cửa hàng rất tiếc phải hủy lịch hẹn này. Lý do: " + note + ".");
        return after;
    }

    /** Người làm bấm bắt đầu và làm xong cho lịch của mình; các bé ở khách sạn thì ai trong bộ phận cũng bấm được. */
    public Appointment work(long id, String status, String input, Session s) throws SQLException {
        String next = Validate.oneOf(status, "Trạng thái", "DOING", "DONE");
        String note = Validate.maxLength(Validate.trimToNull(input), "Ghi chú", 200);
        db.tx(c -> {
            Appointment a = dao.lock(c, id).orElseThrow(() -> notFound(id));
            boolean allowed = a.hotel() ? seesHotel(c, s) : a.employeeId() == s.employeeId();
            if (!allowed) throw notFound(id);
            if (!a.status().equals(next)) move(c, a, next, note);
            return null;
        });
        return published(id, "Lịch hẹn chuyển sang " + LABELS.get(next)).forWorker();
    }

    private void move(Connection c, Appointment a, String next, String note) throws SQLException {
        if (!NEXT.get(a.status()).contains(next)) {
            throw ApiException.conflict("Lịch này đang ở bước \"" + LABELS.get(a.status()) + "\", không chuyển sang \"" + LABELS.get(next) + "\" được");
        }
        if (a.orderCode() != null) throw ApiException.conflict("Lịch này đã tính tiền ở hóa đơn " + a.orderCode() + ". Muốn hủy thì hủy hóa đơn trước");
        dao.setStatus(c, a.id(), next, note);
    }

    /** Đơn nghỉ vừa được duyệt: nhắc quầy xếp lại các lịch hẹn của người đó. */
    void leaveApproved(Connection c, Leave l) throws SQLException {
        LocalDate today = LocalDate.now(), from = l.startDate().isBefore(today) ? today : l.startDate();
        if (l.endDate().isBefore(from)) return;
        List<Appointment> open = dao.findOpenOf(c, l.employeeId(), startOf(from), startOf(l.endDate().plusDays(1)));
        if (open.isEmpty()) return;
        inbox.toRole(c, Role.CASHIER, "SERVICE", "Cần xếp lại " + open.size() + " lịch hẹn của " + l.employeeName(),
                Audit.cut(open.stream().map(a -> a.petName() + ", " + when(a)).collect(Collectors.joining("\n")), 1000), link(open.getFirst()));
    }

    // ---------- Khách trên web ----------

    public ShopServices shopServices() throws SQLException {
        return new ShopServices(db.run(serviceDao::findAll).stream().filter(PetService::online).toList(), opens, closes, mailer.configured());
    }

    /** Các giờ bắt đầu trong ngày; chỉ nói còn chỗ hay không, không lộ ai làm. */
    public List<Slot> slots(int serviceId, LocalDate date) throws SQLException {
        return db.run(c -> {
            PetService s = online(c, serviceId);
            if (s.hotel()) throw ApiException.badRequest("Khách sạn đặt theo ngày");
            if (date.isBefore(LocalDate.now()) || date.isAfter(LocalDate.now().plusDays(SHOP_DAYS_AHEAD))) return List.of();
            List<Groomer> groomers = groomers(c, date);
            List<Appointment> booked = dao.findBetween(c, false, startOf(date), startOf(date.plusDays(1))).stream().filter(a -> !"DONE".equals(a.status())).toList();
            OffsetDateTime earliest = OffsetDateTime.now().plusHours(LEAD_HOURS);
            List<Slot> slots = new ArrayList<>();
            for (int m = opens.toSecondOfDay() / 60; m + s.minutes() <= closes.toSecondOfDay() / 60; m += SLOT_MINUTES) {
                LocalTime time = LocalTime.ofSecondOfDay(m * 60L), end = time.plusMinutes(s.minutes());
                OffsetDateTime from = at(date, time), to = at(date, end);
                if (from.isBefore(earliest)) continue;
                boolean free = groomers.stream().anyMatch(g -> works(g, time, end)
                        && booked.stream().noneMatch(a -> a.employeeId().equals(g.employeeId()) && a.startsAt().isBefore(to) && a.endsAt().isAfter(from)));
                slots.add(new Slot(time, free));
            }
            return slots;
        });
    }

    public boolean roomFree(LocalDate from, LocalDate to) throws SQLException {
        int nights = nights(from, to);
        if (nights > MAX_NIGHTS) throw ApiException.badRequest("Mỗi lần ở tối đa " + MAX_NIGHTS + " đêm");
        return db.run(c -> {
            Set<Integer> busy = dao.findBusy(c, true, at(from, CHECK_IN), at(to, CHECK_OUT), 0);
            return serviceDao.findRooms(c).stream().anyMatch(x -> !busy.contains(x.id()));
        });
    }

    public List<Appointment> ofAccount(ShopAccount account) throws SQLException {
        return db.run(c -> dao.findByAccount(c, account.id(), HISTORY)).stream().map(Appointment::forCustomer).toList();
    }

    public Appointment book(ShopAccount account, AppointmentRequest r) throws SQLException {
        PetProfiles.requireContact(account);
        String key = key("A" + account.id(), r.requestId());
        long petId = Validate.required(r.petId(), "Bé");
        AppointmentRequest own = new AppointmentRequest(petId, r.serviceIds(), r.date(), r.time(), r.endDate(), null, null, r.note(), null, null);
        long id = db.tx(c -> {
            petDao.lockAccount(c, account.id());
            Appointment sent = dao.findByRequest(c, key).orElse(null);
            if (sent != null) return sent.id();
            pets.requireOwner(c, account, petId);
            if (dao.countOpenByAccount(c, account.id()) >= MAX_OPEN_PER_ACCOUNT) throw ApiException.conflict("Bạn đang có " + MAX_OPEN_PER_ACCOUNT + " lịch hẹn chưa xong. Hãy gọi cửa hàng nếu cần đặt thêm");
            Plan plan = plan(c, pets.lock(c, petId), own, 0, true);
            long newId = dao.insert(c, petId, account.id(), plan.employeeId, plan.roomId, plan.from, plan.to, "PENDING", plan.note, key);
            dao.replaceServices(c, newId, plan.lines);
            Appointment a = dao.findById(c, newId).orElseThrow();
            inbox.toRole(c, Role.CASHIER, "SERVICE", "Lịch hẹn mới từ web: " + a.petName(), names(a) + ", " + when(a), link(a));
            return newId;
        });
        return published(id, "Khách đặt lịch hẹn trên web").forCustomer();
    }

    /** Khách tự hủy khi chưa tới giờ hẹn. */
    public Appointment cancelBy(ShopAccount account, long id) throws SQLException {
        db.tx(c -> {
            if (!dao.accountOwns(c, id, account.id())) throw notFound(id);
            Appointment a = dao.lock(c, id).orElseThrow();
            if ("CANCELLED".equals(a.status())) return null;
            if (!Set.of("PENDING", "CONFIRMED").contains(a.status()) || a.startsAt().isBefore(OffsetDateTime.now())) {
                throw ApiException.conflict("Đã tới giờ hẹn nên không tự hủy được. Bạn gọi cửa hàng giúp nhé");
            }
            dao.setStatus(c, id, "CANCELLED", "Khách tự hủy trên web");
            inbox.toRole(c, Role.CASHIER, "SERVICE", "Khách hủy lịch hẹn: " + a.petName(), names(a) + ", " + when(a), link(a));
            if ("CONFIRMED".equals(a.status())) tellGroomer(c, a, "Lịch hẹn đã hủy", 0);
            return null;
        });
        return published(id, "Khách tự hủy lịch hẹn").forCustomer();
    }

    // ---------- Xếp lịch ----------

    private record Plan(Integer employeeId, Integer roomId, OffsetDateTime from, OffsetDateTime to, List<ServiceLine> lines, String note) {}

    /**
     * Kiểm tra yêu cầu và chọn người làm hoặc phòng. Gọi trong transaction: các nhân viên (phòng) liên quan bị khóa tới khi lưu xong.
     *
     * @param exceptId lịch đang đổi, 0 khi đặt mới
     */
    private Plan plan(Connection c, Pet pet, AppointmentRequest r, long exceptId, boolean byCustomer) throws SQLException {
        String note = Validate.maxLength(Validate.trimToNull(r.note()), "Ghi chú", 255);
        LocalDate date = Validate.required(r.date(), "Ngày"), today = LocalDate.now();
        if (r.serviceIds() == null || r.serviceIds().isEmpty()) throw ApiException.badRequest("Chưa chọn dịch vụ");
        List<PetService> services = new ArrayList<>();
        for (Integer id : new LinkedHashSet<>(r.serviceIds())) services.add(byCustomer ? online(c, Validate.required(id, "Dịch vụ")) : service(c, Validate.required(id, "Dịch vụ")));
        boolean hotel = services.getFirst().hotel();
        if (services.stream().anyMatch(s -> s.hotel() != hotel) || (hotel && services.size() > 1)) throw ApiException.badRequest("Khách sạn đặt riêng, không chung lịch với dịch vụ khác");
        if (exceptId == 0 && date.isBefore(today)) throw ApiException.badRequest("Ngày hẹn đã qua");
        if (date.isAfter(today.plusDays(byCustomer ? SHOP_DAYS_AHEAD : STAFF_DAYS_AHEAD))) throw ApiException.badRequest("Chỉ đặt trước tối đa " + (byCustomer ? SHOP_DAYS_AHEAD : STAFF_DAYS_AHEAD) + " ngày");

        int quantity = 1;
        OffsetDateTime from, to;
        Integer employeeId = null, roomId = null;
        if (hotel) {
            quantity = nights(date, Validate.required(r.endDate(), "Ngày trả"));
            if (quantity > MAX_NIGHTS) throw ApiException.badRequest("Mỗi lần ở tối đa " + MAX_NIGHTS + " đêm");
            from = at(date, CHECK_IN);
            to = at(r.endDate(), CHECK_OUT);
            if (byCustomer && from.isBefore(OffsetDateTime.now().plusHours(LEAD_HOURS))) throw tooSoon();
            roomId = pickRoom(c, r.roomId(), from, to, exceptId);
        } else {
            LocalTime time = Validate.required(r.time(), "Giờ");
            int minutes = services.stream().mapToInt(PetService::minutes).sum(), start = time.toSecondOfDay() / 60;
            if (time.getSecond() != 0 || time.getMinute() % 15 != 0) throw ApiException.badRequest("Giờ hẹn phải chia hết cho 15 phút");
            if (time.isBefore(opens) || start + minutes > closes.toSecondOfDay() / 60) throw ApiException.badRequest("Cửa hàng nhận dịch vụ từ " + opens + " tới " + closes + ", lịch này cần " + minutes + " phút");
            from = at(date, time);
            to = from.plusMinutes(minutes);
            if (byCustomer && from.isBefore(OffsetDateTime.now().plusHours(LEAD_HOURS))) throw tooSoon();
            employeeId = pickGroomer(c, r, date, time, time.plusMinutes(minutes), from, to, exceptId);
        }
        int count = quantity;
        List<ServiceLine> lines = services.stream().map(s -> {
            BigDecimal price = s.priceFor(pet.weightKg());
            return new ServiceLine(s.id(), null, s.name(), pet.name(), count, price, price.multiply(BigDecimal.valueOf(count)));
        }).toList();
        return new Plan(employeeId, roomId, from, to, lines, note);
    }

    private int pickGroomer(Connection c, AppointmentRequest r, LocalDate date, LocalTime time, LocalTime end, OffsetDateTime from, OffsetDateTime to, long exceptId) throws SQLException {
        // Khóa theo id tăng dần. Đơn nghỉ đang được duyệt cũng khóa nhân viên, nên phải đọc lịch nghỉ sau khi khóa
        List<Integer> ids = r.employeeId() != null ? List.of(r.employeeId()) : groomers(c, date).stream().map(Groomer::employeeId).sorted().toList();
        for (int id : ids) employeeDao.lock(c, id);
        List<Groomer> groomers = groomers(c, date);
        Set<Integer> busy = dao.findBusy(c, false, from, to, exceptId);
        if (r.employeeId() != null) {
            Groomer g = groomers.stream().filter(x -> x.employeeId().equals(r.employeeId())).findFirst()
                    .orElseThrow(() -> ApiException.badRequest("Nhân viên này không thuộc bộ phận " + Department.GROOMING.label() + " hoặc đã nghỉ việc"));
            if (busy.contains(g.employeeId())) throw ApiException.conflict(g.fullName() + " đã có lịch khác vào giờ này");
            if (!works(g, time, end) && !Boolean.TRUE.equals(r.confirmed())) {
                throw ApiException.needsConfirmation(g.fullName() + (g.onLeave() ? " nghỉ phép ngày này" : " không có ca làm vào giờ này"));
            }
            return g.employeeId();
        }
        Map<Integer, Long> load = dao.findBetween(c, false, startOf(date), startOf(date.plusDays(1))).stream().collect(Collectors.groupingBy(Appointment::employeeId, Collectors.counting()));
        return groomers.stream().filter(g -> ids.contains(g.employeeId()) && !busy.contains(g.employeeId()) && works(g, time, end))
                .min(Comparator.comparing((Groomer g) -> load.getOrDefault(g.employeeId(), 0L)).thenComparing(Groomer::employeeId)).map(Groomer::employeeId)
                .orElseThrow(() -> ApiException.conflict("Giờ này đã hết chỗ, hãy chọn giờ khác"));
    }

    private int pickRoom(Connection c, Integer wanted, OffsetDateTime from, OffsetDateTime to, long exceptId) throws SQLException {
        List<HotelRoom> rooms = serviceDao.lockRooms(c);
        Set<Integer> busy = dao.findBusy(c, true, from, to, exceptId);
        if (wanted != null) {
            HotelRoom room = rooms.stream().filter(x -> x.id().equals(wanted)).findFirst().orElseThrow(() -> ApiException.badRequest("Phòng này không còn dùng"));
            if (busy.contains(wanted)) throw ApiException.conflict("Phòng " + room.name() + " đã có bé khác trong những ngày này");
            return wanted;
        }
        return rooms.stream().map(HotelRoom::id).filter(x -> !busy.contains(x)).findFirst().orElseThrow(() -> ApiException.conflict("Những ngày này đã hết phòng"));
    }

    /** Người thuộc bộ phận chăm sóc và giờ làm của họ trong ngày. */
    private List<Groomer> groomers(Connection c, LocalDate date) throws SQLException {
        List<Employee> staff = employeeDao.findAll(c, null, false).stream().filter(e -> e.departments().contains(Department.GROOMING)).toList();
        Set<Integer> ids = staff.stream().map(Employee::id).collect(Collectors.toSet());
        List<Schedule> shifts = scheduleDao.findByRange(c, date, date, null).stream().filter(s -> ids.contains(s.employeeId())).toList();
        Set<Integer> away = leaveDao.findApproved(c, date, date, null).stream().map(Leave::employeeId).collect(Collectors.toSet());
        return staff.stream().map(e -> {
            boolean onLeave = away.contains(e.id());
            List<Hours> hours = onLeave ? List.of() : shifts.isEmpty() ? List.of(new Hours(opens, closes)) : merge(shifts.stream().filter(s -> s.employeeId().equals(e.id())).toList());
            return new Groomer(e.id(), e.fullName(), onLeave, hours);
        }).toList();
    }

    /** Gộp các ca nối tiếp nhau (sáng rồi chiều) thành một khoảng. */
    private static List<Hours> merge(List<Schedule> shifts) {
        List<Hours> result = new ArrayList<>();
        for (Schedule s : shifts.stream().sorted(Comparator.comparing(Schedule::startTime)).toList()) {
            Hours last = result.isEmpty() ? null : result.getLast();
            if (last == null || s.startTime().isAfter(last.to())) result.add(new Hours(s.startTime(), s.endTime()));
            else if (s.endTime().isAfter(last.to())) result.set(result.size() - 1, new Hours(last.from(), s.endTime()));
        }
        return result;
    }

    private static boolean works(Groomer g, LocalTime from, LocalTime to) {
        return g.hours().stream().anyMatch(h -> !from.isBefore(h.from()) && !to.isAfter(h.to()));
    }

    private boolean seesHotel(Connection c, Session s) throws SQLException {
        return s.role().atLeast(Role.CASHIER) || employeeDao.findById(c, s.employeeId()).orElseThrow().departments().contains(Department.GROOMING);
    }

    PetService service(Connection c, int id) throws SQLException {
        return serviceDao.findById(c, id).orElseThrow(() -> ApiException.badRequest("Dịch vụ #" + id + " không còn nữa"));
    }

    private PetService online(Connection c, int id) throws SQLException {
        return serviceDao.findById(c, id).filter(PetService::online).orElseThrow(() -> ApiException.badRequest("Dịch vụ này hiện không đặt được trên web"));
    }

    // ---------- Báo tin ----------

    private Appointment published(long id, String what) throws SQLException {
        live.publish(Topic.SERVICES, Topic.INBOX);
        log.info("{} #{}", what, id);
        return get(id);
    }

    /** Lịch của ngày đã qua thì chỉ là bổ sung sổ sách, không cần báo. */
    private void tellGroomer(Connection c, Appointment a, String title, int actorId) throws SQLException {
        if (a.employeeId() == null || a.employeeId() == actorId || a.endsAt().isBefore(startOf(LocalDate.now()))) return;
        inbox.toEmployee(c, a.employeeId(), "SERVICE", title, a.petName() + ": " + names(a) + ", " + when(a), "/my-work?date=" + day(a.startsAt()));
    }

    private void mail(Appointment a, String subject, String intro) throws SQLException {
        String email = db.run(c -> dao.findAccountEmail(c, a.id()));
        customerMail.later(email, subject, "%s\n\nBé: %s\nDịch vụ: %s\nThời gian: %s\nTạm tính: %s, trả tại quầy".formatted(intro, a.petName(), names(a), when(a), Audit.vnd(a.total())));
    }

    static String names(Appointment a) { return a.services().stream().map(ServiceLine::name).collect(Collectors.joining(", ")); }

    static String when(Appointment a) {
        return a.hotel() ? "từ " + DATE.format(day(a.startsAt())) + " tới " + DATE.format(day(a.endsAt())) : WHEN.format(a.startsAt().atZoneSameInstant(ZoneId.systemDefault()));
    }

    private static String link(Appointment a) { return (a.hotel() ? "/services?tab=hotel&date=" : "/services?date=") + day(a.startsAt()); }

    private static LocalDate day(OffsetDateTime t) { return t.atZoneSameInstant(ZoneId.systemDefault()).toLocalDate(); }

    private static OffsetDateTime at(LocalDate date, LocalTime time) { return date.atTime(time).atZone(ZoneId.systemDefault()).toOffsetDateTime(); }

    private static OffsetDateTime startOf(LocalDate date) { return at(date, LocalTime.MIN); }

    private static int nights(LocalDate from, LocalDate to) {
        int nights = Math.toIntExact(ChronoUnit.DAYS.between(from, to));
        if (nights < 1) throw ApiException.badRequest("Ngày trả phải sau ngày nhận");
        return nights;
    }

    private static String key(String who, String requestId) {
        String id = Validate.maxLength(Validate.trimToNull(requestId), "requestId", 40);
        return id == null ? null : who + ":" + id;
    }

    private static ApiException tooSoon() { return ApiException.badRequest("Bạn đặt trước ít nhất " + LEAD_HOURS + " tiếng giúp cửa hàng nhé"); }

    private static ApiException notFound(long id) { return ApiException.notFound("Không tìm thấy lịch hẹn #" + id); }
}
