package com.monstaring.carrier;

/**
 * Tin từ hãng vận chuyển, đã quy về các bước chung.
 *
 * @param step      bước hiện tại của kiện hàng
 * @param detail    chi tiết hãng gửi kèm (lý do hoãn, ...), có thể null
 * @param day       ngày xảy ra (yyyy-MM-dd), để phân biệt các lần hoãn / giao lại ở những ngày khác nhau; có thể null
 * @param official  trạng thái chính thức của hãng; false là shipper báo tạm, có thể bị sửa lại nên chỉ để khách
 *                  biết chứ không đổi trạng thái đơn
 * @param collected tiền hãng thu hộ (COD), null nếu hãng không cho biết
 */
public record CarrierEvent(Step step, String detail, String day, boolean official, Long collected) {

    public enum Step {
        ACCEPTED("đã tiếp nhận đơn", false, false),
        PICKING("đang đến lấy hàng", false, false),
        PICKED_UP("đã lấy hàng", true, false),
        IN_TRANSIT("đang vận chuyển hàng", true, false),
        DELIVERING("đang giao hàng tới bạn", true, false),
        DELAYED("hẹn giao lại", true, false),
        DELIVERED("đã giao hàng", true, false),
        PICKUP_DELAYED("hẹn lấy hàng lại", false, false),
        // Các bước dưới cần nhân viên xử lý
        PARTIALLY_DELIVERED("đã giao một phần đơn hàng", true, true),
        PICKUP_FAILED("không lấy được hàng", false, true),
        DELIVERY_FAILED("chưa giao được hàng", true, true),
        RETURNING("đang trả hàng về cửa hàng", true, true),
        RETURNED("đã trả hàng về cửa hàng", true, true),
        PROBLEM("báo kiện hàng gặp sự cố", true, true),
        CANCELLED("đã hủy vận đơn", false, true);

        private final String text;
        private final boolean hasGoods;
        private final boolean needsAttention;

        Step(String text, boolean hasGoods, boolean needsAttention) {
            this.text = text;
            this.hasGoods = hasGoods;
            this.needsAttention = needsAttention;
        }

        /** Hãng đang giữ hàng, tức là đơn đã rời cửa hàng. */
        public boolean hasGoods() { return hasGoods; }

        public boolean needsAttention() { return needsAttention; }

        private boolean repeatable() {
            return this == DELAYED || this == PICKUP_DELAYED || this == DELIVERING || this == DELIVERY_FAILED;
        }
    }

    /** Khóa chống ghi trùng: hãng gửi lại webhook, hoặc webhook và lần tự kiểm tra cùng báo một bước. */
    public String key(String carrier) {
        return carrier + ":" + step + (official ? "" : ":shipper") + (step.repeatable() && day != null ? ":" + day : "");
    }

    /** Câu hiện cho khách, ví dụ "GHTK hẹn giao lại: Không gọi được cho người nhận". */
    public String message(String carrier) {
        String text = carrier + (official ? " " : ": shipper báo ") + step.text + (detail == null || detail.isBlank() ? "" : ": " + detail.trim());
        return text.length() <= 200 ? text : text.substring(0, 197) + "...";
    }
}
