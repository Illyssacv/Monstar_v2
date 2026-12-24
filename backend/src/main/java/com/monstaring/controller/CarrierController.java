package com.monstaring.controller;

import com.monstaring.carrier.GhtkTracker;
import com.monstaring.http.ApiException;
import com.monstaring.model.CarrierInfo;
import com.monstaring.service.CarrierSync;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Hãng vận chuyển: danh sách hãng tự cập nhật được, và nơi nhận tin từ GHTK. */
@RestController
@RequestMapping("/api/carriers")
public class CarrierController {

    private static final Logger log = LoggerFactory.getLogger(CarrierController.class);
    private static final int MIN_SECRET_LENGTH = 16;

    private final CarrierSync sync;
    private final byte[] ghtkSecret;

    public CarrierController(CarrierSync sync, @Value("${ghtk.webhook-secret}") String ghtkSecret) {
        this.sync = sync;
        this.ghtkSecret = ghtkSecret.trim().getBytes(StandardCharsets.UTF_8);
        if (this.ghtkSecret.length > 0 && this.ghtkSecret.length < MIN_SECRET_LENGTH) {
            throw new IllegalStateException("ghtk.webhook-secret phải dài ít nhất " + MIN_SECRET_LENGTH + " ký tự");
        }
    }

    @GetMapping
    @PreAuthorize("hasRole('CASHIER')")
    public List<CarrierInfo> carriers() {
        return sync.carriers();
    }

    /**
     * GHTK gọi khi đơn đổi trạng thái. Đường dẫn đăng ký với GHTK có kèm {@code ?hash=<ghtk.webhook-secret>};
     * ai không biết mã này thì bị từ chối. GHTK chỉ gửi lại một lần nếu không nhận được 200, phần còn lại do lần tự kiểm tra định kỳ bù.
     */
    @PostMapping(path = "/ghtk/webhook", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> ghtkJson(@RequestParam(required = false) String hash, @RequestBody Map<String, Object> body)
            throws SQLException {
        return receiveGhtk(hash, body);
    }

    @PostMapping(path = "/ghtk/webhook", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public Map<String, Object> ghtkForm(@RequestParam(required = false) String hash, @RequestParam Map<String, String> form)
            throws SQLException {
        return receiveGhtk(hash, form);
    }

    private Map<String, Object> receiveGhtk(String hash, Map<String, ?> body) throws SQLException {
        if (ghtkSecret.length == 0 || hash == null
                || !MessageDigest.isEqual(ghtkSecret, hash.getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.forbidden("Sai mã bảo mật webhook");
        }
        String label = text(body, "label_id"), partner = text(body, "partner_id");
        int status;
        try {
            status = Integer.parseInt(text(body, "status_id"));
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("status_id phải là số");
        }
        String cod = text(body, "pick_money");
        var event = GhtkTracker.event(status, text(body, "reason"), text(body, "action_time"),
                cod.matches("\\d{1,15}") ? Long.valueOf(cod) : null, text(body, "return_part_package").equals("1"));
        if (event.isPresent() && !sync.receiveGhtk(label, partner, event.get())) {
            log.info("Tin GHTK về vận đơn {} (mã {}) không khớp đơn nào đang giao", label, status);
        }
        return Map.of("success", true);
    }

    private static String text(Map<String, ?> body, String key) {
        return Objects.toString(body.get(key), "").trim();
    }
}
