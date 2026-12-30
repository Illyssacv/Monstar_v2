-- =====================================================================
--  Ảnh sản phẩm tải lên. Nằm trong database để sao lưu, khôi phục đi cùng dữ liệu; mỗi ảnh đã thu nhỏ nên chỉ vài trăm KB.
--  Ảnh không bao giờ sửa, chỉ thêm và xóa, nên trình duyệt lưu lại theo id được.
-- =====================================================================
CREATE TABLE product_images (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id  INTEGER     NOT NULL REFERENCES products(id),
    position    INTEGER     NOT NULL DEFAULT 0,          -- nhỏ lên trước, ảnh đầu là ảnh chính
    data        BYTEA       NOT NULL CHECK (octet_length(data) BETWEEN 1 AND 2000000),     -- JPEG
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_product_images_product ON product_images(product_id, position, id);
