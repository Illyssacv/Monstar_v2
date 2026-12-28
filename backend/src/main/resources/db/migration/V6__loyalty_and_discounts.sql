-- =====================================================================
--  Đổi điểm, lịch sử điểm, mã khuyến mãi và giá giảm theo sản phẩm.
-- =====================================================================
-- Giá giảm có hiệu lực tới hết ngày sale_ends_on, NULL là tới khi gỡ
ALTER TABLE products
    ADD COLUMN sale_price   NUMERIC(15,0),
    ADD COLUMN sale_ends_on DATE,
    ADD CONSTRAINT products_sale_price_check CHECK (sale_price > 0 AND sale_price < price);

-- code lưu chữ hoa. Số lượt đã dùng không lưu ở đây mà đếm từ orders, nên hủy đơn là tự trả lại lượt
CREATE TABLE vouchers (
    id                     INTEGER       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code                   VARCHAR(30)   NOT NULL,
    name                   VARCHAR(100)  NOT NULL,
    kind                   VARCHAR(10)   NOT NULL CHECK (kind IN ('PERCENT', 'AMOUNT')),
    value                  NUMERIC(15,0) NOT NULL CHECK (value > 0 AND (kind = 'AMOUNT' OR value <= 100)),
    max_discount           NUMERIC(15,0) CHECK (max_discount > 0),
    min_order              NUMERIC(15,0) NOT NULL DEFAULT 0 CHECK (min_order >= 0),
    starts_on              DATE,
    ends_on                DATE,
    max_uses               INTEGER       CHECK (max_uses > 0),
    max_uses_per_customer  INTEGER       CHECK (max_uses_per_customer > 0),
    active                 BOOLEAN       NOT NULL DEFAULT TRUE,
    deleted                BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at             TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CHECK (ends_on >= starts_on)
);
CREATE UNIQUE INDEX uq_vouchers_code ON vouchers(code) WHERE deleted = FALSE;

-- orders.discount là tổng mọi khoản giảm: thu ngân tự nhập + mã khuyến mãi + đổi điểm
ALTER TABLE orders
    ADD COLUMN voucher_id        INTEGER       REFERENCES vouchers(id),
    ADD COLUMN voucher_discount  NUMERIC(15,0) NOT NULL DEFAULT 0 CHECK (voucher_discount >= 0),
    ADD COLUMN points_used       INTEGER       NOT NULL DEFAULT 0 CHECK (points_used >= 0),
    ADD COLUMN points_discount   NUMERIC(15,0) NOT NULL DEFAULT 0 CHECK (points_discount >= 0),
    ADD COLUMN point_rate        NUMERIC(4,2)  NOT NULL DEFAULT 1 CHECK (point_rate >= 0),    -- hệ số tích điểm theo hạng lúc bán
    ADD CONSTRAINT orders_discount_parts_check CHECK (voucher_discount + points_discount <= discount);
CREATE INDEX idx_orders_customer ON orders(customer_id);
CREATE INDEX idx_orders_voucher  ON orders(voucher_id) WHERE voucher_id IS NOT NULL;

-- Mọi lần điểm thay đổi. balance là số điểm sau khi đổi
CREATE TABLE point_entries (
    id           INTEGER      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id  INTEGER      NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
    order_id     INTEGER      REFERENCES orders(id) ON DELETE CASCADE,
    change       INTEGER      NOT NULL CHECK (change <> 0),
    balance      INTEGER      NOT NULL CHECK (balance >= 0),
    reason       VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_point_entries_customer ON point_entries(customer_id, id DESC);
INSERT INTO point_entries (customer_id, change, balance, reason)
SELECT id, loyalty_points, loyalty_points, 'Số dư trước khi có lịch sử điểm' FROM customers WHERE loyalty_points > 0;
