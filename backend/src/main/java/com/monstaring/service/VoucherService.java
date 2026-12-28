package com.monstaring.service;

import com.monstaring.dao.VoucherDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.model.Voucher;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Mã khuyến mãi, dùng chung cho quầy và web khách. */
@Service
public class VoucherService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Database db;
    private final VoucherDao dao;
    private final Audit audit;

    public VoucherService(Database db, VoucherDao dao, Audit audit) {
        this.db = db;
        this.dao = dao;
        this.audit = audit;
    }

    public List<Voucher> list() throws SQLException {
        return db.run(dao::findAll);
    }

    public Voucher get(int id) throws SQLException {
        return db.run(c -> dao.findById(c, id)).orElseThrow(() -> ApiException.notFound("Không tìm thấy mã khuyến mãi #" + id));
    }

    public Voucher create(Voucher r) throws SQLException {
        Voucher v = clean(r);
        int id = db.tx(c -> {
            requireFreeCode(c, v.code(), null);
            audit.record(c, "Thêm mã khuyến mãi", v.code(), describe(v));
            return dao.insert(c, v);
        });
        return get(id);
    }

    /** Hóa đơn cũ giữ nguyên số tiền đã giảm, thay đổi chỉ áp dụng cho các đơn sau. */
    public Voucher update(int id, Voucher r) throws SQLException {
        Voucher v = clean(r);
        Voucher old = get(id);
        db.tx(c -> {
            requireFreeCode(c, v.code(), id);
            dao.update(c, id, v);
            audit.record(c, "Sửa mã khuyến mãi", old.code(), describe(old) + " → " + (v.code().equals(old.code()) ? "" : v.code() + ": ") + describe(v));
            return null;
        });
        return get(id);
    }

    public void delete(int id) throws SQLException {
        Voucher v = get(id);
        db.tx(c -> {
            dao.softDelete(c, id);
            audit.record(c, "Xóa mã khuyến mãi", v.code(), describe(v) + ", đã dùng " + v.used() + " lượt");
            return null;
        });
    }

    /** Mã còn dùng được lúc này. Mức đơn tối thiểu chưa xét ở đây vì giỏ hàng còn thay đổi. */
    public Voucher check(String code, Integer customerId) throws SQLException {
        return db.run(c -> usable(c, normalize(code), customerId, false));
    }

    // ---------- Dùng trong transaction bán hàng ----------

    /** Khóa mã rồi kiểm tra mọi điều kiện, kể cả đơn tối thiểu. {@code code} null thì trả null. */
    Voucher use(Connection c, String code, Integer customerId, BigDecimal goods) throws SQLException {
        if (Validate.trimToNull(code) == null) return null;
        String normalized = normalize(code);
        dao.lock(c, normalized);
        Voucher v = usable(c, normalized, customerId, true);
        if (goods.compareTo(v.minOrder()) < 0) {
            throw ApiException.conflict("Mã " + v.code() + " chỉ dùng cho đơn từ " + Audit.vnd(v.minOrder()));
        }
        return v;
    }

    /** @param selling đang bán thật, nên mã giới hạn lượt mỗi khách bắt buộc phải biết khách là ai */
    private Voucher usable(Connection c, String code, Integer customerId, boolean selling) throws SQLException {
        Voucher v = dao.findByCode(c, code).filter(Voucher::active)
                .orElseThrow(() -> ApiException.notFound("Không có mã khuyến mãi " + code));
        LocalDate today = LocalDate.now();
        if (v.startsOn() != null && today.isBefore(v.startsOn())) {
            throw ApiException.conflict("Mã " + code + " dùng được từ ngày " + DATE.format(v.startsOn()));
        }
        if (v.endsOn() != null && today.isAfter(v.endsOn())) throw ApiException.conflict("Mã " + code + " đã hết hạn");
        if (v.maxUses() != null && v.used() >= v.maxUses()) throw ApiException.conflict("Mã " + code + " đã hết lượt dùng");
        if (v.maxUsesPerCustomer() != null) {
            if (customerId == null && selling) throw ApiException.conflict("Mã " + code + " giới hạn lượt mỗi khách, hãy chọn khách hàng trước");
            if (customerId != null && dao.countUsesBy(c, v.id(), customerId) >= v.maxUsesPerCustomer()) {
                throw ApiException.conflict("Khách này đã dùng hết lượt của mã " + code);
            }
        }
        return v;
    }

    /** Hai mã trùng nhau sẽ bị ràng buộc của database chặn, kiểm tra trước chỉ để báo lỗi dễ hiểu. */
    private void requireFreeCode(Connection c, String code, Integer exceptId) throws SQLException {
        if (dao.findByCode(c, code).filter(v -> !v.id().equals(exceptId)).isPresent()) throw ApiException.conflict("Đã có mã " + code);
    }

    private static Voucher clean(Voucher r) {
        String code = normalize(r.code());
        String name = Validate.maxLength(Validate.required(r.name(), "Tên"), "Tên", 100);
        String kind = Validate.oneOf(r.kind(), "Kiểu giảm", "PERCENT", "AMOUNT");
        BigDecimal value = wholePositive(Validate.required(r.value(), "Mức giảm"), "Mức giảm");
        boolean percent = "PERCENT".equals(kind);
        if (percent && value.intValue() > 100) throw ApiException.badRequest("Mức giảm tối đa 100%");
        BigDecimal minOrder = r.minOrder() == null ? BigDecimal.ZERO : Validate.nonNegative(r.minOrder(), "Đơn tối thiểu");
        if (r.startsOn() != null && r.endsOn() != null && r.endsOn().isBefore(r.startsOn())) {
            throw ApiException.badRequest("Ngày kết thúc phải sau ngày bắt đầu");
        }
        return new Voucher(null, code, name, kind, value,
                !percent || r.maxDiscount() == null ? null : wholePositive(r.maxDiscount(), "Giảm tối đa"), minOrder, r.startsOn(), r.endsOn(),
                r.maxUses() == null ? null : Validate.positive(r.maxUses(), "Số lượt"),
                r.maxUsesPerCustomer() == null ? null : Validate.positive(r.maxUsesPerCustomer(), "Số lượt mỗi khách"),
                !Boolean.FALSE.equals(r.active()), null);
    }

    private static BigDecimal wholePositive(BigDecimal n, String field) {
        if (n.signum() <= 0 || n.stripTrailingZeros().scale() > 0) throw ApiException.badRequest(field + " phải là số nguyên lớn hơn 0");
        return n;
    }

    private static String normalize(String code) {
        String c = Validate.required(code, "Mã khuyến mãi").toUpperCase(Locale.ROOT);
        if (!c.matches("[A-Z0-9_-]{3,30}")) throw ApiException.badRequest("Mã khuyến mãi gồm 3–30 chữ không dấu, số, gạch nối");
        return c;
    }

    private static String describe(Voucher v) {
        List<String> parts = new ArrayList<>();
        parts.add("giảm " + ("PERCENT".equals(v.kind()) ? v.value().toPlainString() + "%" : Audit.vnd(v.value())));
        if (v.maxDiscount() != null) parts.add("tối đa " + Audit.vnd(v.maxDiscount()));
        if (v.minOrder().signum() > 0) parts.add("đơn từ " + Audit.vnd(v.minOrder()));
        if (v.startsOn() != null) parts.add("từ " + DATE.format(v.startsOn()));
        if (v.endsOn() != null) parts.add("tới " + DATE.format(v.endsOn()));
        if (v.maxUses() != null) parts.add(v.maxUses() + " lượt");
        if (v.maxUsesPerCustomer() != null) parts.add(v.maxUsesPerCustomer() + " lượt mỗi khách");
        if (!v.active()) parts.add("tạm dừng");
        return String.join(", ", parts);
    }
}
