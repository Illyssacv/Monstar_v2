-- =====================================================================
--  Mon Staring – Pet Shop Management
--  PostgreSQL 14+ schema
--  Chạy:  psql -U postgres -d pet_shop_db -f 01_schema.sql
--  (Tạo DB trước:  CREATE DATABASE pet_shop_db ENCODING 'UTF8';)
-- =====================================================================

-- Xóa sạch để chạy lại nhiều lần
DROP TABLE IF EXISTS online_order_updates, online_order_history, online_orders CASCADE;  -- tạo ở 03_online_shop.sql, 04_delivery.sql
DROP TABLE IF EXISTS inventory_transactions, order_details, orders,
                     attendance, schedules, shift_types, employee_leaves,
                     customers, products, categories, employees CASCADE;
DROP FUNCTION IF EXISTS set_updated_at() CASCADE;

-- Tự cập nhật cột updated_at mỗi khi UPDATE
CREATE FUNCTION set_updated_at() RETURNS trigger AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------------
-- 1. employees – nhân viên & tài khoản đăng nhập
-- ---------------------------------------------------------------------
CREATE TABLE employees (
    id             INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name      VARCHAR(100) NOT NULL,
    username       VARCHAR(50)  NOT NULL UNIQUE,
    password_hash  VARCHAR(255) NOT NULL,                 -- Argon2id
    role           VARCHAR(20)  NOT NULL
                   CHECK (role IN ('MANAGER', 'CASHIER', 'ASSISTANT')),
    phone          VARCHAR(15)  UNIQUE,
    email          VARCHAR(100),
    barcode_hash   CHAR(64)     UNIQUE,                   -- SHA-256 của mã thẻ chấm công
    status         VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE'
                   CHECK (status IN ('ACTIVE', 'INACTIVE')),  -- "xóa" = INACTIVE
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------
-- 2. categories – danh mục sản phẩm
-- ---------------------------------------------------------------------
CREATE TABLE categories (
    id           INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name         VARCHAR(100) NOT NULL UNIQUE,
    description  TEXT,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE,     -- xóa mềm
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------
-- 3. products – sản phẩm (thức ăn, phụ kiện, thú cưng...)
-- ---------------------------------------------------------------------
CREATE TABLE products (
    id              INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    category_id     INTEGER       NOT NULL REFERENCES categories(id),
    name            VARCHAR(150)  NOT NULL,
    barcode         VARCHAR(50)   UNIQUE,
    price           NUMERIC(15,0) NOT NULL CHECK (price >= 0),    -- VND, không số lẻ
    stock_quantity  INTEGER       NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0), -- chặn âm kho
    unit            VARCHAR(20)   NOT NULL DEFAULT 'cái',
    description     TEXT,
    image_url       VARCHAR(255),
    version         INTEGER       NOT NULL DEFAULT 0,             -- optimistic lock
    deleted         BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_products_category ON products(category_id);
CREATE INDEX idx_products_name     ON products(lower(name));

-- ---------------------------------------------------------------------
-- 4. customers – khách hàng
-- ---------------------------------------------------------------------
CREATE TABLE customers (
    id              INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name       VARCHAR(100) NOT NULL,
    phone           VARCHAR(15)  NOT NULL UNIQUE,
    email           VARCHAR(100),
    address         VARCHAR(255),
    loyalty_points  INTEGER      NOT NULL DEFAULT 0 CHECK (loyalty_points >= 0),
    deleted         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------
-- 5. orders – hóa đơn bán hàng (POS)
-- ---------------------------------------------------------------------
CREATE TABLE orders (
    id              INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code            VARCHAR(30)   NOT NULL UNIQUE,                -- HD20261207-0001
    customer_id     INTEGER       REFERENCES customers(id),       -- NULL = khách lẻ
    employee_id     INTEGER       NOT NULL REFERENCES employees(id),
    total_amount    NUMERIC(15,0) NOT NULL CHECK (total_amount >= 0),
    discount        NUMERIC(15,0) NOT NULL DEFAULT 0 CHECK (discount >= 0),
    final_amount    NUMERIC(15,0) NOT NULL CHECK (final_amount >= 0),
    payment_method  VARCHAR(10)   NOT NULL DEFAULT 'CASH'
                    CHECK (payment_method IN ('CASH', 'QR', 'CARD')),
    status          VARCHAR(10)   NOT NULL DEFAULT 'PAID'
                    CHECK (status IN ('PENDING', 'PAID', 'CANCELLED')),
    note            VARCHAR(255),
    deleted         BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_orders_created ON orders(created_at);

-- ---------------------------------------------------------------------
-- 6. order_details – chi tiết hóa đơn
-- ---------------------------------------------------------------------
CREATE TABLE order_details (
    id          INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id    INTEGER       NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id  INTEGER       NOT NULL REFERENCES products(id),
    quantity    INTEGER       NOT NULL CHECK (quantity > 0),
    unit_price  NUMERIC(15,0) NOT NULL CHECK (unit_price >= 0),   -- giá tại thời điểm bán
    subtotal    NUMERIC(15,0) NOT NULL CHECK (subtotal >= 0),
    UNIQUE (order_id, product_id)
);

-- ---------------------------------------------------------------------
-- 7. inventory_transactions – nhập / xuất / điều chỉnh kho (UC Inventory)
-- ---------------------------------------------------------------------
CREATE TABLE inventory_transactions (
    id           INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id   INTEGER     NOT NULL REFERENCES products(id),
    employee_id  INTEGER     NOT NULL REFERENCES employees(id),
    type         VARCHAR(10) NOT NULL CHECK (type IN ('IMPORT', 'EXPORT', 'ADJUST', 'SALE')),
    quantity     INTEGER     NOT NULL,                            -- + nhập, - xuất
    note         VARCHAR(255),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------
-- 8. shift_types + schedules – phân ca
-- ---------------------------------------------------------------------
CREATE TABLE shift_types (
    id          INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(50) NOT NULL UNIQUE,
    start_time  TIME        NOT NULL,
    end_time    TIME        NOT NULL
);

CREATE TABLE schedules (
    id             INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    employee_id    INTEGER     NOT NULL REFERENCES employees(id),
    shift_type_id  INTEGER     NOT NULL REFERENCES shift_types(id),
    work_date      DATE        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (employee_id, work_date, shift_type_id)
);

-- ---------------------------------------------------------------------
-- 9. attendance – chấm công (quét barcode: check-in rồi check-out)
-- ---------------------------------------------------------------------
CREATE TABLE attendance (
    id           INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    employee_id  INTEGER     NOT NULL REFERENCES employees(id),
    work_date    DATE        NOT NULL DEFAULT CURRENT_DATE,
    check_in     TIMESTAMPTZ NOT NULL DEFAULT now(),
    check_out    TIMESTAMPTZ,
    UNIQUE (employee_id, work_date)
);

-- ---------------------------------------------------------------------
-- 10. employee_leaves – nghỉ phép
-- ---------------------------------------------------------------------
CREATE TABLE employee_leaves (
    id           INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    employee_id  INTEGER      NOT NULL REFERENCES employees(id),
    start_date   DATE         NOT NULL,
    end_date     DATE         NOT NULL,
    reason       VARCHAR(255),
    status       VARCHAR(10)  NOT NULL DEFAULT 'PENDING'
                 CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    approved_by  INTEGER      REFERENCES employees(id),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (end_date >= start_date)
);

-- Trigger updated_at
CREATE TRIGGER trg_employees_upd  BEFORE UPDATE ON employees  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_categories_upd BEFORE UPDATE ON categories FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_products_upd   BEFORE UPDATE ON products   FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_customers_upd  BEFORE UPDATE ON customers  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_orders_upd     BEFORE UPDATE ON orders     FOR EACH ROW EXECUTE FUNCTION set_updated_at();
