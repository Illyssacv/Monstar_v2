-- =====================================================================
--  Tài khoản khách trên web: đăng nhập bằng mã gửi qua email, không có mật khẩu.
--  Tách khỏi bảng customers: số điện thoại khách tự khai chưa được xác minh, nên không nối vào điểm và lịch sử mua ở quầy.
-- =====================================================================
CREATE TABLE shop_accounts (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email          VARCHAR(100) NOT NULL UNIQUE CHECK (email = lower(email)),
    full_name      VARCHAR(100),
    phone          VARCHAR(15),
    address        VARCHAR(255),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_login_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE shop_sessions (
    token_hash  CHAR(64)     PRIMARY KEY,              -- SHA-256, lộ database cũng không đăng nhập được
    account_id  BIGINT       NOT NULL REFERENCES shop_accounts(id) ON DELETE CASCADE,
    expires_at  TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_shop_sessions_account ON shop_sessions(account_id);
CREATE INDEX idx_shop_sessions_expires ON shop_sessions(expires_at);

-- Xóa tài khoản thì đơn vẫn còn, chỉ không gắn với ai nữa
ALTER TABLE online_orders ADD COLUMN account_id BIGINT REFERENCES shop_accounts(id) ON DELETE SET NULL;
CREATE INDEX idx_online_orders_account ON online_orders(account_id) WHERE account_id IS NOT NULL;
