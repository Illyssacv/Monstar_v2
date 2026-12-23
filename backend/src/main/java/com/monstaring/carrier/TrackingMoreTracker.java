package com.monstaring.carrier;

import com.monstaring.carrier.CarrierEvent.Step;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * TrackingMore: dịch vụ trung gian tra vận đơn của nhiều hãng. Dùng cho Shopee Express vì hãng này
 * không công khai API, chỉ cấp riêng cho từng shop. Hãng khác thêm được ở {@code trackingmore.couriers}.
 * API v4: đăng ký mã vận đơn một lần, sau đó đọc lại trạng thái.
 */
@Component
public class TrackingMoreTracker implements CarrierTracker {

    private static final Logger log = LoggerFactory.getLogger(TrackingMoreTracker.class);
    private static final int MAX_PER_CALL = 40;

    private final RestClient http;
    private final boolean configured;
    private final Map<String, String> couriers = new LinkedHashMap<>();   // tên hãng → mã hãng của TrackingMore

    /** @param couriers dạng "Shopee Express=spx-vn,Tên hãng=mã" */
    public TrackingMoreTracker(@Value("${trackingmore.base-url}") String baseUrl,
                               @Value("${trackingmore.api-key}") String apiKey,
                               @Value("${trackingmore.couriers}") List<String> couriers) {
        this.configured = !apiKey.isBlank();
        this.http = CarrierHttp.client(baseUrl).defaultHeader("Tracking-Api-Key", apiKey.trim()).build();
        for (String pair : couriers) {
            String[] parts = pair.split("=", 2);
            if (parts.length != 2) throw new IllegalStateException("trackingmore.couriers phải có dạng Tên hãng=mã: " + pair);
            this.couriers.put(parts[0].trim(), parts[1].trim());
        }
    }

    @Override
    public List<String> carriers() { return List.copyOf(couriers.keySet()); }

    @Override
    public boolean configured() { return configured; }

    @Override
    public Map<String, CarrierEvent> track(String carrier, Collection<String> trackingCodes) {
        String courier = couriers.get(carrier);
        Map<String, CarrierEvent> events = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<String> codes = List.copyOf(trackingCodes);
        for (int i = 0; i < codes.size(); i += MAX_PER_CALL) {
            List<String> batch = codes.subList(i, Math.min(i + MAX_PER_CALL, codes.size()));
            try {
                List<String> unknown = new ArrayList<>(batch);
                JsonNode body = http.get().uri(u -> u.path("/v4/trackings/get")
                                .queryParam("tracking_numbers", "{codes}").queryParam("courier_code", "{courier}")
                                .build(String.join(",", batch), courier))
                        .retrieve().body(JsonNode.class);
                for (JsonNode t : body == null ? List.<JsonNode>of() : body.path("data")) {
                    String code = t.path("tracking_number").asString("");
                    unknown.removeIf(code::equalsIgnoreCase);
                    event(t.path("delivery_status").asString(""), t.path("latest_checkpoint_time").asString(null))
                            .ifPresent(e -> events.put(code, e));
                }
                for (String code : unknown) register(code, courier);
            } catch (Exception e) {
                log.warn("Chưa tra được đơn {} qua TrackingMore: {}", carrier, e.getMessage());
            }
        }
        return events;
    }

    private void register(String code, String courier) {
        try {
            http.post().uri("/v4/trackings/create").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("tracking_number", code, "courier_code", courier)).retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.warn("TrackingMore chưa nhận mã vận đơn {}: {}", code, e.getMessage());
        }
    }

    /** pending, notfound, inforeceived, expired: chưa có gì để báo cho khách. */
    static Optional<CarrierEvent> event(String status, String time) {
        Step step = switch (status) {
            case "transit" -> Step.IN_TRANSIT;
            case "pickup" -> Step.DELIVERING;          // "Out for delivery" theo cách gọi của TrackingMore
            case "undelivered" -> Step.DELIVERY_FAILED;
            case "exception" -> Step.PROBLEM;          // trả về người gửi, hư hỏng hoặc thất lạc
            case "delivered" -> Step.DELIVERED;
            default -> null;
        };
        if (step == null) return Optional.empty();
        String day = time != null && time.matches("\\d{4}-\\d{2}-\\d{2}.*") ? time.substring(0, 10) : null;
        return Optional.of(new CarrierEvent(step, null, day, step == Step.DELIVERED));
    }
}
