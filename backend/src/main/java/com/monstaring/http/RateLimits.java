package com.monstaring.http;

import com.monstaring.log.Log;
import com.monstaring.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/** Các giới hạn số lượt theo IP, cấu hình bằng rate-limit.* trong application.properties. */
@Component
public class RateLimits {

    private static final Log log = Log.of(RateLimits.class);

    private final RateLimiter failedLogins;
    private final RateLimiter shopOrders;
    private final RateLimiter shopRequests;
    private final RateLimiter clientLogs;
    private final RateLimiter shopCodes;
    private final RateLimiter shopImages;
    private final Set<String> trustedProxies;

    public RateLimits(@Value("${rate-limit.login}") String login,
                      @Value("${rate-limit.shop-orders}") String shopOrders,
                      @Value("${rate-limit.shop}") String shop,
                      @Value("${rate-limit.client-logs}") String clientLogs,
                      @Value("${rate-limit.shop-code-ip}") String shopCodes,
                      @Value("${rate-limit.shop-images}") String shopImages,
                      @Value("${rate-limit.trusted-proxies}") Set<String> trustedProxies) {
        this.failedLogins = RateLimiter.parse(login);
        this.shopOrders = RateLimiter.parse(shopOrders);
        this.shopRequests = RateLimiter.parse(shop);
        this.clientLogs = RateLimiter.parse(clientLogs);
        this.shopCodes = RateLimiter.parse(shopCodes);
        this.shopImages = RateLimiter.parse(shopImages);
        this.trustedProxies = trustedProxies.stream().map(ClientIp::normalize).collect(Collectors.toSet());
    }

    public void shopRequest(HttpServletRequest request) {
        acquire(shopRequests, clientIp(request));
    }

    public void shopImage(HttpServletRequest request) {
        acquire(shopImages, clientIp(request));
    }

    public void clientLog(HttpServletRequest request) {
        acquire(clientLogs, clientIp(request));
    }

    /** Mỗi mã đăng nhập là một email gửi đi, nên một máy không gửi được tới quá nhiều địa chỉ. */
    public void shopCode(HttpServletRequest request) {
        acquire(shopCodes, clientIp(request));
    }

    @FunctionalInterface
    public interface Work<T> {
        T run() throws Exception;
    }

    /**
     * Chỉ tính lần đăng nhập sai. Lượt được tính trước khi kiểm tra mật khẩu rồi trả lại nếu đúng,
     * để gửi dồn nhiều request cùng lúc cũng không lọt qua giới hạn.
     */
    public <T> T countFailedLogin(HttpServletRequest request, Work<T> login) throws Exception {
        String ip = clientIp(request);
        try {
            acquire(failedLogins, ip);
        } catch (ApiException e) {
            log.warn("Chặn đăng nhập từ {} vì sai quá nhiều lần", ip);
            throw e;
        }
        boolean rejected = false;
        try {
            return login.run();
        } catch (ApiException e) {
            rejected = true;
            throw e;
        } finally {
            if (!rejected) failedLogins.release(ip);   // đăng nhập đúng, hoặc lỗi do máy chủ
        }
    }

    /** Chỉ tính đơn đặt thành công: hết hàng, giá đổi hay nhập sai thì không trừ lượt của khách. */
    public <T> T countShopOrder(HttpServletRequest request, Work<T> placeOrder) throws Exception {
        String ip = clientIp(request);
        try {
            acquire(shopOrders, ip);
        } catch (ApiException e) {
            log.warn("Chặn đặt hàng từ {} vì đặt quá nhiều đơn", ip);
            throw e;
        }
        T order = null;
        try {
            order = placeOrder.run();
            return order;
        } finally {
            if (order == null) shopOrders.release(ip);
        }
    }

    public String clientIp(HttpServletRequest request) {
        return ClientIp.resolve(request.getRemoteAddr(), request.getHeaders("X-Forwarded-For"), trustedProxies);
    }

    private static void acquire(RateLimiter limiter, String ip) {
        long wait = limiter.tryAcquire(ip);
        if (wait > 0) throw ApiException.tooManyRequests(wait);
    }
}
