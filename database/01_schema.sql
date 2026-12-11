-- =====================================================================
--  Mon Staring – Pet Shop Management
--  MySQL 8.0+ schema (CHECK chỉ được thực thi từ 8.0.16)
--  Chạy:  mysql -u root -p --default-character-set=utf8mb4 pet_shop_db -e "source database/01_schema.sql"
--  (Tạo DB trước:  CREATE DATABASE pet_shop_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;)
--  Collation *_ci => LIKE không phân biệt hoa thường (thay cho ILIKE của PostgreSQL).
-- =====================================================================

SET NAMES utf8mb4;

-- Xóa sạch để chạy lại nhiều lần
SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS inventory_transactions, order_details, orders,
                     attendance, schedules, shift_types, employee_leaves,
                     customers, products, categories, employees;
SET FOREIGN_KEY_CHECKS = 1;

-- updated_at tự cập nhật bằng "ON UPDATE CURRENT_TIMESTAMP" (thay cho trigger của PostgreSQL)

-- ---------------------------------------------------------------------
-- 1. employees – nhân viên & tài khoản đăng nhập
-- ---------------------------------------------------------------------
CREATE TABLE employees (
    id             INT          AUTO_INCREMENT PRIMARY KEY,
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
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 2. categories – danh mục sản phẩm
-- ---------------------------------------------------------------------
CREATE TABLE categories (
    id           INT          AUTO_INCREMENT PRIMARY KEY,
    name         VARCHAR(100) NOT NULL UNIQUE,
    description  TEXT,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE,     -- xóa mềm
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 3. products – sản phẩm (thức ăn, phụ kiện, thú cưng...)
-- ---------------------------------------------------------------------
CREATE TABLE products (
    id              INT           AUTO_INCREMENT PRIMARY KEY,
    category_id     INT           NOT NULL,
    name            VARCHAR(150)  NOT NULL,
    barcode         VARCHAR(50)   UNIQUE,
    price           DECIMAL(15,0) NOT NULL CHECK (price >= 0),    -- VND, không số lẻ
    stock_quantity  INT           NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0), -- chặn âm kho
    unit            VARCHAR(20)   NOT NULL DEFAULT 'cái',
    description     TEXT,
    image_url       VARCHAR(255),
    version         INT           NOT NULL DEFAULT 0,             -- optimistic lock
    deleted         BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (category_id) REFERENCES categories(id),
    INDEX idx_products_name (name)                                -- collation _ci nên không cần lower()
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 4. customers – khách hàng
-- ---------------------------------------------------------------------
CREATE TABLE customers (
    id              INT          AUTO_INCREMENT PRIMARY KEY,
    full_name       VARCHAR(100) NOT NULL,
    phone           VARCHAR(15)  NOT NULL UNIQUE,
    email           VARCHAR(100),
    address         VARCHAR(255),
    loyalty_points  INT          NOT NULL DEFAULT 0 CHECK (loyalty_points >= 0),
    deleted         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 5. orders – hóa đơn bán hàng (POS)
-- ---------------------------------------------------------------------
CREATE TABLE orders (
    id              INT           AUTO_INCREMENT PRIMARY KEY,
    code            VARCHAR(30)   NOT NULL UNIQUE,                -- HD20261207-0001
    customer_id     INT,                                          -- NULL = khách lẻ
    employee_id     INT           NOT NULL,
    total_amount    DECIMAL(15,0) NOT NULL CHECK (total_amount >= 0),
    discount        DECIMAL(15,0) NOT NULL DEFAULT 0 CHECK (discount >= 0),
    final_amount    DECIMAL(15,0) NOT NULL CHECK (final_amount >= 0),
    payment_method  VARCHAR(10)   NOT NULL DEFAULT 'CASH'
                    CHECK (payment_method IN ('CASH', 'QR', 'CARD')),
    status          VARCHAR(10)   NOT NULL DEFAULT 'PAID'
                    CHECK (status IN ('PENDING', 'PAID', 'CANCELLED')),
    note            VARCHAR(255),
    deleted         BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (customer_id) REFERENCES customers(id),
    FOREIGN KEY (employee_id) REFERENCES employees(id),
    INDEX idx_orders_created (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 6. order_details – chi tiết hóa đơn
-- ---------------------------------------------------------------------
CREATE TABLE order_details (
    id          INT           AUTO_INCREMENT PRIMARY KEY,
    order_id    INT           NOT NULL,
    product_id  INT           NOT NULL,
    quantity    INT           NOT NULL CHECK (quantity > 0),
    unit_price  DECIMAL(15,0) NOT NULL CHECK (unit_price >= 0),   -- giá tại thời điểm bán
    subtotal    DECIMAL(15,0) NOT NULL CHECK (subtotal >= 0),
    UNIQUE (order_id, product_id),
    FOREIGN KEY (order_id)   REFERENCES orders(id) ON DELETE CASCADE,
    FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 7. inventory_transactions – nhập / xuất / điều chỉnh kho (UC Inventory)
-- ---------------------------------------------------------------------
CREATE TABLE inventory_transactions (
    id           INT         AUTO_INCREMENT PRIMARY KEY,
    product_id   INT         NOT NULL,
    employee_id  INT         NOT NULL,
    type         VARCHAR(10) NOT NULL CHECK (type IN ('IMPORT', 'EXPORT', 'ADJUST', 'SALE')),
    quantity     INT         NOT NULL,                            -- + nhập, - xuất
    note         VARCHAR(255),
    created_at   TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (product_id)  REFERENCES products(id),
    FOREIGN KEY (employee_id) REFERENCES employees(id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 8. shift_types + schedules – phân ca
-- ---------------------------------------------------------------------
CREATE TABLE shift_types (
    id          INT         AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(50) NOT NULL UNIQUE,
    start_time  TIME        NOT NULL,
    end_time    TIME        NOT NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE schedules (
    id             INT       AUTO_INCREMENT PRIMARY KEY,
    employee_id    INT       NOT NULL,
    shift_type_id  INT       NOT NULL,
    work_date      DATE      NOT NULL,
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (employee_id, work_date, shift_type_id),
    FOREIGN KEY (employee_id)   REFERENCES employees(id),
    FOREIGN KEY (shift_type_id) REFERENCES shift_types(id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 9. attendance – chấm công (quét barcode: check-in rồi check-out)
-- ---------------------------------------------------------------------
CREATE TABLE attendance (
    id           INT       AUTO_INCREMENT PRIMARY KEY,
    employee_id  INT       NOT NULL,
    work_date    DATE      NOT NULL,                       -- DAO ghi CURDATE() (MySQL 8.0.4 chưa hỗ trợ DEFAULT biểu thức)
    check_in     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    check_out    TIMESTAMP NULL,
    UNIQUE (employee_id, work_date),
    FOREIGN KEY (employee_id) REFERENCES employees(id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------
-- 10. employee_leaves – nghỉ phép
-- ---------------------------------------------------------------------
CREATE TABLE employee_leaves (
    id           INT          AUTO_INCREMENT PRIMARY KEY,
    employee_id  INT          NOT NULL,
    start_date   DATE         NOT NULL,
    end_date     DATE         NOT NULL,
    reason       VARCHAR(255),
    status       VARCHAR(10)  NOT NULL DEFAULT 'PENDING'
                 CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    approved_by  INT,
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (end_date >= start_date),
    FOREIGN KEY (employee_id) REFERENCES employees(id),
    FOREIGN KEY (approved_by) REFERENCES employees(id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
