-- =====================================================================
--  Web bán hàng cho khách (storefront/). Chạy sau 01 và 02.
--  Chỉ thêm mới, không sửa bảng cũ và chạy lại nhiều lần được,
--  nên dùng được cho cả database đang có dữ liệu.
-- =====================================================================

-- Đơn online là một dòng trong orders; bảng này giữ thêm thông tin giao hàng.
CREATE TABLE IF NOT EXISTS online_orders (
    order_id        INTEGER      PRIMARY KEY REFERENCES orders(id) ON DELETE CASCADE,
    tracking_token  VARCHAR(64)  NOT NULL UNIQUE,                 -- khách xem đơn bằng link chứa mã này
    recipient_name  VARCHAR(100) NOT NULL,
    phone           VARCHAR(15)  NOT NULL,
    address         VARCHAR(255) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_online_orders_phone ON online_orders(phone);

-- orders.employee_id bắt buộc có nhân viên: đơn online đứng tên tài khoản hệ thống này.
-- INACTIVE và mật khẩu không hợp lệ nên không đăng nhập được.
INSERT INTO employees (full_name, username, password_hash, role, status)
VALUES ('Đơn online', 'online-shop', '!', 'ASSISTANT', 'INACTIVE')
ON CONFLICT (username) DO NOTHING;
