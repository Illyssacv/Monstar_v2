-- =====================================================================
--  Dữ liệu mẫu đầy đủ để trình diễn: thêm hàng, khách, thú cưng, 60 ngày bán hàng, đơn online, đánh giá và lịch hẹn.
--  Chạy sau demo-data.sql, chỉ khi cửa hàng chưa bán thật (xem InitialData). Ảnh sản phẩm nằm trong demo-images, tên file là barcode.
--  Người, số điện thoại và địa chỉ đều bịa ra; email dùng example.com để không gửi nhầm cho người thật.
-- =====================================================================

UPDATE customers SET email = replace(email, '@gmail.com', '@example.com') WHERE email IN ('mai.tran@gmail.com', 'ngocanh@gmail.com');

-- ---------- Sản phẩm ----------
UPDATE products p SET description = d.description
FROM (VALUES
    ('8935000000011', 'Hạt khô cho chó trưởng thành giống nhỏ, dưới 10 kg. Hạt nhỏ vừa miệng, giúp giữ cân và giảm mảng bám răng. Bảo quản nơi khô ráo, đóng kín túi sau khi mở.'),
    ('8935000000028', 'Pate mềm vị bò, trộn cùng hạt khô hoặc cho ăn riêng. Mở hộp rồi thì cất tủ lạnh và dùng trong 2 ngày.'),
    ('8935000000035', 'Hạt khô vị cá ngừ cho mèo từ 1 tuổi, có taurine tốt cho mắt và tim.'),
    ('8935000000042', 'Súp thưởng dạng thanh, 14 g mỗi thanh. Cho ăn trực tiếp hoặc trộn vào hạt, tối đa 2 thanh mỗi ngày.'),
    ('8935000000059', 'Vòng cổ da mềm, khóa kim loại, kèm thẻ tên. Size M cho cổ 30 tới 40 cm.'),
    ('8935000000066', 'Bóng cao su nảy tốt, tự phát sáng khi lăn, hợp chơi buổi tối. Không dùng cho chó hay cắn nát đồ.'),
    ('8935000000073', 'Cát làm từ bã đậu nành, vón nhanh, ít bụi. Hợp với mèo con và mèo nhạy mùi.'),
    ('8935000000080', 'Sữa tắm dịu nhẹ cho chó mèo, làm mềm lông và khử mùi. Tránh để dính vào mắt.')) AS d(barcode, description)
WHERE p.barcode = d.barcode AND p.description IS NULL;

INSERT INTO products (category_id, name, barcode, price, sale_price, sale_ends_on, stock_quantity, unit, description)
SELECT c.id, d.name, d.barcode, d.price, d.sale_price, CASE WHEN d.sale_price IS NOT NULL THEN CURRENT_DATE + 14 END, d.stock, d.unit, d.description
FROM (VALUES
    (1,  'Thức ăn cho chó', 'Hạt cho chó con vị gà 1.5kg',         '8935000000090', 165000, NULL::int, 36, 'túi',  'Hạt nhỏ dễ nhai cho chó từ 2 tới 12 tháng, nhiều đạm và canxi. Chia 3 tới 4 bữa mỗi ngày.'),
    (2,  'Thức ăn cho chó', 'Xương gặm sạch răng (7 cây)',         '8935000000106',  55000, NULL,      64, 'gói',  'Xương gặm giúp giảm cao răng và thơm miệng. Mỗi ngày 1 cây, để ý khi bé đang gặm.'),
    (3,  'Thức ăn cho chó', 'Bánh thưởng vị gan bò 200g',          '8935000000113',  48000, 39000,     52, 'gói',  'Bánh giòn hình bàn chân, dùng làm phần thưởng khi dạy bé.'),
    (4,  'Thức ăn cho mèo', 'Pate mèo cá ngừ và gà 80g',           '8935000000120',  18000, NULL,     140, 'hộp',  'Pate miếng mềm trong nước sốt, bổ sung nước cho mèo lười uống.'),
    (5,  'Thức ăn cho mèo', 'Hạt cho mèo con vị cá hồi 1kg',       '8935000000137', 128000, NULL,      28, 'túi',  'Hạt cho mèo từ 2 tới 12 tháng, có DHA. Chuyển từ thức ăn cũ sang dần trong 7 ngày.'),
    (6,  'Thức ăn cho mèo', 'Cỏ mèo sấy khô 20g',                  '8935000000144',  35000, NULL,      45, 'hũ',   'Rắc lên đồ chơi hoặc trụ cào để mèo chơi vui hơn. Dùng 1 tới 2 lần mỗi tuần.'),
    (7,  'Phụ kiện',        'Dây dắt dù phản quang 1.5m',          '8935000000151',  95000, NULL,      22, 'cái',  'Dây dù chắc, có chỉ phản quang, tay cầm bọc đệm. Chịu được chó tới 30 kg.'),
    (8,  'Phụ kiện',        'Bát ăn inox chống trượt',             '8935000000168',  65000, NULL,      34, 'cái',  'Bát inox dày, đế cao su không trượt, rửa được bằng máy.'),
    (9,  'Phụ kiện',        'Cần câu mèo lông vũ',                 '8935000000175',  42000, NULL,      38, 'cái',  'Cần gỗ 45 cm gắn lông vũ và chuông nhỏ. Cất đi sau khi chơi để mèo không nuốt lông.'),
    (10, 'Phụ kiện',        'Bóng dây thừng gặm răng',             '8935000000182',  38000, NULL,       6, 'cái',  'Dây thừng cotton xuyên bóng gai, vừa kéo co vừa làm sạch răng.'),
    (11, 'Phụ kiện',        'Trụ cào móng cho mèo 45cm',           '8935000000199', 245000, 199000,     9, 'cái',  'Trụ quấn dây sisal, đế phủ lông, có bóng treo. Đặt gần chỗ mèo ngủ để bé quen nhanh.'),
    (12, 'Phụ kiện',        'Nệm tròn êm size M',                  '8935000000205', 285000, NULL,      14, 'cái',  'Nệm lông dài đường kính 60 cm, giặt máy được. Hợp với bé dưới 8 kg.'),
    (13, 'Phụ kiện',        'Balo vận chuyển thú cưng',            '8935000000212', 450000, NULL,       8, 'cái',  'Balo có cửa lưới thoáng khí, dây khóa an toàn bên trong. Chở bé tới 6 kg.'),
    (14, 'Phụ kiện',        'Máy uống nước tự động 2L',            '8935000000229', 390000, 345000,     7, 'cái',  'Nước chảy liên tục qua lõi lọc, chạy êm, có đèn báo thay nước.'),
    (15, 'Vệ sinh',         'Cát bentonite hương cà phê 8L',       '8935000000236',  89000, NULL,      42, 'túi',  'Cát vón cứng, khử mùi bằng hương cà phê. Đổ dày 5 tới 7 cm.'),
    (16, 'Vệ sinh',         'Khay vệ sinh thành cao kèm xẻng',     '8935000000243', 175000, NULL,      11, 'cái',  'Thành cao 20 cm chống văng cát, viền tháo rời để rửa. Kèm xẻng xúc.'),
    (17, 'Vệ sinh',         'Xịt khử mùi hương trà xanh 300ml',    '8935000000250',  75000, NULL,      26, 'chai', 'Xịt lên chuồng, nệm hoặc khay vệ sinh. Không xịt thẳng vào mặt bé.'),
    (18, 'Vệ sinh',         'Lược chải lông rụng',                 '8935000000267',  68000, NULL,       5, 'cái',  'Răng lược bo tròn, gỡ lông rụng và lông rối. Chải 2 tới 3 lần mỗi tuần.'),
    (19, 'Vệ sinh',         'Tấm lót vệ sinh 60x45 (20 miếng)',    '8935000000274', 120000, NULL,      30, 'gói',  'Tấm lót siêu thấm, chống tràn, dùng khi tập cho bé đi đúng chỗ.'),
    (20, 'Vệ sinh',         'Khăn tắm siêu thấm',                  '8935000000281',  59000, NULL,       0, 'cái',  'Khăn sợi mềm thấm nhanh, lau khô bé sau khi tắm. Giặt được nhiều lần.')
) AS d(no, category, name, barcode, price, sale_price, stock, unit, description)
JOIN categories c ON c.name = d.category ORDER BY d.no;

INSERT INTO suppliers (name, phone, address) VALUES
('Kho Thức Ăn Bốn Chân', '0900000201', 'Thanh Trì, Hà Nội'),
('Xưởng Phụ Kiện Mèo Mun', '0900000202', 'Gia Lâm, Hà Nội');

-- ---------- Khách và thú cưng ----------
INSERT INTO customers (full_name, phone, email, address, created_at)
SELECT d.name, '09000001' || lpad(d.no::text, 2, '0'), d.email, d.address, now() - d.days * interval '1 day'
FROM (VALUES
    (1,  'Đỗ Minh Châu',     'minhchau@example.com', 'Tây Hồ, Hà Nội', 300),
    (2,  'Vũ Quốc Bảo',      NULL,                   'Ba Đình, Hà Nội', 260),
    (3,  'Nguyễn Thu Hà',    'thuha@example.com',    'Long Biên, Hà Nội', 210),
    (4,  'Bùi Gia Huy',      NULL,                   'Đống Đa, Hà Nội', 180),
    (5,  'Hoàng Lan Phương', 'lanphuong@example.com','Nam Từ Liêm, Hà Nội', 150),
    (6,  'Trịnh Đức Anh',    NULL,                   'Hoàng Mai, Hà Nội', 120),
    (7,  'Phan Khánh Linh',  'khanhlinh@example.com','Hai Bà Trưng, Hà Nội', 90),
    (8,  'Đặng Tuấn Kiệt',   NULL,                   'Hà Đông, Hà Nội', 70),
    (9,  'Lý Bảo Ngọc',      NULL,                   'Cầu Giấy, Hà Nội', 45),
    (10, 'Mai Hải Yến',      'haiyen@example.com',   'Thanh Xuân, Hà Nội', 30)) AS d(no, name, email, address, days)
ORDER BY d.no ON CONFLICT (phone) DO NOTHING;

INSERT INTO pets (customer_id, name, species, breed, sex, birth_date, weight_kg, neutered, allergies, staff_note)
SELECT cu.id, d.name, d.species, d.breed, d.sex, CURRENT_DATE - d.days, d.weight, d.neutered, d.allergies, d.note
FROM (VALUES
    (1,  '0900000101', 'Bơ',    'DOG', 'Golden Retriever', 'MALE',   1100, 28.5, TRUE,  NULL,            'Thích nước, hợp tác khi tắm'),
    (2,  '0900000101', 'Sữa',   'CAT', 'Anh lông ngắn',    'FEMALE',  800,  4.6, TRUE,  NULL,            NULL),
    (3,  '0900000102', 'Cà Phê','DOG', 'Dachshund',        'MALE',   1500,  7.8, FALSE, 'Thịt gà',       NULL),
    (4,  '0900000103', 'Bánh',  'DOG', 'Pomeranian',       'FEMALE',  500,  2.9, NULL,  NULL,            'Sợ máy sấy, sấy gió nhẹ'),
    (5,  '0900000104', 'Mướp',  'CAT', 'Mèo ta',           'MALE',   1900,  5.2, TRUE,  NULL,            NULL),
    (6,  '0900000105', 'Kem',   'DOG', 'Samoyed',          'FEMALE',  950, 21.0, TRUE,  NULL,            'Lông dày, cần thêm 30 phút'),
    (7,  '0900000107', 'Xoài',  'CAT', 'Munchkin',         'FEMALE',  420,  3.1, FALSE, 'Cá ngừ',        NULL),
    (8,  '0900000108', 'Đậu',   'DOG', 'Shiba Inu',        'MALE',   1300, 10.4, TRUE,  NULL,            'Không thích bị chạm chân'),
    (9,  '0900000110', 'Nếp',   'DOG', 'Poodle',           'FEMALE',  380,  3.6, NULL,  NULL,            NULL)) AS d(no, phone, name, species, breed, sex, days, weight, neutered, allergies, note)
JOIN customers cu ON cu.phone = d.phone ORDER BY d.no;

INSERT INTO pet_vaccinations (pet_id, name, given_on, next_on, employee_id)
SELECT p.id, d.vaccine, CURRENT_DATE - d.ago, CURRENT_DATE - d.ago + 365, e.id
FROM (VALUES ('0900000101', 'Bơ', 'Dại', 300), ('0900000101', 'Bơ', '7 bệnh', 120), ('0900000101', 'Sữa', '4 bệnh', 356), ('0900000102', 'Cà Phê', 'Dại', 340),
             ('0900000103', 'Bánh', '5 bệnh', 60), ('0900000104', 'Mướp', 'Dại', 372), ('0900000105', 'Kem', '7 bệnh', 200), ('0900000108', 'Đậu', 'Dại', 30)) AS d(phone, pet, vaccine, ago)
JOIN customers cu ON cu.phone = d.phone JOIN pets p ON p.customer_id = cu.id AND p.name = d.pet
CROSS JOIN employees e WHERE e.username = 'cashier01';

UPDATE pets p SET food_product_id = pr.id, food_days = 30
FROM products pr, customers cu WHERE cu.id = p.customer_id AND cu.phone IN ('0900000102', '0900000104') AND pr.barcode = CASE p.species WHEN 'CAT' THEN '8935000000035' ELSE '8935000000011' END;

-- ---------- Bán hàng, dịch vụ và đơn online trong 60 ngày ----------
DO $$
DECLARE
    manager  INTEGER := (SELECT id FROM employees WHERE username = 'manager01');
    cashier  INTEGER := (SELECT id FROM employees WHERE username = 'cashier01');
    groomer  INTEGER := (SELECT id FROM employees WHERE username = 'assistant01');
    web      INTEGER := (SELECT id FROM employees WHERE username = 'online-shop');
    seller   INTEGER;
    buyer    RECORD;
    visit    RECORD;
    sold_at  TIMESTAMPTZ;
    paid_at  TIMESTAMPTZ;
    goods    NUMERIC;
    oid      INTEGER;
    aid      BIGINT;
    no       INTEGER := 0;
    state    TEXT;
    ids      INTEGER[];
    prices   NUMERIC[];
    counts   INTEGER[];
BEGIN
    PERFORM setseed(0.42);      -- lần nào nạp cũng ra cùng một bộ

    FOR back IN REVERSE 60..0 LOOP
        FOR i IN 1..(3 + floor(random() * 4) + CASE WHEN extract(isodow FROM CURRENT_DATE - back) >= 6 THEN 3 ELSE 0 END)::int LOOP
            sold_at := (CURRENT_DATE - back) + time '08:00' + random() * interval '13 hours';
            CONTINUE WHEN sold_at > now() - interval '5 minutes';
            -- Món rẻ được mua thường xuyên hơn
            SELECT array_agg(x.id), array_agg(x.price), array_agg(x.n) INTO ids, prices, counts
            FROM (SELECT id, price, 1 + floor(random() * CASE WHEN price < 60000 THEN 3 ELSE 1.2 END)::int AS n
                  FROM products WHERE NOT deleted ORDER BY sqrt(price) * -ln(random()) LIMIT 1 + floor(random() * 3)::int) x;
            goods := (SELECT sum(p * n) FROM unnest(prices, counts) AS u(p, n));
            seller := CASE WHEN random() < 0.85 THEN cashier ELSE manager END;
            no := no + 1;
            INSERT INTO orders (code, customer_id, employee_id, total_amount, final_amount, payment_method, created_at, updated_at)
            VALUES ('HD-MAU-' || lpad(no::text, 4, '0'),
                    CASE WHEN random() < 0.55 THEN (SELECT id FROM customers WHERE NOT deleted AND created_at <= sold_at ORDER BY random() LIMIT 1) END,
                    seller, goods, goods, (ARRAY['CASH', 'CASH', 'QR', 'QR', 'CARD'])[1 + floor(random() * 5)::int], sold_at, sold_at)
            RETURNING id INTO oid;
            INSERT INTO order_details (order_id, product_id, quantity, unit_price, subtotal)
            SELECT oid, u.id, u.n, u.p, u.p * u.n FROM unnest(ids, prices, counts) AS u(id, p, n);
        END LOOP;
    END LOOP;

    -- Lịch tắm, cắt tỉa đã làm và đã tính tiền
    FOR visit IN
        SELECT p.id AS pet_id, p.name AS pet, p.customer_id, s.id AS service_id, s.name AS service,
               CASE WHEN p.weight_kg < 5 THEN s.price_small WHEN p.weight_kg <= 15 THEN s.price_medium ELSE s.price_large END AS price,
               (CURRENT_DATE - d.back) + d.at AS starts_at, s.minutes, d.note
        FROM (VALUES (45, time '09:00', 1, 1, NULL), (41, time '14:00', 3, 2, 'Lông rối sau tai'), (36, time '10:00', 4, 1, NULL), (30, time '09:00', 6, 2, 'Rụng lông nhiều, nên chải mỗi tuần'),
                     (26, time '15:00', 8, 3, NULL), (21, time '09:30', 2, 1, NULL), (17, time '13:30', 9, 2, NULL), (12, time '09:00', 1, 2, 'Tai hơi đỏ, đã báo chủ'),
                     (8, time '14:00', 5, 3, NULL), (5, time '10:00', 4, 1, NULL), (3, time '09:00', 6, 1, NULL), (1, time '15:00', 7, 3, NULL)) AS d(back, at, pet_no, service_no, note)
        JOIN (SELECT x.*, row_number() OVER (ORDER BY x.id) AS n FROM pets x JOIN customers cu ON cu.id = x.customer_id AND cu.phone LIKE '09000001__') p ON p.n = d.pet_no
        JOIN (SELECT x.*, row_number() OVER (ORDER BY x.id) AS n FROM services x WHERE x.kind = 'GROOM' AND NOT x.deleted) s ON s.n = d.service_no
        ORDER BY d.back DESC
    LOOP
        paid_at := visit.starts_at + (visit.minutes + 10) * interval '1 minute';
        no := no + 1;
        INSERT INTO orders (code, customer_id, employee_id, total_amount, final_amount, payment_method, created_at, updated_at)
        VALUES ('HD-MAU-' || lpad(no::text, 4, '0'), visit.customer_id, cashier, visit.price, visit.price, 'QR', paid_at, paid_at) RETURNING id INTO oid;
        INSERT INTO appointments (pet_id, employee_id, starts_at, ends_at, status, result_note, order_id, created_at, updated_at)
        VALUES (visit.pet_id, groomer, visit.starts_at, visit.starts_at + visit.minutes * interval '1 minute', 'DONE', visit.note, oid, visit.starts_at - interval '2 days', paid_at) RETURNING id INTO aid;
        INSERT INTO appointment_services (appointment_id, service_id, unit_price) VALUES (aid, visit.service_id, visit.price);
        INSERT INTO order_services (order_id, service_id, appointment_id, name, pet_name, quantity, unit_price, subtotal)
        VALUES (oid, visit.service_id, aid, visit.service, visit.pet, 1, visit.price, visit.price);
    END LOOP;

    -- Lịch sắp tới. Trùng giờ với lịch đang có thì bỏ qua
    FOR visit IN
        SELECT p.id AS pet_id, s.id AS service_id, s.kind, d.note,
               CASE WHEN p.weight_kg < 5 THEN s.price_small WHEN p.weight_kg <= 15 THEN s.price_medium ELSE s.price_large END AS price,
               CASE WHEN s.kind = 'HOTEL' THEN (SELECT id FROM hotel_rooms WHERE NOT deleted ORDER BY id LIMIT 1) END AS room_id, d.nights,
               (CURRENT_DATE + d.ahead) + d.at AS starts_at,
               CASE WHEN s.kind = 'HOTEL' THEN (CURRENT_DATE + d.ahead + d.nights) + time '12:00' ELSE (CURRENT_DATE + d.ahead) + d.at + s.minutes * interval '1 minute' END AS ends_at
        FROM (VALUES (1, time '09:00', 1, 2, 1, 'Cắt ngắn phần bụng'), (1, time '14:00', 2, 1, 1, NULL), (2, time '09:30', 4, 1, 1, 'Chủ xin sấy gió nhẹ'), (2, time '15:00', 8, 3, 1, NULL),
                     (4, time '10:00', 6, 2, 1, NULL), (6, time '09:00', 9, 1, 1, NULL), (1, time '14:00', 3, 4, 3, 'Ăn 2 bữa, không ăn thịt gà')) AS d(ahead, at, pet_no, service_no, nights, note)
        JOIN (SELECT x.*, row_number() OVER (ORDER BY x.id) AS n FROM pets x JOIN customers cu ON cu.id = x.customer_id AND cu.phone LIKE '09000001__') p ON p.n = d.pet_no
        JOIN (SELECT x.*, row_number() OVER (ORDER BY x.id) AS n FROM services x WHERE NOT x.deleted) s ON s.n = d.service_no
    LOOP
        INSERT INTO appointments (pet_id, employee_id, room_id, starts_at, ends_at, note)
        VALUES (visit.pet_id, CASE WHEN visit.kind = 'GROOM' THEN groomer END, visit.room_id, visit.starts_at, visit.ends_at, visit.note)
        ON CONFLICT DO NOTHING RETURNING id INTO aid;
        IF aid IS NOT NULL THEN
            INSERT INTO appointment_services (appointment_id, service_id, quantity, unit_price)
            VALUES (aid, visit.service_id, CASE WHEN visit.kind = 'HOTEL' THEN visit.nights ELSE 1 END, visit.price);
        END IF;
    END LOOP;

    -- Đơn online: phần lớn đã giao xong, vài đơn đang ở từng bước
    FOR buyer IN
        SELECT d.*, cu.id AS customer_id, cu.full_name, cu.phone, cu.address, now() - d.hours * interval '1 hour' AS placed_at
        FROM (VALUES (1, 1340, 'PAID'), (2, 1210, 'PAID'), (3, 1090, 'PAID'), (4, 980, 'PAID'), (5, 860, 'PAID'), (6, 770, 'CANCELLED'), (7, 690, 'PAID'), (8, 600, 'PAID'),
                     (9, 520, 'PAID'), (1, 430, 'PAID'), (3, 350, 'PAID'), (5, 270, 'PAID'), (7, 190, 'PAID'), (10, 130, 'PAID'),
                     (2, 44, 'SHIPPING'), (4, 30, 'SHIPPING'), (6, 20, 'CONFIRMED'), (8, 9, 'CONFIRMED'), (10, 3, 'PENDING'), (9, 1, 'PENDING')) AS d(customer_no, hours, state)
        JOIN customers cu ON cu.phone = '09000001' || lpad(d.customer_no::text, 2, '0') ORDER BY d.hours DESC
    LOOP
        SELECT array_agg(x.id), array_agg(x.price), array_agg(x.n) INTO ids, prices, counts
        FROM (SELECT id, price, 1 + floor(random() * CASE WHEN price < 60000 THEN 3 ELSE 1 END)::int AS n
              FROM products WHERE NOT deleted ORDER BY sqrt(price) * -ln(random()) LIMIT 2 + floor(random() * 2)::int) x;
        goods := (SELECT sum(p * n) FROM unnest(prices, counts) AS u(p, n));
        paid_at := buyer.placed_at + CASE buyer.state WHEN 'PAID' THEN interval '50 hours' WHEN 'SHIPPING' THEN interval '20 hours' WHEN 'PENDING' THEN interval '0' ELSE interval '40 minutes' END;
        no := no + 1;
        INSERT INTO orders (code, customer_id, employee_id, total_amount, final_amount, payment_method, status, created_at, updated_at)
        VALUES ('HD-MAU-' || lpad(no::text, 4, '0'), buyer.customer_id, web, goods, goods + CASE WHEN goods < 500000 THEN 25000 ELSE 0 END,
                CASE WHEN random() < 0.6 THEN 'CASH' ELSE 'QR' END, buyer.state, buyer.placed_at, paid_at) RETURNING id INTO oid;
        INSERT INTO order_details (order_id, product_id, quantity, unit_price, subtotal)
        SELECT oid, u.id, u.n, u.p, u.p * u.n FROM unnest(ids, prices, counts) AS u(id, p, n);
        INSERT INTO online_orders (order_id, tracking_token, recipient_name, phone, address, carrier, packed_at, packed_by)
        VALUES (oid, replace(gen_random_uuid()::text, '-', ''), buyer.full_name, buyer.phone, buyer.address,
                CASE WHEN buyer.state IN ('SHIPPING', 'PAID') THEN 'Nhân viên cửa hàng' END,
                CASE WHEN buyer.state IN ('SHIPPING', 'PAID') OR buyer.hours = 20 THEN buyer.placed_at + interval '2 hours' END,
                CASE WHEN buyer.state IN ('SHIPPING', 'PAID') OR buyer.hours = 20 THEN groomer END);
        FOREACH state IN ARRAY CASE buyer.state WHEN 'PENDING' THEN ARRAY['PENDING'] WHEN 'CANCELLED' THEN ARRAY['PENDING', 'CANCELLED'] WHEN 'CONFIRMED' THEN ARRAY['PENDING', 'CONFIRMED']
                                               WHEN 'SHIPPING' THEN ARRAY['PENDING', 'CONFIRMED', 'SHIPPING'] ELSE ARRAY['PENDING', 'CONFIRMED', 'SHIPPING', 'PAID'] END LOOP
            INSERT INTO online_order_history (order_id, status, note, employee_id, created_at)
            VALUES (oid, state, CASE state WHEN 'CANCELLED' THEN 'Khách đặt nhầm, đặt lại sau' END, CASE WHEN state IN ('PENDING', 'CANCELLED') THEN web ELSE cashier END,
                    CASE state WHEN 'PENDING' THEN buyer.placed_at WHEN 'PAID' THEN paid_at WHEN 'SHIPPING' THEN buyer.placed_at + interval '20 hours' ELSE buyer.placed_at + interval '40 minutes' END);
        END LOOP;
    END LOOP;
END $$;

-- ---------- Kho: hàng đã bán lấy từ phiếu nhập cũ, hàng còn lại nằm ở phiếu mới ----------
INSERT INTO stock_receipts (supplier_id, employee_id, note, created_at)
SELECT s.id, e.id, d.note, now() - d.days * interval '1 day'
FROM (VALUES ('Kho Thức Ăn Bốn Chân', 'Nhập hàng quý trước', 62), ('Xưởng Phụ Kiện Mèo Mun', 'Nhập thêm hàng mới', 10)) AS d(supplier, note, days)
JOIN suppliers s ON s.name = d.supplier CROSS JOIN employees e WHERE e.username = 'manager01';

INSERT INTO stock_batches (product_id, receipt_id, code, unit_cost, quantity, remaining, expires_on, created_at)
SELECT x.product_id, r.id, 'LO-CU-' || x.product_id, round(p.price * 0.66, -3), x.sold, 0,
       CASE WHEN c.name LIKE 'Thức ăn%' THEN CURRENT_DATE + 90 END, r.created_at
FROM (SELECT d.product_id, sum(d.quantity) AS sold FROM order_details d JOIN orders o ON o.id = d.order_id
      WHERE o.code LIKE 'HD-MAU-%' AND o.status <> 'CANCELLED' GROUP BY d.product_id) x
JOIN products p ON p.id = x.product_id JOIN categories c ON c.id = p.category_id JOIN stock_receipts r ON r.note = 'Nhập hàng quý trước';

INSERT INTO stock_batches (product_id, receipt_id, code, unit_cost, quantity, remaining, expires_on, created_at)
SELECT p.id, r.id, 'LO-MOI-' || p.id, round(p.price * 0.68, -3), p.stock_quantity, p.stock_quantity,
       CASE WHEN p.barcode = '8935000000113' THEN CURRENT_DATE + 20 WHEN c.name LIKE 'Thức ăn%' THEN CURRENT_DATE + 200 + p.id END, r.created_at     -- bánh thưởng sắp hết hạn
FROM products p JOIN categories c ON c.id = p.category_id JOIN stock_receipts r ON r.note = 'Nhập thêm hàng mới'
WHERE p.stock_quantity > 0 AND NOT EXISTS (SELECT 1 FROM stock_batches b WHERE b.product_id = p.id AND b.remaining > 0);

INSERT INTO order_batches (order_id, product_id, batch_id, quantity, unit_cost)
SELECT d.order_id, d.product_id, b.id, d.quantity, b.unit_cost
FROM order_details d JOIN orders o ON o.id = d.order_id JOIN stock_batches b ON b.code = 'LO-CU-' || d.product_id
WHERE o.code LIKE 'HD-MAU-%' AND o.status <> 'CANCELLED';

INSERT INTO inventory_transactions (product_id, employee_id, type, quantity, note, created_at)
SELECT b.product_id, r.employee_id, 'IMPORT', b.quantity, 'Phiếu nhập #' || r.id, r.created_at
FROM stock_batches b JOIN stock_receipts r ON r.id = b.receipt_id WHERE b.code LIKE 'LO-CU-%' OR b.code LIKE 'LO-MOI-%';
INSERT INTO inventory_transactions (product_id, employee_id, type, quantity, note, created_at)
SELECT d.product_id, o.employee_id, 'SALE', -d.quantity, 'Hóa đơn #' || o.id, o.created_at
FROM order_details d JOIN orders o ON o.id = d.order_id WHERE o.code LIKE 'HD-MAU-%' AND o.status <> 'CANCELLED' ORDER BY o.created_at;

-- ---------- Điểm của khách: 1 điểm mỗi 10.000 đ tiền hàng ----------
UPDATE point_entries SET created_at = now() - interval '61 days' WHERE reason = 'Số dư ban đầu';
INSERT INTO point_entries (customer_id, order_id, change, balance, reason, created_at)
SELECT x.customer_id, x.id, x.points, cu.loyalty_points + sum(x.points) OVER (PARTITION BY x.customer_id ORDER BY x.updated_at, x.id), 'Mua hàng', x.updated_at
FROM (SELECT id, customer_id, updated_at, floor(total_amount / 10000)::int AS points FROM orders WHERE code LIKE 'HD-MAU-%' AND status = 'PAID' AND customer_id IS NOT NULL) x
JOIN customers cu ON cu.id = x.customer_id WHERE x.points > 0 ORDER BY x.updated_at, x.id;
UPDATE customers cu SET loyalty_points = cu.loyalty_points + x.points
FROM (SELECT e.customer_id, sum(e.change) AS points FROM point_entries e JOIN orders o ON o.id = e.order_id WHERE o.code LIKE 'HD-MAU-%' GROUP BY e.customer_id) x
WHERE x.customer_id = cu.id;

-- ---------- Đánh giá: mỗi món trong đơn online đã giao, trừ vài món khách không chấm ----------
INSERT INTO product_reviews (order_id, product_id, author_name, rating, comment, created_at)
SELECT x.order_id, x.product_id, x.author, CASE WHEN x.n % 7 = 0 THEN 3 WHEN x.n % 3 = 0 THEN 4 ELSE 5 END,
       CASE WHEN x.n % 7 = 0 THEN 'Dùng được, giao hơi chậm hơn dự kiến.'
            WHEN x.category LIKE 'Thức ăn%' THEN (ARRAY['Bé nhà mình ăn sạch bát, sẽ mua lại.', 'Hạn dùng còn xa, đóng gói kỹ.', 'Bé kén ăn mà vẫn chịu, ưng lắm.', NULL])[1 + x.n % 4]
            WHEN x.category = 'Phụ kiện' THEN (ARRAY['Chắc chắn, đúng như ảnh.', 'Bé thích lắm.', 'Hàng đẹp, đáng tiền.', NULL])[1 + x.n % 4]
            ELSE (ARRAY['Dùng tốt, đúng như mô tả.', 'Giao nhanh, đóng gói cẩn thận.', 'Đáng tiền, sẽ mua lại.', NULL])[1 + x.n % 4] END,
       x.updated_at + interval '1 day'
FROM (SELECT d.order_id, d.product_id, c.name AS category, o.updated_at, regexp_replace(oo.recipient_name, '^.* ', '') AS author, (row_number() OVER (ORDER BY d.id))::int AS n
      FROM order_details d JOIN orders o ON o.id = d.order_id JOIN online_orders oo ON oo.order_id = o.id
      JOIN products p ON p.id = d.product_id JOIN categories c ON c.id = p.category_id
      WHERE o.code LIKE 'HD-MAU-%' AND o.status = 'PAID') x
WHERE x.n % 6 <> 0 AND x.updated_at < now() - interval '1 day';

-- ---------- Lịch làm và chấm công ----------
INSERT INTO schedules (employee_id, shift_type_id, work_date)
SELECT e.id, s.id, day::date
FROM generate_series(CURRENT_DATE - 20, CURRENT_DATE + 7, interval '1 day') AS day
CROSS JOIN (VALUES ('cashier01', 'Ca sáng', 7), ('cashier01', 'Ca chiều', 7), ('assistant01', 'Ca sáng', 1), ('assistant01', 'Ca chiều', 1)) AS d(username, shift, day_off)
JOIN employees e ON e.username = d.username JOIN shift_types s ON s.name = d.shift
WHERE extract(isodow FROM day) <> d.day_off ON CONFLICT DO NOTHING;

INSERT INTO attendance (employee_id, work_date, check_in, check_out)
SELECT x.employee_id, x.work_date, x.work_date + time '07:30' + ((x.employee_id * 7 + extract(day FROM x.work_date)::int * 5) % 14 - 8) * interval '1 minute',
       x.work_date + time '17:30' + ((x.employee_id * 3 + extract(day FROM x.work_date)::int * 7) % 12) * interval '1 minute'
FROM (SELECT DISTINCT employee_id, work_date FROM schedules WHERE work_date BETWEEN CURRENT_DATE - 20 AND CURRENT_DATE - 1) x ON CONFLICT DO NOTHING;

INSERT INTO employee_leaves (employee_id, start_date, end_date, reason)
SELECT id, CURRENT_DATE + 9, CURRENT_DATE + 10, 'Về quê có việc gia đình' FROM employees WHERE username = 'assistant01';
