-- =====================================================================
--  Nhà cung cấp, phiếu nhập, lô hàng (giá nhập, hạn sử dụng) và ngưỡng sắp hết hàng.
-- =====================================================================
ALTER TABLE products ADD COLUMN low_stock_at INTEGER NOT NULL DEFAULT 10 CHECK (low_stock_at >= 0);

CREATE TABLE suppliers (
    id          INTEGER      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    phone       VARCHAR(15),
    address     VARCHAR(255),
    note        VARCHAR(255),
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE stock_receipts (
    id            INTEGER      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_id   INTEGER      REFERENCES suppliers(id),
    employee_id   INTEGER      NOT NULL REFERENCES employees(id),
    note          VARCHAR(255),
    cancelled_at  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_stock_receipts_created ON stock_receipts(created_at DESC);

-- Mỗi lần nhập một sản phẩm là một lô, cũng là một dòng của phiếu nhập. unit_cost NULL: không biết giá nhập
CREATE TABLE stock_batches (
    id          INTEGER       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id  INTEGER       NOT NULL REFERENCES products(id),
    receipt_id  INTEGER       REFERENCES stock_receipts(id),
    code        VARCHAR(50),                                  -- số lô in trên bao bì
    expires_on  DATE,                                         -- ngày cuối còn dùng được
    unit_cost   NUMERIC(15,0) CHECK (unit_cost >= 0),
    quantity    INTEGER       NOT NULL CHECK (quantity > 0),  -- số lượng lúc nhập
    remaining   INTEGER       NOT NULL CHECK (remaining >= 0),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_stock_batches_product ON stock_batches(product_id) WHERE remaining > 0;
CREATE INDEX idx_stock_batches_expiry  ON stock_batches(expires_on) WHERE remaining > 0;
CREATE INDEX idx_stock_batches_receipt ON stock_batches(receipt_id);

-- Hóa đơn đã lấy hàng từ lô nào. unit_cost chép lại lúc bán, sau này sửa giá của lô thì lãi cũ không đổi
CREATE TABLE order_batches (
    order_id    INTEGER       NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id  INTEGER       NOT NULL REFERENCES products(id),
    batch_id    INTEGER       NOT NULL REFERENCES stock_batches(id) ON DELETE CASCADE,
    quantity    INTEGER       NOT NULL CHECK (quantity > 0),
    returned    INTEGER       NOT NULL DEFAULT 0 CHECK (returned BETWEEN 0 AND quantity),
    unit_cost   NUMERIC(15,0),
    PRIMARY KEY (order_id, product_id, batch_id)
);

-- Hàng đang có trong kho thành một lô chưa rõ giá nhập và hạn dùng
INSERT INTO stock_batches (product_id, quantity, remaining)
SELECT id, stock_quantity, stock_quantity FROM products WHERE stock_quantity > 0;

-- Tổng các lô luôn bằng tồn kho: kiểm tra lúc commit, sai thì cả transaction bị hủy
CREATE FUNCTION check_stock_batches() RETURNS trigger AS $$
DECLARE
    pid      INTEGER := CASE WHEN TG_TABLE_NAME = 'products' THEN (to_jsonb(NEW) ->> 'id')::int
                             ELSE COALESCE(to_jsonb(NEW) ->> 'product_id', to_jsonb(OLD) ->> 'product_id')::int END;
    stock    INTEGER := (SELECT stock_quantity FROM products WHERE id = pid);
    batches  INTEGER := (SELECT COALESCE(sum(remaining), 0) FROM stock_batches WHERE product_id = pid);
BEGIN
    IF stock <> batches THEN
        RAISE EXCEPTION 'Sản phẩm % có tồn kho % nhưng tổng các lô là %', pid, stock, batches;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;
CREATE CONSTRAINT TRIGGER trg_products_batches AFTER INSERT OR UPDATE OF stock_quantity ON products
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_stock_batches();
CREATE CONSTRAINT TRIGGER trg_batches_stock AFTER INSERT OR DELETE OR UPDATE OF remaining, product_id ON stock_batches
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_stock_batches();
