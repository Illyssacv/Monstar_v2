# Database

PostgreSQL, 25 bảng. Bảng được tạo và nâng cấp bằng các file trong `backend/src/main/resources/db/migration/`, Flyway tự chạy khi backend khởi động. File SQL là nguồn đúng nhất; tài liệu này để xem nhanh quan hệ giữa các bảng.

Trong sơ đồ: `PK` khóa chính, `FK` khóa ngoại, `UK` không trùng. Bảng không có cột là bảng của nhóm khác.

## Quy tắc database tự giữ

- Tồn kho không âm, và `products.stock_quantity` luôn bằng tổng `stock_batches.remaining`. Trigger `check_stock_batches` kiểm tra lúc commit, nên muốn sửa tồn kho bằng SQL thì phải sửa cả hai trong một transaction.
- Điểm của khách không âm. Tổng mã khuyến mãi và điểm không vượt `orders.discount`.
- Giá giảm phải thấp hơn giá bán. Mã khuyến mãi đang dùng không trùng nhau.
- Mỗi nhân viên chỉ có một ca thu ngân đang mở.
- Cột `deleted` là xóa mềm: dữ liệu ẩn khỏi màn hình nhưng vẫn còn cho hóa đơn cũ.

## Bán hàng và đơn online

| Bảng | Nội dung |
|---|---|
| `orders` | Hóa đơn ở quầy và đơn online. `discount` là tổng mọi khoản giảm, gồm `voucher_discount` và `points_discount` |
| `order_details` | Các món của hóa đơn, giá tại lúc bán |
| `order_returns` | Mỗi lần khách trả hàng và số tiền đã hoàn. Hóa đơn gốc giữ nguyên |
| `order_return_items` | Món và số lượng của mỗi lần trả |
| `product_images` | Ảnh sản phẩm đã tải lên (JPEG, đã thu nhỏ). `position` nhỏ nhất là ảnh chính |
| `order_services` | Dịch vụ thú cưng trong hóa đơn, tên và giá lúc bán. `orders.total_amount` gồm cả phần này |
| `services` | Bảng giá dịch vụ theo ba mức cân nặng. `GROOM` làm theo giờ, `HOTEL` tính theo đêm |
| `hotel_rooms` | Phòng khách sạn thú cưng |
| `pets` | Hồ sơ thú cưng, gắn với khách ở quầy (`customer_id`), tài khoản web đã tạo (`account_id`), hoặc cả hai |
| `pet_vaccinations` | Sổ tiêm. `reminded_at` là lúc đã gửi email nhắc |
| `appointments` | Lịch hẹn, có đúng một trong `employee_id` hoặc `room_id`. Ràng buộc `EXCLUDE` không cho hai lịch chưa xong của cùng người hoặc cùng phòng chồng giờ |
| `appointment_services` | Dịch vụ của lịch hẹn, giá đã báo khách |
| `product_reviews` | Đánh giá từ đơn online đã giao, mỗi món trong đơn một dòng |
| `shop_accounts` | Tài khoản khách trên web, theo email. Không nối với `customers` vì số điện thoại chưa xác minh |
| `shop_sessions` | Phiên đăng nhập của khách, chỉ lưu SHA-256 của token |
| `online_orders` | Người nhận, hãng giao và mã theo dõi của đơn đặt trên web. `packed_at`, `packed_by` là ai gói xong lúc nào |
| `online_order_history` | Giờ đơn vào từng trạng thái, ai đổi, lý do hủy |
| `online_order_updates` | Các mốc giao hàng khách xem được |
| `cash_shifts` | Ca thu ngân. Mỗi nhân viên chỉ có một ca đang mở |
| `cash_entries` | Tiền mặt vào, ra ngăn tiền theo từng hóa đơn |

```mermaid
erDiagram
    employees ||--o{ orders : "employee_id"
    customers |o--o{ orders : "customer_id"
    vouchers |o--o{ orders : "voucher_id"
    products ||--o{ order_details : "product_id"
    orders ||--o{ order_details : "order_id"
    orders ||--o| online_orders : "order_id"
    employees |o--o{ online_orders : "packed_by"
    shop_accounts |o--o{ online_orders : "account_id"
    shop_accounts ||--o{ shop_sessions : "account_id"
    shop_accounts |o--o{ pets : "account_id"
    shop_accounts |o--o{ appointments : "account_id"
    customers |o--o{ pets : "customer_id"
    products |o--o{ pets : "food_product_id"
    pets ||--o{ pet_vaccinations : "pet_id"
    pets ||--o{ appointments : "pet_id"
    employees |o--o{ appointments : "employee_id"
    hotel_rooms |o--o{ appointments : "room_id"
    orders |o--o{ appointments : "order_id"
    appointments ||--o{ appointment_services : "appointment_id"
    services ||--o{ appointment_services : "service_id"
    orders ||--o{ order_services : "order_id"
    services ||--o{ order_services : "service_id"
    products ||--o{ product_images : "product_id"
    products ||--o{ product_reviews : "product_id"
    online_orders ||--o{ product_reviews : "order_id"
    employees ||--o{ online_order_history : "employee_id"
    online_orders ||--o{ online_order_history : "order_id"
    employees ||--o{ online_order_updates : "employee_id"
    online_orders ||--o{ online_order_updates : "order_id"
    employees ||--o{ order_returns : "employee_id"
    orders ||--o{ order_returns : "order_id"
    products ||--o{ order_return_items : "product_id"
    order_returns ||--o{ order_return_items : "return_id"
    employees |o--o{ cash_shifts : "closed_by"
    employees ||--o{ cash_shifts : "employee_id"
    employees ||--o{ cash_entries : "employee_id"
    orders ||--o{ cash_entries : "order_id"
    cash_shifts |o--o{ cash_entries : "shift_id"
    orders {
        integer id PK
        varchar(30) code UK
        integer customer_id FK
        integer employee_id FK
        numeric(15) total_amount
        numeric(15) discount
        numeric(15) final_amount
        varchar(10) payment_method
        varchar(10) status
        varchar(255) note
        boolean deleted
        timestamptz created_at
        timestamptz updated_at
        integer voucher_id FK
        numeric(15) voucher_discount
        integer points_used
        numeric(15) points_discount
        numeric(4_2) point_rate
    }
    order_details {
        integer id PK
        integer order_id FK
        integer product_id FK
        integer quantity
        numeric(15) unit_price
        numeric(15) subtotal
    }
    order_returns {
        integer id PK
        integer order_id FK
        integer employee_id FK
        numeric(15) refund_amount
        varchar(10) refund_method
        varchar(200) reason
        timestamptz created_at
    }
    order_return_items {
        integer return_id PK,FK
        integer product_id PK,FK
        integer quantity
    }
    online_orders {
        integer order_id PK,FK
        varchar(64) tracking_token UK
        varchar(100) recipient_name
        varchar(15) phone
        varchar(255) address
        varchar(100) carrier
        varchar(15) carrier_phone
        varchar(50) tracking_code
        varchar(500) tracking_url
        varchar(200) attention
        timestamptz packed_at
        integer packed_by FK
        bigint account_id FK
    }
    product_images {
        bigint id PK
        integer product_id FK
        integer position
        bytea data
        timestamptz created_at
    }
    product_reviews {
        bigint id PK
        integer order_id FK
        integer product_id FK
        varchar(30) author_name
        smallint rating
        varchar(500) comment
        boolean hidden
        timestamptz created_at
    }
    shop_accounts {
        bigint id PK
        varchar(100) email UK
        varchar(100) full_name
        varchar(15) phone
        varchar(255) address
        timestamptz created_at
        timestamptz last_login_at
    }
    pets {
        bigint id PK
        integer customer_id FK
        bigint account_id FK
        varchar(50) name
        varchar(10) species
        varchar(50) breed
        numeric weight_kg
        varchar(200) allergies
        varchar(200) staff_note
        boolean remind_vaccine
        integer food_product_id FK
        integer food_days
        boolean remind_food
        boolean deleted
    }
    pet_vaccinations {
        bigint id PK
        bigint pet_id FK
        varchar(100) name
        date given_on
        date next_on
        integer employee_id FK
        timestamptz reminded_at
        boolean deleted
    }
    services {
        integer id PK
        varchar(100) name
        varchar(10) kind
        integer minutes
        numeric price_small
        numeric price_medium
        numeric price_large
        boolean online
        boolean deleted
    }
    hotel_rooms {
        integer id PK
        varchar(50) name
        boolean deleted
    }
    appointments {
        bigint id PK
        bigint pet_id FK
        bigint account_id FK
        integer employee_id FK
        integer room_id FK
        timestamptz starts_at
        timestamptz ends_at
        varchar(10) status
        varchar(255) note
        varchar(255) result_note
        varchar(200) cancel_reason
        integer order_id FK
        varchar(64) request_id UK
    }
    appointment_services {
        bigint appointment_id PK
        integer service_id PK
        integer quantity
        numeric unit_price
    }
    order_services {
        bigint id PK
        integer order_id FK
        integer service_id FK
        bigint appointment_id FK
        varchar(150) name
        varchar(50) pet_name
        integer quantity
        numeric unit_price
        numeric subtotal
    }
    shop_sessions {
        character(64) token_hash PK
        bigint account_id FK
        timestamptz expires_at
    }
    online_order_history {
        integer order_id PK,FK
        varchar(10) status PK
        varchar(255) note
        integer employee_id FK
        timestamptz created_at
    }
    online_order_updates {
        integer id PK
        integer order_id FK
        varchar(200) message
        integer employee_id FK
        timestamptz created_at
        varchar(100) source_key
    }
    cash_shifts {
        integer id PK
        integer employee_id FK
        timestamptz opened_at
        numeric(15) opening_cash
        timestamptz closed_at
        integer closed_by FK
        numeric(15) counted_cash
        varchar(200) note
    }
    cash_entries {
        integer id PK
        integer shift_id FK
        integer employee_id FK
        integer order_id FK
        numeric(15) amount
        timestamptz created_at
    }
```

## Sản phẩm và kho

| Bảng | Nội dung |
|---|---|
| `categories` | Danh mục |
| `products` | Sản phẩm, giá bán, giá giảm, tồn kho, mức báo sắp hết |
| `suppliers` | Nhà cung cấp |
| `stock_receipts` | Phiếu nhập hàng, các dòng nằm ở `stock_batches` |
| `stock_batches` | Lô hàng: giá nhập, hạn dùng, số còn lại |
| `order_batches` | Hóa đơn lấy hàng từ lô nào, giá nhập chép lại lúc bán |
| `inventory_transactions` | Lịch sử mọi lần tồn kho thay đổi |

```mermaid
erDiagram
    categories ||--o{ products : "category_id"
    employees ||--o{ inventory_transactions : "employee_id"
    products ||--o{ inventory_transactions : "product_id"
    employees ||--o{ stock_receipts : "employee_id"
    suppliers |o--o{ stock_receipts : "supplier_id"
    products ||--o{ stock_batches : "product_id"
    stock_receipts |o--o{ stock_batches : "receipt_id"
    products ||--o{ order_batches : "product_id"
    orders ||--o{ order_batches : "order_id"
    stock_batches ||--o{ order_batches : "batch_id"
    categories {
        integer id PK
        varchar(100) name UK
        text description
        boolean deleted
        timestamptz created_at
        timestamptz updated_at
    }
    products {
        integer id PK
        integer category_id FK
        varchar(150) name
        varchar(50) barcode UK
        numeric(15) price
        integer stock_quantity
        varchar(20) unit
        text description
        varchar(255) image_url
        integer version
        boolean deleted
        timestamptz created_at
        timestamptz updated_at
        numeric(15) sale_price
        date sale_ends_on
        integer low_stock_at
    }
    suppliers {
        integer id PK
        varchar(100) name
        varchar(15) phone
        varchar(255) address
        varchar(255) note
        boolean deleted
        timestamptz created_at
    }
    stock_receipts {
        integer id PK
        integer supplier_id FK
        integer employee_id FK
        varchar(255) note
        timestamptz cancelled_at
        timestamptz created_at
    }
    stock_batches {
        integer id PK
        integer product_id FK
        integer receipt_id FK
        varchar(50) code
        date expires_on
        numeric(15) unit_cost
        integer quantity
        integer remaining
        timestamptz created_at
    }
    order_batches {
        integer order_id PK,FK
        integer product_id PK,FK
        integer batch_id PK,FK
        integer quantity
        integer returned
        numeric(15) unit_cost
    }
    inventory_transactions {
        integer id PK
        integer product_id FK
        integer employee_id FK
        varchar(10) type
        integer quantity
        varchar(255) note
        timestamptz created_at
    }
```

## Khách hàng và khuyến mãi

| Bảng | Nội dung |
|---|---|
| `customers` | Khách hàng và số điểm hiện có |
| `point_entries` | Lịch sử điểm |
| `vouchers` | Mã khuyến mãi. Số lượt đã dùng đếm từ `orders` |

```mermaid
erDiagram
    customers ||--o{ point_entries : "customer_id"
    orders |o--o{ point_entries : "order_id"
    customers {
        integer id PK
        varchar(100) full_name
        varchar(15) phone UK
        varchar(100) email
        varchar(255) address
        integer loyalty_points
        boolean deleted
        timestamptz created_at
        timestamptz updated_at
    }
    point_entries {
        integer id PK
        integer customer_id FK
        integer order_id FK
        integer change
        integer balance
        varchar(100) reason
        timestamptz created_at
    }
    vouchers {
        integer id PK
        varchar(30) code
        varchar(100) name
        varchar(10) kind
        numeric(15) value
        numeric(15) max_discount
        numeric(15) min_order
        date starts_on
        date ends_on
        integer max_uses
        integer max_uses_per_customer
        boolean active
        boolean deleted
        timestamptz created_at
    }
```

## Nhân sự và hệ thống

| Bảng | Nội dung |
|---|---|
| `employees` | Nhân viên và tài khoản. `email` là nơi nhận thêm mã vào ca. `role` là quyền, `departments` là các bộ phận. `online-shop` là tài khoản hệ thống đứng tên đơn online |
| `shift_types` | Các loại ca |
| `schedules` | Lịch phân ca |
| `attendance` | Giờ vào, ra, mỗi người một dòng mỗi ngày. `edited_by`, `edit_reason` là lần sửa gần nhất của quản lý |
| `employee_leaves` | Đơn nghỉ phép: `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` (nhân viên tự rút) |
| `inbox_messages` | Hộp thư từng nhân viên, tự xóa sau 90 ngày. `min_role` là quyền tối thiểu để đọc, `source_key` chống gửi trùng, `sent_by` là quản lý viết thông báo |
| `audit_log` | Nhật ký thao tác |

```mermaid
erDiagram
    employees ||--o{ schedules : "employee_id"
    shift_types ||--o{ schedules : "shift_type_id"
    employees ||--o{ attendance : "employee_id"
    employees |o--o{ attendance : "edited_by"
    employees ||--o{ inbox_messages : "employee_id"
    employees |o--o{ inbox_messages : "sent_by"
    employees |o--o{ employee_leaves : "approved_by"
    employees ||--o{ employee_leaves : "employee_id"
    employees |o--o{ audit_log : "employee_id"
    employees {
        integer id PK
        varchar(100) full_name
        varchar(50) username UK
        varchar(255) password_hash
        varchar(20) role
        varchar(20)[] departments
        varchar(15) phone UK
        varchar(100) email
        varchar(10) status
        timestamptz created_at
        timestamptz updated_at
        boolean must_change_password
    }
    shift_types {
        integer id PK
        varchar(50) name UK
        time start_time
        time end_time
    }
    schedules {
        integer id PK
        integer employee_id FK
        integer shift_type_id FK
        date work_date
        timestamptz created_at
    }
    attendance {
        integer id PK
        integer employee_id FK
        date work_date
        timestamptz check_in
        timestamptz check_out
        integer edited_by FK
        varchar(200) edit_reason
    }
    employee_leaves {
        integer id PK
        integer employee_id FK
        date start_date
        date end_date
        varchar(255) reason
        varchar(10) status
        integer approved_by FK
        timestamptz created_at
        timestamptz decided_at
        varchar(200) decision_note
    }
    inbox_messages {
        bigint id PK
        integer employee_id FK
        varchar(20) min_role
        varchar(20) kind
        varchar(150) title
        varchar(1000) body
        varchar(100) link
        varchar(100) source_key
        integer sent_by FK
        timestamptz created_at
        timestamptz read_at
    }
    audit_log {
        bigint id PK
        timestamptz created_at
        integer employee_id FK
        varchar(50) username
        varchar(50) action
        varchar(200) target
        varchar(500) detail
    }
```

## Sơ đồ bản đầu

`ERD_CrowFoot_pet_shop_db` (png, svg, drawio, dot) vẽ database lúc mới có app JavaFX (`V1__schema.sql`, 11 bảng), giữ lại để tham khảo.
