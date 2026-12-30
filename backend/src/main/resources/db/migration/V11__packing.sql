-- =====================================================================
--  Đóng gói đơn online: ai gói xong lúc nào. Chỉ dùng trong cửa hàng, không hiện cho khách.
-- =====================================================================
ALTER TABLE online_orders
    ADD COLUMN packed_at  TIMESTAMPTZ,
    ADD COLUMN packed_by  INTEGER REFERENCES employees(id),
    ADD CONSTRAINT online_orders_packed_check CHECK ((packed_at IS NULL) = (packed_by IS NULL));
