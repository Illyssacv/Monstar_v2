package com.monstaring.http;

import com.monstaring.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/** Các giới hạn số lượt theo IP, cấu hình bằng rate-limit.* trong application.properties. */
@Component
public class RateLimits {

    private final RateLimiter failedLogins;
    private final RateLimiter shopOrders;
    private final RateLimiter shopRequests;
    private final Set<String> trustedProxies;

    public RateLimits(@Value("${rate-limit.login}") String login,
                      @Value("${rate-limit.shop-orders}") String shopOrders,
                      @Value("${rate-limit.shop}") String shop,
                      @Value("${rate-limit.trusted-proxies}") Set<String> trustedProxies) {
        this.failedLogins = RateLimiter.parse(login);
        this.shopOrders = RateLimiter.parse(shopOrders);
        this.shopRequests = RateLimiter.parse(shop);
        this.trustedProxies = trustedProxies.stream().map(ClientIp::normalize).collect(Collectors.toSet());
    }

    public void shopRequest(HttpServletRequest request) {
        acquire(shopRequests, clientIp(request));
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
        acquire(failedLogins, ip);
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
        acquire(shopOrders, ip);
        T order = null;
        try {
            order = placeOrder.run();
            return order;
        } finally {
            if (order == null) shopOrders.release(ip);
        }
    }

    private String clientIp(HttpServletRequest request) {
        return ClientIp.resolve(request.getRemoteAddr(), request.getHeaders("X-Forwarded-For"), trustedProxies);
    }

    private static void acquire(RateLimiter limiter, String ip) {
        long wait = limiter.tryAcquire(ip);
        if (wait > 0) throw ApiException.tooManyRequests(wait);
    }
}
