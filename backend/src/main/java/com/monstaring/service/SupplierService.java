package com.monstaring.service;

import com.monstaring.dao.SupplierDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.model.Supplier;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.List;

@Service
public class SupplierService {

    private final Database db;
    private final SupplierDao dao;

    public SupplierService(Database db, SupplierDao dao) {
        this.db = db;
        this.dao = dao;
    }

    public List<Supplier> list() throws SQLException {
        return db.run(dao::findAll);
    }

    public Supplier create(Supplier r) throws SQLException {
        Supplier s = clean(r);
        return get(db.run(c -> dao.insert(c, s)));
    }

    public Supplier update(int id, Supplier r) throws SQLException {
        Supplier s = clean(r);
        if (!db.run(c -> dao.update(c, id, s))) throw notFound(id);
        return get(id);
    }

    /** Xóa mềm, các phiếu nhập cũ vẫn giữ tên nhà cung cấp. */
    public void delete(int id) throws SQLException {
        if (!db.run(c -> dao.softDelete(c, id))) throw notFound(id);
    }

    private Supplier get(int id) throws SQLException {
        return db.run(c -> dao.findById(c, id)).orElseThrow(() -> notFound(id));
    }

    private static ApiException notFound(int id) { return ApiException.notFound("Không tìm thấy nhà cung cấp #" + id); }

    private static Supplier clean(Supplier r) {
        return new Supplier(null, Validate.maxLength(Validate.required(r.name(), "Tên nhà cung cấp"), "Tên nhà cung cấp", 100),
                Validate.phone(r.phone(), false),
                Validate.maxLength(Validate.trimToNull(r.address()), "Địa chỉ", 255),
                Validate.maxLength(Validate.trimToNull(r.note()), "Ghi chú", 255));
    }
}
