-- =====================================================================
--  Đánh giá sản phẩm, chỉ từ đơn online đã hoàn tất: mỗi món trong đơn một đánh giá.
-- =====================================================================
CREATE TABLE product_reviews (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id     INTEGER      NOT NULL REFERENCES online_orders(order_id) ON DELETE CASCADE,
    product_id   INTEGER      NOT NULL REFERENCES products(id),
    author_name  VARCHAR(30)  NOT NULL,                 -- chỉ tên gọi, không có họ và số điện thoại
    rating       SMALLINT     NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment      VARCHAR(500),
    hidden       BOOLEAN      NOT NULL DEFAULT FALSE,   -- quản lý ẩn khỏi web khách
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (order_id, product_id)
);
CREATE INDEX idx_product_reviews_product ON product_reviews(product_id) WHERE NOT hidden;

ALTER TABLE inbox_messages
    DROP CONSTRAINT inbox_messages_kind_check,
    ADD CONSTRAINT inbox_messages_kind_check
        CHECK (kind IN ('ORDER', 'LEAVE', 'SCHEDULE', 'ATTENDANCE', 'CASH', 'REPORT', 'NOTICE', 'PACKING', 'STOCK', 'REVIEW'));
