-- =====================================================================
--  Dữ liệu mẫu để dùng thử, chỉ nạp vào database trống khi bật demo-data.
--  Mật khẩu của 3 tài khoản mẫu: xem tài liệu nội bộ (link ở README)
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
('Trần Thị Mai',   '0912345678', 'mai.tran@example.com', 'Hà Đông, Hà Nội', 120),
('Lê Văn Hùng',    '0987654321', NULL,                 'Cầu Giấy, Hà Nội', 40),
('Phạm Ngọc Anh',  '0934567890', 'ngocanh@example.com',  'Thanh Xuân, Hà Nội', 0);

UPDATE employees SET departments = '{SALES,ONLINE}' WHERE username = 'cashier01';
UPDATE employees SET departments = '{PACKING,STOCK,DELIVERY,GROOMING}' WHERE username = 'assistant01';

INSERT INTO schedules (employee_id, shift_type_id, work_date)
SELECT e.id, s.id, CURRENT_DATE + d.day
FROM (VALUES ('cashier01', 'Ca sáng', 0), ('assistant01', 'Ca chiều', 0), ('cashier01', 'Ca chiều', 1)) AS d(username, shift, day)
JOIN employees e ON e.username = d.username JOIN shift_types s ON s.name = d.shift;

-- Một hóa đơn mẫu
INSERT INTO orders (code, customer_id, employee_id, total_amount, discount, final_amount, payment_method)
SELECT 'HD-SAMPLE-0001', cu.id, e.id, 487000, 0, 487000, 'CASH'
FROM customers cu, employees e WHERE cu.phone = '0912345678' AND e.username = 'cashier01';
INSERT INTO order_details (order_id, product_id, quantity, unit_price, subtotal)
SELECT o.id, p.id, 1, p.price, p.price FROM orders o, products p
WHERE o.code = 'HD-SAMPLE-0001' AND p.barcode IN ('8935000000011', '8935000000028', '8935000000042');

INSERT INTO point_entries (customer_id, change, balance, reason)
SELECT id, loyalty_points, loyalty_points, 'Số dư ban đầu' FROM customers WHERE loyalty_points > 0;

INSERT INTO vouchers (code, name, kind, value, max_discount, min_order, ends_on, max_uses, max_uses_per_customer) VALUES
('CHAOMON', 'Giảm 10% cho khách mới', 'PERCENT', 10, 50000, 100000, CURRENT_DATE + 30, NULL, 1),
('GIAM20K', 'Giảm 20.000 đ cho đơn từ 200.000 đ', 'AMOUNT', 20000, NULL, 200000, NULL, 100, NULL);

-- Hàng mẫu nhập một phiếu, giá nhập khoảng 70% giá bán, đồ ăn có hạn sử dụng
INSERT INTO suppliers (name, phone, address) VALUES ('Công ty Thú Cưng Việt', '0241234567', 'Hoàng Mai, Hà Nội');
INSERT INTO stock_receipts (supplier_id, employee_id, note)
SELECT s.id, e.id, 'Nhập hàng đầu kỳ' FROM suppliers s, employees e WHERE e.username = 'manager01';
INSERT INTO stock_batches (product_id, receipt_id, unit_cost, quantity, remaining, expires_on)
SELECT p.id, r.id, round(p.price * 0.7, -3), p.stock_quantity, p.stock_quantity,
       CASE WHEN p.category_id IN (1, 2) THEN CURRENT_DATE + 150 + p.id * 10 END
FROM products p, stock_receipts r;
INSERT INTO order_batches (order_id, product_id, batch_id, quantity, unit_cost)
SELECT d.order_id, d.product_id, b.id, d.quantity, b.unit_cost FROM order_details d JOIN stock_batches b ON b.product_id = d.product_id;

-- Dịch vụ thú cưng: giá theo cân nặng dưới 5 kg, 5 tới 15 kg, trên 15 kg
INSERT INTO services (name, kind, minutes, price_small, price_medium, price_large) VALUES
('Tắm và sấy',            'GROOM',  60, 180000, 250000, 350000),
('Tắm, sấy và cắt tỉa',   'GROOM', 120, 430000, 550000, 700000),
('Vệ sinh tai, cắt móng', 'GROOM',  30,  80000,  80000, 100000),
('Khách sạn thú cưng',    'HOTEL', NULL, 200000, 250000, 350000);
INSERT INTO hotel_rooms (name) VALUES ('Phòng 1'), ('Phòng 2'), ('Phòng 3');

INSERT INTO pets (customer_id, name, species, breed, sex, birth_date, weight_kg, neutered, allergies, staff_note)
SELECT cu.id, d.name, d.species, d.breed, d.sex, CURRENT_DATE - d.days, d.weight, d.neutered, d.allergies, d.note
FROM (VALUES (1, '0912345678', 'Mochi', 'DOG', 'Poodle', 'MALE', 1200, 4.2, TRUE, 'Sữa tắm yến mạch', 'Hiền, sợ cắt móng'),
             (2, '0912345678', 'Miu', 'CAT', 'Mèo ta', 'FEMALE', 700, 3.8, NULL, NULL, NULL),
             (3, '0987654321', 'Lu', 'DOG', 'Corgi', 'MALE', 900, 11.0, FALSE, NULL, NULL)) AS d(no, phone, name, species, breed, sex, days, weight, neutered, allergies, note)
JOIN customers cu ON cu.phone = d.phone ORDER BY d.no;
INSERT INTO pet_vaccinations (pet_id, name, given_on, next_on, employee_id)
SELECT p.id, d.vaccine, CURRENT_DATE - d.ago, CURRENT_DATE + d.next, e.id
FROM (VALUES ('Mochi', 'Dại', 352, 13), ('Mochi', '5 bệnh', 190, 175), ('Lu', 'Dại', 100, 265)) AS d(pet, vaccine, ago, next)
JOIN pets p ON p.name = d.pet CROSS JOIN employees e WHERE e.username = 'cashier01';
