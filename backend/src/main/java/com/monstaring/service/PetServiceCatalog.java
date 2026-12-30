package com.monstaring.service;

import com.monstaring.dao.AppointmentDao;
import com.monstaring.dao.PetServiceDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.HotelRoom;
import com.monstaring.model.PetService;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;

/** Danh mục dịch vụ và phòng khách sạn thú cưng, do quản lý cài. */
@Service
public class PetServiceCatalog {

    private final Database db;
    private final LiveUpdates live;
    private final PetServiceDao dao;
    private final AppointmentDao appointmentDao;
    private final Audit audit;

    public PetServiceCatalog(Database db, LiveUpdates live, PetServiceDao dao, AppointmentDao appointmentDao, Audit audit) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.appointmentDao = appointmentDao;
        this.audit = audit;
    }

    public List<PetService> list() throws SQLException { return db.run(dao::findAll); }

    public PetService create(PetService r) throws SQLException {
        PetService s = clean(r);
        PetService saved = db.tx(c -> {
            PetService created = dao.findById(c, dao.insert(c, s)).orElseThrow();
            audit.record(c, "Thêm dịch vụ", s.name(), prices(s));
            return created;
        });
        live.publish(Topic.SERVICES);
        return saved;
    }

    /** Giá mới chỉ áp dụng cho lịch đặt sau đó, lịch đã đặt giữ giá đã báo khách. */
    public PetService update(int id, PetService r) throws SQLException {
        PetService s = clean(r);
        PetService saved = db.tx(c -> {
            PetService old = dao.findById(c, id).orElseThrow(() -> notFound(id));
            if (!old.kind().equals(s.kind())) throw ApiException.conflict("Không đổi được loại dịch vụ. Hãy xóa rồi thêm mới");
            dao.update(c, id, s);
            audit.record(c, "Sửa dịch vụ", s.name(), prices(old) + " → " + prices(s));
            return dao.findById(c, id).orElseThrow();
        });
        live.publish(Topic.SERVICES);
        return saved;
    }

    public void delete(int id) throws SQLException {
        db.tx(c -> {
            PetService s = dao.findById(c, id).orElseThrow(() -> notFound(id));
            dao.delete(c, id);
            audit.record(c, "Xóa dịch vụ", s.name(), prices(s));
            return null;
        });
        live.publish(Topic.SERVICES);
    }

    public List<HotelRoom> rooms() throws SQLException { return db.run(dao::findRooms); }

    public List<HotelRoom> addRoom(String input) throws SQLException {
        String name = Validate.maxLength(Validate.required(input, "Tên phòng"), "Tên phòng", 50);
        db.tx(c -> {
            dao.insertRoom(c, name);
            audit.record(c, "Thêm phòng thú cưng", name, null);
            return null;
        });
        live.publish(Topic.SERVICES);
        return rooms();
    }

    public List<HotelRoom> deleteRoom(int id) throws SQLException {
        db.tx(c -> {
            HotelRoom room = dao.lockRooms(c).stream().filter(x -> x.id() == id).findFirst()
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy phòng #" + id));
            if (appointmentDao.countOpenByRoom(c, id) > 0) throw ApiException.conflict("Phòng " + room.name() + " còn bé đang ở hoặc đã đặt");
            dao.deleteRoom(c, id);
            audit.record(c, "Xóa phòng thú cưng", room.name(), null);
            return null;
        });
        live.publish(Topic.SERVICES);
        return rooms();
    }

    private static PetService clean(PetService r) {
        String name = Validate.maxLength(Validate.required(r.name(), "Tên dịch vụ"), "Tên dịch vụ", 100);
        String kind = Validate.oneOf(r.kind(), "Loại dịch vụ", "GROOM", "HOTEL");
        Integer minutes = null;
        if ("GROOM".equals(kind)) {
            minutes = Validate.positive(r.minutes(), "Thời gian làm");
            if (minutes < 15 || minutes > 480 || minutes % 15 != 0) throw ApiException.badRequest("Thời gian làm từ 15 tới 480 phút, chia hết cho 15");
        }
        return new PetService(null, name, kind, minutes, price(r.priceSmall()), price(r.priceMedium()), price(r.priceLarge()), !Boolean.FALSE.equals(r.online()));
    }

    private static BigDecimal price(BigDecimal value) { return Validate.nonNegative(value, "Giá"); }

    private static String prices(PetService s) {
        return "%s / %s / %s%s".formatted(Audit.vnd(s.priceSmall()), Audit.vnd(s.priceMedium()), Audit.vnd(s.priceLarge()), s.hotel() ? " mỗi đêm" : "");
    }

    private static ApiException notFound(int id) { return ApiException.notFound("Không tìm thấy dịch vụ #" + id); }
}
