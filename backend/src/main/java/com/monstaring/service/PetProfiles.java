package com.monstaring.service;

import com.monstaring.dao.AppointmentDao;
import com.monstaring.dao.CustomerDao;
import com.monstaring.dao.PetDao;
import com.monstaring.dao.ProductDao;
import com.monstaring.db.Database;
import com.monstaring.dto.FoodRequest;
import com.monstaring.dto.PetRequest;
import com.monstaring.dto.VaccinationRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Appointment;
import com.monstaring.model.Customer;
import com.monstaring.model.Pet;
import com.monstaring.model.PetDetail;
import com.monstaring.model.ShopAccount;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/**
 * Hồ sơ thú cưng, sổ tiêm và thức ăn quen dùng. Khách trên web chỉ thấy những bé do chính tài khoản đó tạo: số điện thoại
 * khách tự khai chưa được xác minh, nên không cho xem các bé khác của cùng số điện thoại.
 */
@Service
public class PetProfiles {

    private static final Log log = Log.of(PetProfiles.class);
    private static final int LIST_LIMIT = 200, HISTORY_LIMIT = 50, MAX_PER_ACCOUNT = 10;
    private static final BigDecimal MAX_WEIGHT = BigDecimal.valueOf(150);

    private final Database db;
    private final LiveUpdates live;
    private final PetDao dao;
    private final AppointmentDao appointmentDao;
    private final CustomerDao customerDao;
    private final ProductDao productDao;
    private final Audit audit;

    public PetProfiles(Database db, LiveUpdates live, PetDao dao, AppointmentDao appointmentDao, CustomerDao customerDao, ProductDao productDao, Audit audit) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.appointmentDao = appointmentDao;
        this.customerDao = customerDao;
        this.productDao = productDao;
        this.audit = audit;
    }

    // ---------- Nhân viên ----------

    public List<Pet> search(String keyword, Integer customerId, boolean due) throws SQLException {
        return db.run(c -> dao.search(c, keyword, customerId, due, LIST_LIMIT));
    }

    public PetDetail get(long id) throws SQLException {
        return db.run(c -> {
            Pet p = dao.findById(c, id).orElseThrow(() -> notFound(id));
            Integer days = p.food() == null || p.customerId() == null ? null : dao.averageDaysBetween(c, p.customerId(), p.food().productId());
            return new PetDetail(p, dao.findVaccinations(c, id), appointmentDao.findByPet(c, id, HISTORY_LIMIT), dao.hasEmail(c, id), days);
        });
    }

    public PetDetail create(PetRequest r) throws SQLException {
        Pet p = clean(r, null);
        int customerId = Validate.required(r.customerId(), "Chủ");
        long id = db.tx(c -> {
            requireCustomer(c, customerId);
            return dao.insert(c, p, customerId, null);
        });
        live.publish(Topic.SERVICES);
        return get(id);
    }

    public PetDetail update(long id, PetRequest r) throws SQLException {
        db.tx(c -> {
            Pet old = lock(c, id);
            Pet p = clean(r, old);
            // Hồ sơ khách tự tạo trên web có thể chưa gắn với khách nào ở quầy
            Integer customerId = r.customerId() == null ? old.customerId() : r.customerId();
            if (customerId != null && !customerId.equals(old.customerId())) requireCustomer(c, customerId);
            dao.update(c, id, p, customerId);
            repriceIfNeeded(c, old, p);
            return null;
        });
        live.publish(Topic.SERVICES);
        return get(id);
    }

    public void delete(long id) throws SQLException {
        db.tx(c -> {
            Pet p = lock(c, id);
            remove(c, p);
            audit.record(c, "Xóa hồ sơ thú cưng", p.name(), null);
            return null;
        });
        live.publish(Topic.SERVICES);
    }

    public PetDetail addVaccination(long id, VaccinationRequest r, int employeeId) throws SQLException {
        String name = Validate.maxLength(Validate.required(r.name(), "Loại vắc xin"), "Loại vắc xin", 100);
        LocalDate given = Validate.required(r.givenOn(), "Ngày tiêm");
        if (given.isAfter(LocalDate.now())) throw ApiException.badRequest("Ngày tiêm không được ở tương lai");
        if (r.nextOn() != null && !r.nextOn().isAfter(given)) throw ApiException.badRequest("Mũi tới phải sau ngày tiêm");
        db.tx(c -> {
            lock(c, id);
            dao.insertVaccination(c, id, name, given, r.nextOn(), employeeId);
            return null;
        });
        live.publish(Topic.SERVICES);
        return get(id);
    }

    public PetDetail deleteVaccination(long petId, long id) throws SQLException {
        db.tx(c -> {
            Pet p = lock(c, petId);
            if (!dao.deleteVaccination(c, petId, id)) throw ApiException.notFound("Không tìm thấy mũi tiêm này");
            audit.record(c, "Xóa mũi tiêm", p.name(), null);
            return null;
        });
        live.publish(Topic.SERVICES);
        return get(petId);
    }

    public PetDetail setFood(long id, FoodRequest r) throws SQLException {
        Integer days = r.productId() == null ? null : Validate.positive(r.days(), "Số ngày dùng");
        if (days != null && (days < 5 || days > 365)) throw ApiException.badRequest("Số ngày dùng từ 5 tới 365");
        db.tx(c -> {
            lock(c, id);
            if (r.productId() != null && productDao.findById(c, r.productId()).isEmpty()) throw ApiException.badRequest("Sản phẩm không tồn tại");
            dao.setFood(c, id, r.productId(), days, r.productId() != null && Boolean.TRUE.equals(r.remind()));
            return null;
        });
        live.publish(Topic.SERVICES);
        return get(id);
    }

    // ---------- Khách trên web ----------

    public List<PetDetail> ofAccount(ShopAccount account) throws SQLException {
        return db.run(c -> {
            List<PetDetail> list = new java.util.ArrayList<>();
            for (Pet p : dao.findByAccount(c, account.id())) list.add(forCustomer(c, p));
            return list;
        });
    }

    public PetDetail createFor(ShopAccount account, PetRequest r) throws SQLException {
        requireContact(account);
        Pet p = clean(withoutStaffFields(r), null);
        PetDetail saved = db.tx(c -> {
            // Hai lần bấm cùng lúc cũng không vượt giới hạn
            dao.lockAccount(c, account.id());
            if (dao.findByAccount(c, account.id()).size() >= MAX_PER_ACCOUNT) throw ApiException.conflict("Mỗi tài khoản tối đa " + MAX_PER_ACCOUNT + " bé");
            Integer customerId = customerDao.findOrCreateByPhone(c, new Customer(account.fullName(), account.phone(), null, account.address()));
            return forCustomer(c, dao.findById(c, dao.insert(c, p, customerId, account.id())).orElseThrow());
        });
        live.publish(Topic.SERVICES);
        log.info("Khách #{} thêm hồ sơ thú cưng", account.id());
        return saved;
    }

    public PetDetail updateFor(ShopAccount account, long id, PetRequest r) throws SQLException {
        PetDetail saved = db.tx(c -> {
            requireOwner(c, account, id);
            Pet old = lock(c, id), p = clean(withoutStaffFields(r), old);
            dao.update(c, id, p, old.customerId());
            if (r.remindFood() != null) dao.setRemindFood(c, id, r.remindFood());
            repriceIfNeeded(c, old, p);
            return forCustomer(c, dao.findById(c, id).orElseThrow());
        });
        live.publish(Topic.SERVICES);
        return saved;
    }

    public void deleteFor(ShopAccount account, long id) throws SQLException {
        db.tx(c -> {
            requireOwner(c, account, id);
            remove(c, lock(c, id));
            return null;
        });
        live.publish(Topic.SERVICES);
    }

    /** Cửa hàng cần gọi được cho khách. */
    static void requireContact(ShopAccount account) {
        if (account.fullName() == null || account.phone() == null) throw ApiException.badRequest("Bạn cho cửa hàng biết họ tên và số điện thoại trước nhé");
    }

    void requireOwner(Connection c, ShopAccount account, long petId) throws SQLException {
        if (!dao.belongsTo(c, petId, account.id())) throw notFound(petId);
    }

    /** Không có tên, số điện thoại chủ, ghi chú nội bộ và ngày mua hàng: hồ sơ khách ở quầy có thể là của người khác cùng số điện thoại. */
    private PetDetail forCustomer(Connection c, Pet p) throws SQLException {
        Pet.Food f = p.food() == null ? null : new Pet.Food(p.food().productId(), p.food().productName(), p.food().days(), p.food().remind(), null, null);
        Pet safe = new Pet(p.id(), null, null, null, p.name(), p.species(), p.breed(), p.sex(), p.birthDate(), p.weightKg(), p.neutered(), p.allergies(), null, p.remindVaccine(), f, p.dueCount());
        List<Appointment> history = appointmentDao.findByPet(c, p.id(), HISTORY_LIMIT).stream().filter(a -> "DONE".equals(a.status())).map(Appointment::forCustomer).toList();
        return new PetDetail(safe, dao.findVaccinations(c, p.id()), history, true, null);
    }

    // ---------- Dùng chung ----------

    /** Khóa hồ sơ rồi mới đọc, để không ghi đè thay đổi vừa lưu. */
    Pet lock(Connection c, long id) throws SQLException {
        if (!dao.lock(c, id)) throw notFound(id);
        return dao.findById(c, id).orElseThrow();
    }

    private void remove(Connection c, Pet p) throws SQLException {
        if (appointmentDao.countOpenByPet(c, p.id()) > 0) throw ApiException.conflict(p.name() + " còn lịch hẹn chưa xong, hãy hủy lịch trước");
        dao.delete(c, p.id());
    }

    private void repriceIfNeeded(Connection c, Pet old, Pet now) throws SQLException {
        if (old.weightKg().compareTo(now.weightKg()) != 0) appointmentDao.reprice(c, old.id());
    }

    private void requireCustomer(Connection c, int id) throws SQLException {
        if (customerDao.findById(c, id).isEmpty()) throw ApiException.badRequest("Khách hàng #" + id + " không tồn tại");
    }

    private static PetRequest withoutStaffFields(PetRequest r) {
        return new PetRequest(null, r.name(), r.species(), r.breed(), r.sex(), r.birthDate(), r.weightKg(), r.neutered(), r.allergies(), null, r.remindVaccine(), null);
    }

    /** @param old hồ sơ đang có: phần nào client không gửi được thì giữ nguyên */
    private static Pet clean(PetRequest r, Pet old) {
        String name = Validate.maxLength(Validate.required(r.name(), "Tên bé"), "Tên bé", 50);
        String species = Validate.oneOf(r.species(), "Loài", "DOG", "CAT", "OTHER");
        String sex = r.sex() == null ? null : Validate.oneOf(r.sex(), "Giới tính", "MALE", "FEMALE");
        if (r.birthDate() != null && r.birthDate().isAfter(LocalDate.now())) throw ApiException.badRequest("Ngày sinh không được ở tương lai");
        BigDecimal weight = Validate.required(r.weightKg(), "Cân nặng").setScale(1, RoundingMode.HALF_UP);
        if (weight.signum() <= 0 || weight.compareTo(MAX_WEIGHT) > 0) throw ApiException.badRequest("Cân nặng phải lớn hơn 0 và không quá " + MAX_WEIGHT + " kg");
        String staffNote = r.staffNote() == null && old != null ? old.staffNote() : Validate.maxLength(Validate.trimToNull(r.staffNote()), "Lưu ý", 200);
        boolean remind = r.remindVaccine() == null ? old == null || old.remindVaccine() : r.remindVaccine();
        return new Pet(null, null, null, null, name, species, Validate.maxLength(Validate.trimToNull(r.breed()), "Giống", 50), sex, r.birthDate(), weight, r.neutered(),
                Validate.maxLength(Validate.trimToNull(r.allergies()), "Dị ứng", 200), staffNote, remind, null, 0);
    }

    static ApiException notFound(long id) { return ApiException.notFound("Không tìm thấy hồ sơ thú cưng #" + id); }
}
