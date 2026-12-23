-- =====================================================================
--  Quy trình giao hàng: Chờ xác nhận → Đã xác nhận → Đang giao → Hoàn tất.
--  Chạy sau 03. Giữ nguyên dữ liệu và chạy lại nhiều lần được,
--  nên dùng được cho cả database đang có đơn hàng.
-- =====================================================================
BEGIN;

ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check
    CHECK (status IN ('PENDING', 'CONFIRMED', 'SHIPPING', 'PAID', 'CANCELLED'));

-- Mỗi đơn online đi qua một trạng thái tối đa một lần, nên (đơn, trạng thái) là khóa chính.
CREATE TABLE IF NOT EXISTS online_order_history (
    order_id     INTEGER      NOT NULL REFERENCES online_orders(order_id) ON DELETE CASCADE,
    status       VARCHAR(10)  NOT NULL,
    note         VARCHAR(255),                                    -- lý do hủy, khách xem được
    employee_id  INTEGER      NOT NULL REFERENCES employees(id),  -- "Đơn online" nếu là khách hoặc hệ thống
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (order_id, status)
);

-- Đơn có từ trước: lấy lúc đặt và lần cập nhật cuối làm mốc thời gian
INSERT INTO online_order_history (order_id, status, employee_id, created_at)
SELECT o.id, 'PENDING', o.employee_id, o.created_at FROM orders o JOIN online_orders oo ON oo.order_id = o.id
ON CONFLICT DO NOTHING;
INSERT INTO online_order_history (order_id, status, employee_id, created_at)
SELECT o.id, o.status, o.employee_id, o.updated_at FROM orders o JOIN online_orders oo ON oo.order_id = o.id
WHERE o.status <> 'PENDING'
ON CONFLICT DO NOTHING;

COMMIT;
