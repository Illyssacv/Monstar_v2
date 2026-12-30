package com.monstaring.service;

import com.monstaring.dao.OnlineOrderDao;
import com.monstaring.dao.OrderDao;
import com.monstaring.dao.ReviewDao;
import com.monstaring.db.Database;
import com.monstaring.dto.ReviewRequest;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.log.Log;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.OrderItem;
import com.monstaring.model.Review;
import com.monstaring.model.Role;

import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.List;

/** Đánh giá sản phẩm. Mã theo dõi đơn chứng minh khách đã mua, nên không cần tài khoản. */
@Service
public class ReviewService {

    private static final Log log = Log.of(ReviewService.class);
    private static final int SHOWN = 50, FOR_STAFF = 200;

    private final Database db;
    private final LiveUpdates live;
    private final ReviewDao dao;
    private final OnlineOrderDao onlineOrderDao;
    private final OrderDao orderDao;
    private final InboxService inbox;
    private final Audit audit;

    public ReviewService(Database db, LiveUpdates live, ReviewDao dao, OnlineOrderDao onlineOrderDao, OrderDao orderDao, InboxService inbox, Audit audit) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.onlineOrderDao = onlineOrderDao;
        this.orderDao = orderDao;
        this.inbox = inbox;
        this.audit = audit;
    }

    public List<Review> ofProduct(int productId) throws SQLException {
        return db.run(c -> dao.findByProduct(c, productId, SHOWN)).stream().map(Review::forCustomer).toList();
    }

    /** Các đánh giá khách đã viết cho đơn này. */
    public List<Review> ofOrder(String trackingToken) throws SQLException {
        return db.run(c -> dao.findByOrder(c, order(c, trackingToken).orderId())).stream().map(Review::forCustomer).toList();
    }

    public List<Review> save(String trackingToken, ReviewRequest r) throws SQLException {
        int productId = Validate.required(r.productId(), "Sản phẩm"), rating = Validate.required(r.rating(), "Số sao");
        if (rating < 1 || rating > 5) throw ApiException.badRequest("Số sao từ 1 tới 5");
        String comment = Validate.maxLength(Validate.trimToNull(r.comment()), "Nhận xét", 500);
        db.tx(c -> {
            OnlineOrder o = order(c, trackingToken);
            if (!"PAID".equals(o.status())) throw ApiException.conflict("Đơn giao xong thì mới đánh giá được");
            OrderItem item = orderDao.findItems(c, o.orderId()).stream()
                    .filter(i -> i.productId() == productId && i.quantity() > i.returnedQuantity()).findFirst()
                    .orElseThrow(() -> ApiException.badRequest("Đơn này không có sản phẩm đó, hoặc bạn đã trả lại hàng"));
            boolean isNew = dao.findByOrder(c, o.orderId()).stream().noneMatch(x -> x.productId() == productId);
            dao.save(c, o.orderId(), productId, givenName(o.recipientName()), rating, comment);
            if (isNew) inbox.toRole(c, Role.MANAGER, "REVIEW", "Đánh giá mới: " + rating + " sao cho " + item.productName(), comment, "/reviews");
            return null;
        });
        live.publish(Topic.PRODUCTS, Topic.INBOX);
        log.info("Có đánh giá {} sao cho sản phẩm #{}", rating, productId);
        return ofOrder(trackingToken);
    }

    public List<Review> recent() throws SQLException { return db.run(c -> dao.findRecent(c, FOR_STAFF)); }

    /** Ẩn khỏi web khách và không tính vào điểm trung bình, hoặc hiện lại. */
    public Review setHidden(long id, boolean hidden) throws SQLException {
        Review after = db.tx(c -> {
            Review r = dao.findById(c, id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đánh giá #" + id));
            if (r.hidden() == hidden) return r;
            dao.setHidden(c, id, hidden);
            audit.record(c, hidden ? "Ẩn đánh giá" : "Hiện đánh giá", r.productName(), r.rating() + " sao" + (r.comment() == null ? "" : ": " + r.comment()));
            return dao.findById(c, id).orElseThrow();
        });
        live.publish(Topic.PRODUCTS);
        return after;
    }

    private OnlineOrder order(java.sql.Connection c, String token) throws SQLException {
        return onlineOrderDao.findByToken(c, token).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
    }

    /** "Trần Thị An" → "An": đủ thân thiện mà không lộ họ tên khách. */
    static String givenName(String fullName) {
        String[] words = fullName.trim().split("\\s+");
        String last = words[words.length - 1];
        return last.length() > 30 ? last.substring(0, 30) : last;
    }
}
