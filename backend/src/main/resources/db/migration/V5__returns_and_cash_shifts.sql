-- =====================================================================
--  Trả hàng một phần và ca thu ngân (đối chiếu tiền mặt).
-- =====================================================================
-- Một lần khách trả hàng. Hóa đơn gốc giữ nguyên, tiền đã hoàn là tổng các dòng ở đây.
CREATE TABLE order_returns (
    id             INTEGER       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id       INTEGER       NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    employee_id    INTEGER       NOT NULL REFERENCES employees(id),
    refund_amount  NUMERIC(15,0) NOT NULL CHECK (refund_amount >= 0),
    refund_method  VARCHAR(10)   NOT NULL CHECK (refund_method IN ('CASH', 'TRANSFER')),
    reason         VARCHAR(200),
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_order_returns_order ON order_returns(order_id);

CREATE TABLE order_return_items (
    return_id   INTEGER NOT NULL REFERENCES order_returns(id) ON DELETE CASCADE,
    product_id  INTEGER NOT NULL REFERENCES products(id),
    quantity    INTEGER NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (return_id, product_id)
);

-- Ca thu ngân: mỗi nhân viên một ngăn tiền, nên mỗi người chỉ có một ca đang mở
CREATE TABLE cash_shifts (
    id            INTEGER       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    employee_id   INTEGER       NOT NULL REFERENCES employees(id),
    opened_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    opening_cash  NUMERIC(15,0) NOT NULL CHECK (opening_cash >= 0),
    closed_at     TIMESTAMPTZ,
    closed_by     INTEGER       REFERENCES employees(id),
    counted_cash  NUMERIC(15,0) CHECK (counted_cash >= 0),
    note          VARCHAR(200),
    CHECK ((closed_at IS NULL) = (counted_cash IS NULL))
);
CREATE UNIQUE INDEX uq_cash_shifts_open ON cash_shifts(employee_id) WHERE closed_at IS NULL;
CREATE INDEX idx_cash_shifts_opened ON cash_shifts(opened_at DESC);

-- Tiền mặt vào (+) / ra (-) ngăn tiền. shift_id NULL: lúc đó nhân viên chưa mở ca
CREATE TABLE cash_entries (
    id           INTEGER       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shift_id     INTEGER       REFERENCES cash_shifts(id),
    employee_id  INTEGER       NOT NULL REFERENCES employees(id),
    order_id     INTEGER       NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    amount       NUMERIC(15,0) NOT NULL CHECK (amount <> 0),
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_cash_entries_shift ON cash_entries(shift_id);
