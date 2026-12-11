SET NAMES utf8mb4;
-- =====================================================================
--  Dữ liệu mẫu. Mật khẩu của cả 3 tài khoản: 123456 (Argon2id)
-- =====================================================================

INSERT INTO employees (full_name, username, password_hash, role, phone, email) VALUES
('Hoàng Trọng Nghĩa', 'manager01',   '$argon2id$v=19$m=65536,t=3,p=1$np6mvIeZz82GXo0XMbDYZA$KxMA9dbBs1VJ+MHB4cS8iujvUwrKo302D/UznCO/SWI', 'MANAGER',   '0901000001', 'manager01@monstaring.vn'),
('Dương Thanh Phúc', 'cashier01',   '$argon2id$v=19$m=65536,t=3,p=1$np6mvIeZz82GXo0XMbDYZA$KxMA9dbBs1VJ+MHB4cS8iujvUwrKo302D/UznCO/SWI', 'CASHIER',   '0901000002', 'cashier01@monstaring.vn'),
('Nguyễn Văn Lập',   'assistant01', '$argon2id$v=19$m=65536,t=3,p=1$np6mvIeZz82GXo0XMbDYZA$KxMA9dbBs1VJ+MHB4cS8iujvUwrKo302D/UznCO/SWI', 'ASSISTANT', '0901000003', 'assistant01@monstaring.vn');

INSERT INTO categories (name, description) VALUES
('Thức ăn cho chó', 'Hạt, pate, snack cho chó'),
('Thức ăn cho mèo', 'Hạt, pate, súp thưởng cho mèo'),
('Phụ kiện',        'Vòng cổ, dây dắt, đồ chơi'),
('Vệ sinh',         'Cát vệ sinh, sữa tắm, khử mùi');

INSERT INTO products (category_id, name, barcode, price, stock_quantity, unit) VALUES
(1, 'Hạt Royal Canin Mini Adult 2kg', '8935000000011', 420000, 25, 'túi'),
(1, 'Pate Pedigree vị bò 130g',       '8935000000028',  22000, 120, 'hộp'),
(2, 'Hạt Me-O Adult cá ngừ 1.2kg',    '8935000000035', 135000, 40, 'túi'),
(2, 'Súp thưởng Ciao Churu (4 thanh)', '8935000000042',  45000, 80, 'gói'),
(3, 'Vòng cổ da size M',              '8935000000059',  85000, 15, 'cái'),
(3, 'Bóng cao su phát sáng',          '8935000000066',  30000, 50, 'cái'),
(4, 'Cát đậu nành 6L',                '8935000000073', 110000, 30, 'túi'),
(4, 'Sữa tắm SOS 530ml',              '8935000000080',  95000, 20, 'chai');

INSERT INTO customers (full_name, phone, email, address, loyalty_points) VALUES
('Trần Thị Mai',   '0912345678', 'mai.tran@gmail.com', 'Hà Đông, Hà Nội', 120),
('Lê Văn Hùng',    '0987654321', NULL,                 'Cầu Giấy, Hà Nội', 40),
('Phạm Ngọc Anh',  '0934567890', 'ngocanh@gmail.com',  'Thanh Xuân, Hà Nội', 0);

INSERT INTO shift_types (name, start_time, end_time) VALUES
('Ca sáng', '07:30', '12:00'),
('Ca chiều', '13:00', '17:30'),
('Ca tối',  '17:30', '22:00');

INSERT INTO schedules (employee_id, shift_type_id, work_date) VALUES
(2, 1, CURRENT_DATE), (3, 2, CURRENT_DATE), (2, 2, CURRENT_DATE + INTERVAL 1 DAY);

-- Một hóa đơn mẫu
INSERT INTO orders (code, customer_id, employee_id, total_amount, discount, final_amount, payment_method)
VALUES ('HD-SAMPLE-0001', 1, 2, 487000, 0, 487000, 'CASH');
INSERT INTO order_details (order_id, product_id, quantity, unit_price, subtotal) VALUES
(1, 1, 1, 420000, 420000),
(1, 2, 1,  22000,  22000),
(1, 4, 1,  45000,  45000);

-- Mã thẻ chấm công mẫu: NV001 / NV002 / NV003 (lưu SHA-256, khớp HashUtil.sha256 bên Java)
UPDATE employees SET barcode_hash = SHA2(CONCAT('NV00', id), 256);
