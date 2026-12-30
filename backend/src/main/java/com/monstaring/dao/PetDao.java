package com.monstaring.dao;

import com.monstaring.model.Pet;
import com.monstaring.model.Vaccination;

import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Bảng pets và pet_vaccinations. */
@Repository
public class PetDao {

    /** Mũi v là mũi mới nhất của loại đó. */
    private static final String LATEST = """
             NOT v.deleted AND NOT EXISTS (SELECT 1 FROM pet_vaccinations n WHERE n.pet_id = v.pet_id AND NOT n.deleted
                 AND lower(n.name) = lower(v.name) AND (n.given_on, n.id) > (v.given_on, v.id))
            """;

    /** Ngày gần nhất chủ của p mua thức ăn đang cài, ở quầy theo hồ sơ khách hoặc trên web theo tài khoản. */
    private static final String FROM = """
             FROM pets p
            LEFT JOIN customers cu ON cu.id = p.customer_id AND NOT cu.deleted
            LEFT JOIN shop_accounts a ON a.id = p.account_id
            LEFT JOIN products pr ON pr.id = p.food_product_id
            LEFT JOIN LATERAL (
                SELECT max(o.updated_at)::date AS last_on FROM order_details d
                JOIN orders o ON o.id = d.order_id AND o.status = 'PAID' AND NOT o.deleted
                LEFT JOIN online_orders oo ON oo.order_id = o.id
                WHERE d.product_id = p.food_product_id AND (o.customer_id = p.customer_id OR oo.account_id = p.account_id)) bought ON TRUE
            WHERE NOT p.deleted
            """;

    private static final String SELECT = """
            SELECT p.*, COALESCE(cu.full_name, a.full_name) AS owner_name, COALESCE(cu.phone, a.phone) AS owner_phone, pr.name AS food_name, bought.last_on,
                   (SELECT count(*) FROM pet_vaccinations v WHERE v.pet_id = p.id AND v.next_on <= CURRENT_DATE + 14 AND""" + LATEST + ") AS due_count" + FROM;

    /** Có mũi tiêm quá hạn hoặc sắp tới hạn, hoặc thức ăn sắp hết. */
    private static final String DUE = " AND (bought.last_on + p.food_days <= CURRENT_DATE + 3 OR EXISTS (SELECT 1 FROM pet_vaccinations v WHERE v.pet_id = p.id AND v.next_on <= CURRENT_DATE + 14 AND" + LATEST + "))";

    public List<Pet> search(Connection c, String keyword, Integer customerId, boolean due, int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT);
        List<Object> params = new ArrayList<>();
        if (keyword != null) {
            sql.append(" AND (p.name ILIKE ? OR COALESCE(cu.full_name, a.full_name) ILIKE ? OR COALESCE(cu.phone, a.phone) LIKE ?)");
            for (int i = 0; i < 3; i++) params.add("%" + keyword + "%");
        }
        if (customerId != null) {
            sql.append(" AND p.customer_id = ?");
            params.add(customerId);
        }
        if (due) sql.append(DUE);
        params.add(limit);
        return Sql.query(c, sql + " ORDER BY lower(p.name), p.id LIMIT ?", PetDao::map, params.toArray());
    }

    public List<Pet> findByAccount(Connection c, long accountId) throws SQLException {
        return Sql.query(c, SELECT + " AND p.account_id = ? ORDER BY p.id", PetDao::map, accountId);
    }

    public Optional<Pet> findById(Connection c, long id) throws SQLException {
        return Sql.query(c, SELECT + " AND p.id = ?", PetDao::map, id).stream().findFirst();
    }

    public boolean belongsTo(Connection c, long id, long accountId) throws SQLException {
        return !Sql.query(c, "SELECT 1 FROM pets WHERE id = ? AND account_id = ? AND NOT deleted", rs -> 1, id, accountId).isEmpty();
    }

    /** Xếp hàng các thao tác thêm hồ sơ và đặt lịch của cùng một tài khoản. */
    public void lockAccount(Connection c, long accountId) throws SQLException {
        Sql.query(c, "SELECT id FROM shop_accounts WHERE id = ? FOR NO KEY UPDATE", rs -> 1, accountId);
    }

    /** Chủ có email để nhận nhắc lịch. */
    public boolean hasEmail(Connection c, long id) throws SQLException {
        return !Sql.query(c, "SELECT 1 FROM pets p LEFT JOIN customers cu ON cu.id = p.customer_id AND NOT cu.deleted LEFT JOIN shop_accounts a ON a.id = p.account_id WHERE p.id = ? AND "
                + EMAIL + " IS NOT NULL", rs -> 1, id).isEmpty();
    }

    /** Khóa hồ sơ tới hết transaction: việc xóa hồ sơ và việc đặt lịch cho nó phải xếp hàng. */
    public boolean lock(Connection c, long id) throws SQLException {
        return !Sql.query(c, "SELECT id FROM pets WHERE id = ? AND NOT deleted FOR NO KEY UPDATE", rs -> 1, id).isEmpty();
    }

    public long insert(Connection c, Pet p, Integer customerId, Long accountId) throws SQLException {
        return Sql.query(c, """
                INSERT INTO pets (customer_id, account_id, name, species, breed, sex, birth_date, weight_kg, neutered, allergies, staff_note, remind_vaccine)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, rs -> rs.getLong(1), customerId, accountId, p.name(), p.species(), p.breed(), p.sex(), p.birthDate(), p.weightKg(), p.neutered(),
                p.allergies(), p.staffNote(), p.remindVaccine()).getFirst();
    }

    public void update(Connection c, long id, Pet p, Integer customerId) throws SQLException {
        Sql.update(c, """
                UPDATE pets SET customer_id = ?, name = ?, species = ?, breed = ?, sex = ?, birth_date = ?, weight_kg = ?, neutered = ?, allergies = ?,
                                staff_note = ?, remind_vaccine = ? WHERE id = ?
                """, customerId, p.name(), p.species(), p.breed(), p.sex(), p.birthDate(), p.weightKg(), p.neutered(), p.allergies(), p.staffNote(), p.remindVaccine(), id);
    }

    public void setFood(Connection c, long id, Integer productId, Integer days, boolean remind) throws SQLException {
        Sql.update(c, "UPDATE pets SET food_product_id = ?, food_days = ?, remind_food = ?, food_reminded_at = NULL WHERE id = ?", productId, days, remind, id);
    }

    public void setRemindFood(Connection c, long id, boolean remind) throws SQLException {
        Sql.update(c, "UPDATE pets SET remind_food = ? AND food_product_id IS NOT NULL WHERE id = ?", remind, id);
    }

    public void delete(Connection c, long id) throws SQLException {
        Sql.update(c, "UPDATE pets SET deleted = TRUE WHERE id = ?", id);
    }

    /** Số ngày trung bình giữa các ngày mua món này của khách, null khi mới mua dưới hai lần. */
    public Integer averageDaysBetween(Connection c, Integer customerId, int productId) throws SQLException {
        return Sql.query(c, """
                SELECT CASE WHEN count(*) > 1 THEN round((max(day) - min(day))::numeric / (count(*) - 1))::int END FROM (
                    SELECT DISTINCT o.updated_at::date AS day FROM orders o JOIN order_details d ON d.order_id = o.id
                    WHERE o.customer_id = ? AND d.product_id = ? AND o.status = 'PAID' AND NOT o.deleted) t
                """, rs -> rs.getObject(1, Integer.class), customerId, productId).getFirst();
    }

    // ---------- Sổ tiêm ----------

    /** Mũi gần đây lên trước. */
    public List<Vaccination> findVaccinations(Connection c, long petId) throws SQLException {
        return Sql.query(c, "SELECT v.id, v.name, v.given_on, v.next_on, (" + LATEST + ") AS latest FROM pet_vaccinations v WHERE v.pet_id = ? AND NOT v.deleted ORDER BY v.given_on DESC, v.id DESC",
                rs -> new Vaccination(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDate.class), rs.getObject(4, LocalDate.class), rs.getBoolean(5)), petId);
    }

    public void insertVaccination(Connection c, long petId, String name, LocalDate givenOn, LocalDate nextOn, int employeeId) throws SQLException {
        Sql.update(c, "INSERT INTO pet_vaccinations (pet_id, name, given_on, next_on, employee_id) VALUES (?, ?, ?, ?, ?)", petId, name, givenOn, nextOn, employeeId);
    }

    public boolean deleteVaccination(Connection c, long petId, long id) throws SQLException {
        return Sql.update(c, "UPDATE pet_vaccinations SET deleted = TRUE WHERE id = ? AND pet_id = ? AND NOT deleted", id, petId) == 1;
    }

    // ---------- Nhắc lịch ----------

    /** Một lời nhắc cần gửi. {@code sourceId}: mã mũi tiêm hoặc mã thú cưng. */
    public record Reminder(long sourceId, String email, String petName, String what, LocalDate dueOn, LocalDate lastOn) {}

    private static final String EMAIL = "COALESCE(a.email, cu.email)";

    /** Chủ có email và chưa được nhắc. Quá hạn hơn 30 ngày thì thôi, để lần bật đầu tiên không gửi dồn chuyện cũ. */
    public List<Reminder> findVaccineReminders(Connection c, int daysBefore) throws SQLException {
        return Sql.query(c, "SELECT v.id, " + EMAIL + ", p.name, v.name, v.next_on, v.given_on FROM pet_vaccinations v JOIN pets p ON p.id = v.pet_id AND NOT p.deleted AND p.remind_vaccine"
                + " LEFT JOIN customers cu ON cu.id = p.customer_id AND NOT cu.deleted LEFT JOIN shop_accounts a ON a.id = p.account_id"
                + " WHERE v.reminded_at IS NULL AND v.next_on BETWEEN CURRENT_DATE - 30 AND CURRENT_DATE + ? AND " + EMAIL + " IS NOT NULL AND" + LATEST + " ORDER BY v.id", PetDao::reminder, daysBefore);
    }

    public List<Reminder> findFoodReminders(Connection c, int daysBefore) throws SQLException {
        return Sql.query(c, "SELECT p.id, " + EMAIL + ", p.name, pr.name, bought.last_on + p.food_days, bought.last_on" + FROM
                + " AND p.remind_food AND NOT pr.deleted AND bought.last_on + p.food_days BETWEEN CURRENT_DATE - 30 AND CURRENT_DATE + ?"
                + " AND p.food_reminded_at IS DISTINCT FROM bought.last_on AND " + EMAIL + " IS NOT NULL ORDER BY p.id", PetDao::reminder, daysBefore);
    }

    /** Giữ phần nhắc này trước khi gửi, để không ai nhận hai email. @return false nếu đã có nơi khác gửi */
    public boolean claimVaccine(Connection c, long id) throws SQLException {
        return Sql.update(c, "UPDATE pet_vaccinations SET reminded_at = now() WHERE id = ? AND reminded_at IS NULL", id) == 1;
    }

    public void releaseVaccine(Connection c, long id) throws SQLException {
        Sql.update(c, "UPDATE pet_vaccinations SET reminded_at = NULL WHERE id = ?", id);
    }

    public boolean claimFood(Connection c, long petId, LocalDate lastOn) throws SQLException {
        return Sql.update(c, "UPDATE pets SET food_reminded_at = ? WHERE id = ? AND food_reminded_at IS DISTINCT FROM ?", lastOn, petId, lastOn) == 1;
    }

    public void releaseFood(Connection c, long petId) throws SQLException {
        Sql.update(c, "UPDATE pets SET food_reminded_at = NULL WHERE id = ?", petId);
    }

    /** Việc vừa tới hạn đúng trong ngày: mũi tiêm còn 7 ngày hoặc đúng ngày, thức ăn còn 3 ngày. Không có thông tin chủ. */
    public List<String> findDueToday(Connection c, LocalDate day) throws SQLException {
        List<String> lines = Sql.query(c, "SELECT p.name, v.name, v.next_on = ? FROM pet_vaccinations v JOIN pets p ON p.id = v.pet_id AND NOT p.deleted WHERE v.next_on IN (?, ?) AND" + LATEST + " ORDER BY v.next_on, p.name",
                rs -> rs.getString(1) + ": " + rs.getString(2) + (rs.getBoolean(3) ? " đến hạn hôm nay" : " còn 7 ngày"), day, day, day.plusDays(7));
        lines.addAll(Sql.query(c, "SELECT p.name, pr.name" + FROM + " AND bought.last_on + p.food_days = ? ORDER BY p.name",
                rs -> rs.getString(1) + ": sắp hết " + rs.getString(2), day.plusDays(3)));
        return lines;
    }

    private static Reminder reminder(ResultSet rs) throws SQLException {
        return new Reminder(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getObject(5, LocalDate.class), rs.getObject(6, LocalDate.class));
    }

    private static Pet map(ResultSet rs) throws SQLException {
        Integer foodId = rs.getObject("food_product_id", Integer.class);
        LocalDate last = rs.getObject("last_on", LocalDate.class);
        Pet.Food food = foodId == null ? null : new Pet.Food(foodId, rs.getString("food_name"), rs.getInt("food_days"), rs.getBoolean("remind_food"),
                last, last == null ? null : last.plusDays(rs.getInt("food_days")));
        return new Pet(rs.getLong("id"), rs.getObject("customer_id", Integer.class), rs.getString("owner_name"), rs.getString("owner_phone"), rs.getString("name"),
                rs.getString("species"), rs.getString("breed"), rs.getString("sex"), rs.getObject("birth_date", LocalDate.class), rs.getBigDecimal("weight_kg"),
                rs.getObject("neutered", Boolean.class), rs.getString("allergies"), rs.getString("staff_note"), rs.getBoolean("remind_vaccine"), food, rs.getInt("due_count"));
    }
}
