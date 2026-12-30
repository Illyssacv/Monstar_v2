package com.monstaring.service;

import com.monstaring.dao.ShopAccountDao;
import com.monstaring.db.Database;
import com.monstaring.dto.ShopAccountRequest;
import com.monstaring.dto.ShopLoginRequest;
import com.monstaring.http.ApiException;
import com.monstaring.log.Log;
import com.monstaring.model.ShopAccount;
import com.monstaring.model.ShopOrderSummary;
import com.monstaring.notify.Mailer;
import com.monstaring.security.RateLimiter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Tài khoản khách trên web, không bắt buộc để đặt hàng. Đăng nhập bằng mã gửi qua email, lần đầu thì tự tạo tài khoản.
 * Khách chỉ thấy các đơn đặt lúc đã đăng nhập và các đơn có sẵn trên trình duyệt lúc đăng nhập. Không tìm đơn theo số điện thoại,
 * vì số điện thoại khách tự khai chưa được xác minh.
 */
@Service
public class ShopAccountService {

    private static final Log log = Log.of(ShopAccountService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int SESSION_DAYS = 60, MAX_ORDERS = 100, MAX_CLAIMS = 100, MAX_BOUGHT = 12;

    private final Database db;
    private final ShopAccountDao dao;
    private final Mailer mailer;
    private final OneTimeCodes<String> codes;

    /** @param limit số mã mỗi email xin được, dạng số lượt/số giây */
    public ShopAccountService(Database db, ShopAccountDao dao, Mailer mailer, @Value("${rate-limit.shop-code}") String limit) {
        this.db = db;
        this.dao = dao;
        this.mailer = mailer;
        this.codes = new OneTimeCodes<>(RateLimiter.parse(limit), System::nanoTime);
    }

    /** Chưa cài email thì web ẩn chỗ đăng nhập. */
    public boolean available() { return mailer.configured(); }

    /** Trả lời giống nhau dù email đã có tài khoản hay chưa, để không dò được ai là khách của cửa hàng. */
    public Map<String, Object> sendCode(String input) {
        if (!mailer.configured()) throw ApiException.conflict("Cửa hàng chưa mở đăng nhập. Bạn vẫn đặt hàng được mà không cần tài khoản.");
        String email = email(input), code = codes.create(email);
        try {
            mailer.send(email, "Mã đăng nhập " + mailer.shopName() + ": " + code, """
                    Mã đăng nhập của bạn là %s, dùng được trong %d phút.

                    Nếu bạn không yêu cầu mã này thì bỏ qua email, không ai vào được tài khoản khi chưa có mã.

                    %s
                    """.formatted(code, OneTimeCodes.MINUTES, mailer.shopName()));
        } catch (Exception e) {
            codes.discard(email);
            log.error("Không gửi được mã đăng nhập cho khách", e);
            throw ApiException.conflict("Chưa gửi được email. Bạn kiểm tra lại địa chỉ, hoặc thử lại sau ít phút.");
        }
        return Map.of("minutes", OneTimeCodes.MINUTES);
    }

    public record Login(String token, ShopAccount account) {}

    public Login login(ShopLoginRequest r) throws SQLException {
        String email = email(r.email());
        codes.use(email, r.code());
        List<String> orders = r.orders() == null ? List.of() : r.orders().stream().filter(Objects::nonNull).distinct().limit(MAX_CLAIMS).toList();
        String token = newToken();
        ShopAccount account = db.tx(c -> {
            ShopAccount a = dao.login(c, email);
            dao.insertSession(c, hash(token), a.id(), expiry());
            if (!orders.isEmpty()) dao.claimOrders(c, a.id(), orders);
            return a;
        });
        log.info("Khách #{} đăng nhập", account.id());
        return new Login(token, account);
    }

    /** @throws ApiException 401 nếu chưa đăng nhập hoặc phiên đã hết hạn */
    public ShopAccount require(String authorization) throws SQLException {
        ShopAccount a = find(authorization);
        if (a == null) throw ApiException.unauthorized("Bạn chưa đăng nhập, hoặc phiên đã hết hạn");
        return a;
    }

    /** Người đang đăng nhập, null nếu là khách vãng lai. */
    public ShopAccount find(String authorization) throws SQLException {
        String token = tokenOf(authorization);
        if (token == null) return null;
        return db.run(c -> {
            ShopAccount a = dao.findBySession(c, hash(token)).orElse(null);
            if (a != null) dao.extendSession(c, hash(token), expiry());
            return a;
        });
    }

    public ShopAccount update(String authorization, ShopAccountRequest r) throws SQLException {
        ShopAccount a = require(authorization);
        String name = Validate.maxLength(Validate.trimToNull(r.fullName()), "Họ tên", 100);
        String phone = Validate.phone(r.phone(), false);
        String address = Validate.maxLength(Validate.trimToNull(r.address()), "Địa chỉ", 255);
        return db.run(c -> dao.update(c, a.id(), name, phone, address));
    }

    public List<ShopOrderSummary> orders(String authorization) throws SQLException {
        ShopAccount a = require(authorization);
        return db.run(c -> dao.findOrders(c, a.id(), MAX_ORDERS));
    }

    public List<Integer> boughtProducts(String authorization) throws SQLException {
        ShopAccount a = require(authorization);
        return db.run(c -> dao.findBoughtProducts(c, a.id(), MAX_BOUGHT));
    }

    public void logout(String authorization) throws SQLException {
        String token = tokenOf(authorization);
        if (token == null) return;
        db.run(c -> {
            dao.deleteSession(c, hash(token));
            return null;
        });
    }

    /** Xóa tài khoản và mọi phiên. Đơn đã đặt vẫn còn ở cửa hàng, xem được bằng link của đơn. */
    public void delete(String authorization) throws SQLException {
        ShopAccount a = require(authorization);
        db.run(c -> {
            dao.delete(c, a.id());
            return null;
        });
        log.info("Khách #{} xóa tài khoản", a.id());
    }

    @Scheduled(fixedDelay = 60, initialDelay = 5, timeUnit = TimeUnit.MINUTES)
    void deleteExpiredSessions() {
        try {
            db.run(dao::deleteExpiredSessions);
        } catch (SQLException e) {
            log.warn("Chưa dọn được phiên hết hạn của khách, sẽ thử lại sau", e);
        }
    }

    private static String email(String input) {
        return Validate.email(Validate.required(input, "Email")).toLowerCase(Locale.ROOT);
    }

    private static OffsetDateTime expiry() { return OffsetDateTime.now().plusDays(SESSION_DAYS); }

    private static String tokenOf(String authorization) {
        return authorization == null || !authorization.startsWith("Bearer ") ? null : authorization.substring(7).trim();
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
