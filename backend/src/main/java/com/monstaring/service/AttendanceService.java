package com.monstaring.service;

import com.monstaring.dao.AttendanceDao;
import com.monstaring.dao.EmployeeDao;
import com.monstaring.db.Database;
import com.monstaring.dto.AttendanceRequest;
import com.monstaring.dto.PunchRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Attendance;
import com.monstaring.model.Employee;
import com.monstaring.model.StaffToday;
import com.monstaring.notify.CodeSender;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Vào ca bằng mã gửi vào hộp thư và email của nhân viên, ra ca, và quản lý sửa giờ công. Mỗi người một lượt mỗi ngày. */
@Service
public class AttendanceService {

    private static final Log log = Log.of(AttendanceService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm"), DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Database db;
    private final AttendanceDao dao;
    private final EmployeeDao employeeDao;
    private final PunchCodes codes;
    private final CodeSender sender;
    private final Audit audit;
    private final InboxService inbox;
    private final LiveUpdates live;

    public AttendanceService(Database db, AttendanceDao dao, EmployeeDao employeeDao, PunchCodes codes, CodeSender sender, Audit audit,
                             InboxService inbox, LiveUpdates live) {
        this.db = db;
        this.dao = dao;
        this.employeeDao = employeeDao;
        this.codes = codes;
        this.sender = sender;
        this.audit = audit;
        this.inbox = inbox;
        this.live = live;
    }

    /** Mọi nhân viên đang làm và giờ vào, ra hôm nay, để chọn tên ở máy chung. */
    public List<StaffToday> today() throws SQLException {
        return db.run(c -> dao.findStaffToday(c)).stream()
                .map(s -> new StaffToday(s.employee().id(), s.employee().fullName(), emailOf(s.employee()), s.checkIn(), s.checkOut())).toList();
    }

    /**
     * Mã luôn vào hộp thư trong app của nhân viên, và gửi thêm qua email nếu cửa hàng đã cài và nhân viên có đăng ký.
     *
     * @return {@code email}: địa chỉ đã gửi (đã che bớt), null nếu không gửi; {@code emailFailed}; {@code minutes} mã còn dùng được
     */
    public Map<String, Object> sendCode(Integer employeeId) throws SQLException {
        Employee e = activeEmployee(employeeId);
        String code = codes.create(e.id()), email = emailOf(e);
        live.publish(Topic.INBOX);
        boolean failed = false;
        if (email != null) {
            try {
                sender.send(e, code, PunchCodes.MINUTES);
            } catch (Exception ex) {        // mã vẫn có trong hộp thư
                failed = true;
                log.error("Không gửi được email mã chấm công cho nhân viên #{}", e.id(), ex);
            }
        }
        log.info("Đã tạo mã chấm công cho nhân viên #{}", e.id());
        Map<String, Object> result = new HashMap<>();
        result.put("email", failed ? null : email);
        result.put("emailFailed", failed);
        result.put("minutes", PunchCodes.MINUTES);
        return result;
    }

    /** Email nhận mã đã che bớt, null nếu cửa hàng chưa cài email hoặc nhân viên chưa đăng ký. */
    private String emailOf(Employee e) { return sender.configured() ? sender.contactOf(e) : null; }

    /**
     * Client nói rõ muốn vào hay ra ca, nên bấm đúp nút vào ca không thành ra ca ngay.
     *
     * @param currentEmployeeId người đang đăng nhập: tự ra ca thì không cần mã, vì đã đăng nhập bằng tài khoản của mình
     */
    public Attendance punch(PunchRequest r, int currentEmployeeId) throws SQLException {
        Employee e = activeEmployee(r.employeeId());
        boolean in = "CHECK_IN".equals(Validate.oneOf(r.action(), "Thao tác", "CHECK_IN", "CHECK_OUT"));
        db.run(c -> requireState(dao.findToday(c, e.id()).orElse(null), e, in));     // sai trạng thái thì khỏi tốn mã
        if (in || e.id() != currentEmployeeId) codes.use(e.id(), r.code());

        Attendance a = db.tx(c -> {
            Attendance now = requireState(dao.findToday(c, e.id()).orElse(null), e, in);
            int id = in ? dao.checkIn(c, e.id()) : now.id();
            if (!in) dao.checkOut(c, id);
            return dao.findById(c, id).orElseThrow();
        });
        live.publish(Topic.INBOX);      // mã vừa dùng biến khỏi hộp thư
        log.info("Nhân viên #{} {}", e.id(), in ? "vào ca" : "ra ca");
        return a;
    }

    private static Attendance requireState(Attendance today, Employee e, boolean in) {
        if (in && today != null) throw ApiException.conflict(e.fullName() + " đã vào ca hôm nay rồi");
        if (!in && today == null) throw ApiException.conflict(e.fullName() + " chưa vào ca hôm nay");
        if (!in && today.checkOut() != null) throw ApiException.conflict(e.fullName() + " đã ra ca hôm nay rồi");
        return today;
    }

    public List<Attendance> list(LocalDate from, LocalDate to, Integer employeeId) throws SQLException {
        return db.run(c -> dao.findByRange(c, from, to, employeeId));
    }

    /** Quản lý sửa giờ, hoặc ghi tay cho ngày chưa có lượt nào. Giờ cũ và lý do vào nhật ký. */
    public Attendance edit(AttendanceRequest r, int managerId) throws SQLException {
        int employeeId = Validate.required(r.employeeId(), "Nhân viên");
        LocalDate date = Validate.required(r.workDate(), "Ngày làm");
        String reason = Validate.maxLength(Validate.required(r.reason(), "Lý do"), "Lý do", 200);
        OffsetDateTime in = at(date, Validate.required(r.checkIn(), "Giờ vào")), out = r.checkOut() == null ? null : at(date, r.checkOut());
        if (out != null && !out.isAfter(in)) throw ApiException.badRequest("Giờ ra phải sau giờ vào");
        if ((out == null ? in : out).isAfter(OffsetDateTime.now())) throw ApiException.badRequest("Không ghi được giờ trong tương lai");

        Attendance saved = db.tx(c -> {
            Employee e = employeeDao.findById(c, employeeId).orElseThrow(() -> ApiException.notFound("Không tìm thấy nhân viên #" + employeeId));
            Attendance old = dao.findByDate(c, employeeId, date).orElse(null);
            int id = dao.save(c, employeeId, date, in, out, managerId, reason);
            audit.record(c, old == null ? "Ghi tay chấm công" : "Sửa chấm công", e.username(), "ngày %s, %s%s – %s".formatted(
                    DATE.format(date), old == null ? "" : range(old.checkIn(), old.checkOut()) + " → ", range(in, out), reason));
            inbox.toEmployee(c, employeeId, "ATTENDANCE", "Quản lý sửa giờ công ngày " + DATE.format(date), range(in, out) + ". Lý do: " + reason, "/attendance");
            return dao.findById(c, id).orElseThrow();
        });
        live.publish(Topic.INBOX);
        log.info("Quản lý #{} sửa công của nhân viên #{} ngày {}", managerId, employeeId, date);
        return saved;
    }

    private Employee activeEmployee(Integer id) throws SQLException {
        int employeeId = Validate.required(id, "Nhân viên");
        return db.run(c -> employeeDao.findById(c, employeeId)).filter(e -> "ACTIVE".equals(e.status()))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy nhân viên, hoặc tài khoản đã khóa"));
    }

    private static OffsetDateTime at(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }

    private static String range(OffsetDateTime in, OffsetDateTime out) { return time(in) + "–" + (out == null ? "?" : time(out)); }

    private static String time(OffsetDateTime t) { return TIME.format(t.atZoneSameInstant(ZoneId.systemDefault())); }
}
