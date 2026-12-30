package com.monstaring.service;

import com.monstaring.dao.OrderDao;
import com.monstaring.dao.PackingDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.Department;
import com.monstaring.model.Order;
import com.monstaring.model.PackingOrder;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.List;

/** Đóng gói đơn online đã xác nhận. Không đổi trạng thái đơn: đơn chưa đánh dấu vẫn giao được. */
@Service
public class PackingService {

    private static final Log log = Log.of(PackingService.class);

    private final Database db;
    private final LiveUpdates live;
    private final PackingDao dao;
    private final OrderDao orderDao;
    private final InboxService inbox;

    public PackingService(Database db, LiveUpdates live, PackingDao dao, OrderDao orderDao, InboxService inbox) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.orderDao = orderDao;
        this.inbox = inbox;
    }

    public List<PackingOrder> list() throws SQLException { return db.run(dao::find); }

    /** Đơn đã ở đúng trạng thái muốn đổi thì không làm gì, nên bấm hai lần hay hai người cùng bấm đều an toàn. */
    public void setPacked(int orderId, boolean packed, int employeeId) throws SQLException {
        boolean changed = db.tx(c -> {
            orderDao.lock(c, orderId);      // đơn có thể vừa bị hủy hoặc đem giao
            Order o = orderDao.findById(c, orderId).filter(Order::online).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn online #" + orderId));
            if (!"CONFIRMED".equals(o.status())) throw ApiException.conflict("Đơn " + o.code() + " không còn chờ đóng gói, hãy tải lại");
            if (dao.isPacked(c, orderId) == packed) return false;
            dao.setPacked(c, orderId, packed ? employeeId : null);
            inbox.toDepartments(c, List.of(Department.DELIVERY), employeeId, "PACKING",
                    "Đơn " + o.code() + (packed ? " đã gói xong, chờ giao" : " đang gói lại, khoan đem giao"), OrderService.packingList(o), "/packing");
            return true;
        });
        if (!changed) return;
        live.publish(Topic.ORDERS, Topic.INBOX);
        log.info("Nhân viên #{} {} đơn #{}", employeeId, packed ? "gói xong" : "mở gói lại", orderId);
    }
}
