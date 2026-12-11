# Mon Staring – Quản lý Pet Shop

JavaFX desktop + REST API viết bằng Core Java (`com.sun.net.httpserver`) + MySQL. Một project Maven, chạy chung một tiến trình (hoặc tách backend ra chạy riêng).

```
JavaFX UI  ──HTTP/JSON + Bearer token──►  HttpServer :8080/api  ──JDBC (HikariCP)──►  MySQL pet_shop_db
(com.example.demofx)                      (com.monstaring)
```

## 1. Cài đặt & chạy (từng bước)

**Yêu cầu:** JDK 21+, MySQL 8.0+. Maven không cần cài (dùng `mvnw`).

**Bước 1 – Tạo database**

```sql
CREATE DATABASE pet_shop_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

**Bước 2 – Tạo bảng và dữ liệu mẫu** (chạy đúng thứ tự)

```powershell
mysql -u root -p --default-character-set=utf8mb4 pet_shop_db -e "source database/01_schema.sql"
```

```powershell
mysql -u root -p --default-character-set=utf8mb4 pet_shop_db -e "source database/02_seed.sql"
```

**Bước 3 – Cấu hình kết nối** trong `src/main/resources/application.properties`

```properties
db.url=jdbc:mysql://localhost:3306/pet_shop_db
db.username=root
api.embedded=true          # true: app JavaFX tự bật API server nội bộ
api.base-url=http://localhost:8080/api
```

Mật khẩu **không** để trong file trên: tạo `src/main/resources/application-local.properties` (đã gitignore) với dòng `db.password=<mật khẩu mysql>`.

Mọi key đều ghi đè được bằng biến môi trường: `db.url` → `DB_URL`, `api.embedded` → `API_EMBEDDED`, …

**Bước 4 – Chạy ứng dụng**

```powershell
.\mvnw.cmd javafx:run
```

Hoặc trong IntelliJ: Run `Launcher.java`.

Chỉ chạy backend (không UI): Run `com.monstaring.Main`, rồi đặt `api.embedded=false` ở client.

**Bước 5 – Đăng nhập** (mật khẩu chung `123456`)

| Tài khoản | Vai trò | Màn hình mở đầu |
|---|---|---|
| `manager01` | MANAGER | Báo cáo |
| `cashier01` | CASHIER | Bán hàng (POS) |
| `assistant01` | ASSISTANT | Sản phẩm |

Mã thẻ chấm công mẫu: `NV001`, `NV002`, `NV003`.

## 4. Tài liệu API

- Tài liệu REST API chi tiết (kèm JSON request/response và ví dụ PowerShell): [docs/API.md](docs/API.md)
- Đặc tả OpenAPI 3.0: [src/main/resources/swagger/openapi.yaml](src/main/resources/swagger/openapi.yaml) — xem trực tiếp tại <http://localhost:8080/swagger/>, hoặc import link `http://localhost:8080/swagger/openapi.yaml` vào Postman / Insomnia


## 2. Cấu trúc code

```
database/            01_schema.sql, 02_seed.sql
src/main/resources/swagger/   openapi.yaml + index.html (Swagger UI tại /swagger/)
docs/                ERD (png/svg/drawio)
src/main/java/
  com/example/demofx/        ── CLIENT (JavaFX)
    Launcher, HelloApplication   khởi động app, bật API nội bộ, đổi màn Login ↔ MainShell
    api/   ApiClient (HttpClient + Bearer), FxAsync (chạy nền), SessionContext
    ui/    LoginView, MainShell (sidebar theo quyền) + 9 màn hình *View
  com/monstaring/            ── BACKEND (REST API)
    BackendServer, Main          ráp DAO → Service → Handler → Router, mở port
    http/      Router (khớp route, CORS, kiểm tra token + quyền, map lỗi SQL → HTTP)
    handler/   đọc request, gọi service, trả JSON
    service/   nghiệp vụ + validate + transaction
    dao/       SQL thuần qua JDBC
    db/ config/ security/ model/ dto/ util/
```

Phân lớp backend: **Router → Handler → Service → DAO → MySQL**. Handler không chứa SQL, DAO không chứa nghiệp vụ.

## 3. Các luồng chính

### Khởi động

1. `Launcher` → `HelloApplication.start()` đọc `application.properties`.
2. Hiện `LoginView` ngay, đồng thời chạy nền `BackendServer.start()` nếu `api.embedded=true`.
3. `BackendServer`: khởi tạo HikariCP → tạo DAO → Service → Handler → đăng ký route vào `Router` → mở `HttpServer` tại `/api`.
4. Port 8080 đã bị chiếm (`BindException`) ⇒ client dùng luôn server đang chạy.

### Đăng nhập & phân quyền

1. `LoginView` gửi `POST /api/auth/login {username, password}`.
2. `AuthService` tìm nhân viên, so mật khẩu bằng **Argon2id**, rồi chặn tài khoản không `ACTIVE` (`403`).
3. Tạo token ngẫu nhiên 256-bit lưu trong `SessionStore` (RAM, hết hạn sau `session.timeout-minutes` không hoạt động).
4. Client lưu token, mọi request sau gắn `Authorization: Bearer <token>`.
5. `Router` kiểm tra token + quyền tối thiểu của route. Thứ bậc: **MANAGER ⊇ CASHIER ⊇ ASSISTANT**.
6. Nhận `401` ⇒ client tự quay về màn đăng nhập.

### Bán hàng (POS checkout) – một transaction

1. Thu ngân quét barcode/chọn sản phẩm → giỏ hàng, chọn khách, giảm giá, phương thức CASH/QR/CARD.
2. `POST /api/orders/checkout`.
3. `OrderService.checkout` trong **một transaction**:
   1. Trừ kho từng sản phẩm bằng `UPDATE … WHERE stock_quantity >= qty` — thiếu hàng ⇒ rollback toàn bộ.
   2. Ghi `orders` + `order_details`.
   3. Ghi `inventory_transactions` loại `SALE`, cộng điểm cho khách.
4. Hủy hóa đơn (`PUT /api/orders/{id}/status`) ⇒ hoàn kho, ghi phiếu `ADJUST`.

### Kho hàng

`POST /api/inventory/adjust` (nhập / xuất / kiểm kê) → cập nhật tồn kho + ghi lịch sử. `CHECK (stock_quantity >= 0)` trong DB chặn âm kho; sửa sản phẩm dùng optimistic lock qua cột `version`.

### Chấm công

`POST /api/attendance/scan {cardCode}` → băm **SHA-256** mã thẻ, tìm nhân viên → chưa check-in hôm nay thì check-in, đã check-in thì check-out, đã check-out rồi thì báo `409`.

## 4. Danh sách API & Swagger

**Swagger UI:** khi backend chạy, mở <http://localhost:8080/swagger/> (cần internet để tải giao diện Swagger từ CDN).

1. Mở `POST /auth/login` → **Try it out** → Execute với `manager01` / `123456`.
2. Copy `token` trong response → bấm **Authorize** (góc phải) → dán token.
3. Gọi thử bất kỳ endpoint nào. Token được nhớ khi tải lại trang.

Spec nằm ở `src/main/resources/swagger/openapi.yaml` (viết tay, OpenAPI 3.0). **Thêm/sửa route thì nhớ sửa file này.**

Tiền tố `/api`. Cột quyền là vai trò tối thiểu.

| Nhóm | Endpoint | Quyền |
|---|---|---|
| Auth | `POST /auth/login` | công khai |
| | `POST /auth/logout`, `GET /auth/me` | ASSISTANT |
| Danh mục | `GET /categories` | ASSISTANT |
| | `POST /categories`, `PUT/DELETE /categories/{id}` | MANAGER |
| Sản phẩm | `GET /products`, `/products/{id}`, `/products/low-stock`, `/products/barcode/{code}` | ASSISTANT |
| | `POST /products`, `PUT/DELETE /products/{id}` | MANAGER |
| Kho | `POST /inventory/adjust`, `GET /inventory/transactions` | ASSISTANT |
| Hóa đơn | `POST /orders/checkout`, `GET /orders`, `GET /orders/{id}`, `PUT /orders/{id}/status` | CASHIER |
| | `DELETE /orders/{id}` (xóa mềm) | MANAGER |
| Khách hàng | `GET/POST /customers`, `GET/PUT/DELETE /customers/{id}` | CASHIER |
| Nhân viên | `GET/POST /employees`, `GET/PUT/DELETE /employees/{id}` | MANAGER |
| Chấm công | `POST /attendance/scan` | ASSISTANT |
| | `GET /attendance` | MANAGER |
| Lịch làm | `GET /shift-types`, `GET /schedules` | ASSISTANT |
| | `POST /schedules`, `DELETE /schedules/{id}` | MANAGER |
| Báo cáo | `GET /reports/sales` | MANAGER |

Lỗi luôn trả `{"error": "..."}`. Lỗi ràng buộc DB: trùng → `409`, sai khóa ngoại / CHECK → `400`.

## 5. Màn hình JavaFX

| Màn hình | Use case | Chức năng |
|---|---|---|
| `ProductsView` | UC-02, UC-09 | Tìm/lọc, cảnh báo tồn thấp, CRUD (Manager) |
| `CategoriesView` | UC-03 | CRUD danh mục (Manager) |
| `InventoryView` | UC-08 | Nhập/xuất/kiểm kê, hàng sắp hết (≤ 10), lịch sử kho |
| `PosView` | UC-05 | Quét barcode, giỏ hàng, khách hàng, giảm giá, thanh toán |
| `OrdersView` | UC-07 | Lọc, xem chi tiết, hủy (hoàn kho), xóa mềm |
| `CustomersView` | UC-06 | CRUD, điểm thưởng |
| `AttendanceView` | – | Quét thẻ, lịch 7 ngày, phân ca, bảng chấm công |
| `EmployeesView` | UC-04 | Tài khoản, đổi mật khẩu/mã thẻ, khóa tài khoản |
| `ReportsView` | UC-01 | KPI, biểu đồ doanh thu theo ngày, top sản phẩm |

## 6. Thêm một chức năng mới (quy trình)

1. **DB:** thêm bảng/cột vào `database/01_schema.sql` (và dữ liệu vào `02_seed.sql`).
2. **Model/DTO:** `com.monstaring.model` (dữ liệu trả về), `com.monstaring.dto` (body request).
3. **DAO:** viết SQL trong `dao/XxxDao`.
4. **Service:** nghiệp vụ + `Validate` + transaction trong `service/XxxService`.
5. **Handler:** đăng ký route với quyền tối thiểu trong `handler/XxxHandler.register(router)`.
6. **Ráp:** khởi tạo DAO/Service/Handler trong `BackendServer.start()`.
7. **Swagger:** thêm path + schema vào `src/main/resources/swagger/openapi.yaml`.
8. **Client:** gọi qua `ApiClient` bên trong `FxAsync.run(...)`, tạo `ui/XxxView` và thêm mục vào `MainShell`.
