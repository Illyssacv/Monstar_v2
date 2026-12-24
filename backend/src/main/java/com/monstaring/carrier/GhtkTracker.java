package com.monstaring.carrier;

import com.monstaring.carrier.CarrierEvent.Step;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Giao Hàng Tiết Kiệm. Hai đường vào dùng chung bảng mã trạng thái:
 *  - webhook: GHTK gọi {@code POST /api/carriers/ghtk/webhook} mỗi khi đơn đổi trạng thái
 *  - tra cứu: {@code GET /services/shipment/v2/{mã}} theo chu kỳ, chạy được cả khi máy chủ không có địa chỉ công khai
 * Tài liệu: https://api.ghtk.vn/en/docs/submit-order/webhook và .../tracking-status
 */
@Component
public class GhtkTracker implements CarrierTracker {

    public static final String NAME = "GHTK";
    private static final Logger log = LoggerFactory.getLogger(GhtkTracker.class);

    private final RestClient http;
    private final boolean configured;

    public GhtkTracker(@Value("${ghtk.base-url}") String baseUrl, @Value("${ghtk.token}") String token,
                       @Value("${ghtk.partner-code}") String partnerCode) {
        this.configured = !token.isBlank();
        var builder = CarrierHttp.client(baseUrl).defaultHeader("Token", token.trim());
        if (!partnerCode.isBlank()) builder.defaultHeader("X-Client-Source", partnerCode.trim());
        this.http = builder.build();
    }

    @Override
    public List<String> carriers() { return List.of(NAME); }

    @Override
    public boolean configured() { return configured; }

    @Override
    public Map<String, CarrierEvent> track(String carrier, Collection<String> trackingCodes) {
        Map<String, CarrierEvent> events = new LinkedHashMap<>();
        for (String code : trackingCodes) {
            try {
                JsonNode body = http.get().uri("/services/shipment/v2/{code}", code).retrieve().body(JsonNode.class);
                if (body == null || !body.path("success").asBoolean(false)) {
                    log.warn("GHTK không trả trạng thái của {}: {}", code, body == null ? "" : body.path("message").asString(""));
                    continue;
                }
                JsonNode order = body.path("order");
                event(order.path("status").asInt(0), null, order.path("modified").asString(null),
                        order.hasNonNull("pick_money") ? order.path("pick_money").asLong() : null, false)
                        .ifPresent(e -> events.put(code, e));
            } catch (Exception e) {
                log.warn("Chưa tra được đơn GHTK {}: {}", code, e.getMessage());
            }
        }
        return events;
    }

    /**
     * Mã trạng thái GHTK → bước chung. Rỗng với mã không liên quan tới khách (chưa tiếp nhận,
     * đối soát trả hàng, bồi hoàn) và mã GHTK thêm sau này.
     *
     * @param time      thời điểm bắt đầu bằng yyyy-MM-dd, có thể null
     * @param collected tiền thu hộ, có thể null
     * @param partial   GHTK báo đơn chỉ giao được một phần (return_part_package = 1)
     */
    public static Optional<CarrierEvent> event(int status, String reason, String time, Long collected, boolean partial) {
        Step step = switch (status) {
            case 2 -> Step.ACCEPTED;
            case 12 -> Step.PICKING;
            case 3, 123 -> Step.PICKED_UP;
            case 4 -> Step.DELIVERING;
            case 10, 410 -> Step.DELAYED;
            case 5, 6, 45 -> partial ? Step.PARTIALLY_DELIVERED : Step.DELIVERED;
            case 8, 128 -> Step.PICKUP_DELAYED;
            case 7, 127 -> Step.PICKUP_FAILED;
            case 9, 49 -> Step.DELIVERY_FAILED;
            case 20 -> Step.RETURNING;
            case 21 -> Step.RETURNED;
            case -1 -> Step.CANCELLED;
            default -> null;
        };
        if (step == null) return Optional.empty();
        String day = time != null && time.matches("\\d{4}-\\d{2}-\\d{2}.*") ? time.substring(0, 10) : null;
        // Theo tài liệu GHTK, các mã này do shipper báo, chỉ để tham khảo và có thể được sửa lại
        boolean official = switch (status) {
            case 123, 127, 128, 45, 49, 410 -> false;
            default -> true;
        };
        return Optional.of(new CarrierEvent(step, reason, day, official, collected));
    }
}
