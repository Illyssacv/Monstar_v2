# Mon Staring – Quản lý Pet Shop

JavaFX desktop + web React + REST API viết bằng Core Java (`com.sun.net.httpserver`) + PostgreSQL. Phần Java là một project Maven, chạy chung một tiến trình (hoặc tách backend ra chạy riêng); web nhân viên nằm trong `frontend/`, web bán hàng cho khách nằm trong `storefront/`.

```
JavaFX UI  ──HTTP/JSON + Bearer token──►  HttpServer :8080/api  ──JDBC (HikariCP)──►  PostgreSQL pet_shop_db
(com.example.demofx)                      (com.monstaring)
                                                ▲
Web nhân viên (frontend/)  ──HTTP + Bearer──────┤
Web khách (storefront/)  ──HTTP, công khai───────┘
```

## 1. Cài đặt & chạy (từng bước)

**Yêu cầu:** JDK 21+, PostgreSQL 14+. Maven không cần cài (dùng `mvnw`).

**Bước 1 – Tạo database**

```sql
CREATE DATABASE pet_shop_db ENCODING 'UTF8';
```

**Bước 2 – Tạo bảng và dữ liệu mẫu** (chạy đúng thứ tự)

```powershell
psql -U postgres -d pet_shop_db -f database/01_schema.sql
```

```powershell
psql -U postgres -d pet_shop_db -f database/02_seed.sql
```

```powershell
psql -U postgres -d pet_shop_db -f database/03_online_shop.sql
```

File 03 cần cho web khách. Nó chỉ thêm mới nên chạy được trên database đang có dữ liệu (không phải chạy lại 01, 02). Chưa chạy file này thì app JavaFX và POS vẫn dùng bình thường.

**Bước 3 – Cấu hình kết nối** trong `src/main/resources/application.properties`

```properties
db.url=jdbc:postgresql://localhost:5432/pet_shop_db
db.username=postgres
db.password=<mật khẩu postgres>
api.embedded=true          # true: app JavaFX tự bật API server nội bộ
api.base-url=http://localhost:8080/api
```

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

### Chạy web nhân viên (React)

**Yêu cầu:** Node.js 22+ và backend đang chạy ở port 8080 (chạy app JavaFX, hoặc chỉ `com.monstaring.Main`).

```powershell
cd frontend
```

```powershell
npm install
```

```powershell
npm run dev
```

Mở <http://localhost:5173>, đăng nhập bằng các tài khoản ở trên. Vite tự chuyển tiếp `/api` sang `http://localhost:8080`; backend ở địa chỉ khác thì đặt `API_PROXY_TARGET` (xem `frontend/.env.example`).

`npm run build` tạo bản tĩnh trong `frontend/dist`. Khi triển khai, cho web server trả `index.html` với mọi đường dẫn không phải file, và chọn một trong hai:

- Cùng origin: reverse proxy `/api` tới backend.
- Khác origin: build với `VITE_API_BASE_URL=https://<backend>/api` và thêm origin của web vào `cors.allowed-origins`.

### Chạy web bán hàng cho khách

Cũng cần Node.js 22+ và backend ở port 8080.

```powershell
cd storefront
```

```powershell
npm install
```

```powershell
npm run dev
```

Mở <http://localhost:5174>. Khách không cần tài khoản. Build và triển khai giống web nhân viên.

Backend giới hạn số lượt theo IP bằng cửa sổ trượt (sliding window), chỉnh trong `application.properties`:

| Cấu hình | Mặc định | Giới hạn |
|---|---|---|
| `rate-limit.login` | `10/900` | 10 lần đăng nhập sai trong 15 phút |
| `rate-limit.shop-orders` | `5/600` | 5 đơn hàng trong 10 phút |
| `rate-limit.shop` | `120/60` | 120 request bất kỳ của web khách trong 1 phút |

Trước khi mở cho khách thật: dùng HTTPS, và để reverse proxy gửi `X-Forwarded-For` (nginx: `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;`), nếu không mọi khách bị tính chung một IP. Proxy ở máy khác thì thêm IP của nó vào `rate-limit.trusted-proxies`.

## 4. Tài liệu API

- Tài liệu REST API chi tiết (kèm JSON request/response và ví dụ PowerShell): [docs/API.md](docs/API.md)
- Đặc tả OpenAPI 3.0: [src/main/resources/swagger/openapi.yaml](src/main/resources/swagger/openapi.yaml) — xem trực tiếp tại <http://localhost:8080/swagger/>, hoặc import link `http://localhost:8080/swagger/openapi.yaml` vào Postman / Insomnia


## 2. Cấu trúc code

```
database/            01_schema.sql, 02_seed.sql, 03_online_shop.sql
src/main/resources/swagger/   openapi.yaml + index.html (Swagger UI tại /swagger/)
docs/                ERD (png/svg/drawio)
frontend/src/        ── CLIENT WEB (React + Vite)
  screens.js           khai báo màn hình: đường dẫn, nhãn menu, quyền tối thiểu
  api/                 client.js (fetch + Bearer, xử lý 401), useApi.js (GET + tải lại)
  auth/                phiên đăng nhập, thứ bậc vai trò
  components/          AppShell (sidebar theo quyền), DataTable, Dialog, thông báo, biểu đồ
  pages/               LoginPage + 9 màn hình *Page (tương ứng *View bên JavaFX) + OnlineOrdersPage
storefront/src/      ── WEB KHÁCH HÀNG (React + Vite): sản phẩm, giỏ hàng, đặt hàng, theo dõi đơn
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

Phân lớp backend: **Router → Handler → Service → DAO → PostgreSQL**. Handler không chứa SQL, DAO không chứa nghiệp vụ.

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

### Đặt hàng online

1. Khách gửi `POST /api/shop/orders` từ `storefront/` (không đăng nhập). Trong **một transaction**: trừ kho để giữ hàng, tạo đơn `PENDING`, lưu thông tin giao hàng vào `online_orders`.
2. Khách nhận link chứa mã theo dõi ngẫu nhiên để xem đơn, và tự hủy được khi đơn còn `PENDING`.
3. Nhân viên mở **Hóa đơn** trong app JavaFX (đơn có trạng thái "Chờ", thu ngân "Đơn online") hoặc **Đơn online** trên web nhân viên: gọi xác nhận, giao hàng, rồi bấm hoàn tất (`PAID`, cộng điểm) hoặc hủy (`CANCELLED`, hoàn kho).

"Đơn online" là tài khoản hệ thống `online-shop` đã khóa, không đăng nhập được.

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
| Web khách | `GET /shop/products`, `POST /shop/orders`, `GET /shop/orders/{token}`, `POST /shop/orders/{token}/cancel` | công khai |
| Đơn online | `GET /online-orders`, `/online-orders/{id}` | CASHIER |

Lỗi luôn trả `{"error": "..."}`. Lỗi ràng buộc DB: trùng → `409`, sai khóa ngoại / CHECK → `400`.

## 5. Màn hình

Bản web nhân viên có đủ các màn hình này với tên `*Page` thay cho `*View`, thêm `OnlineOrdersPage` để xử lý đơn khách đặt trên web.

| Màn hình | Use case | Chức năng |
|---|---|---|
| `ProductsView` | UC-02, UC-09 | Tìm/lọc, cảnh báo tồn thấp, CRUD (Manager) |
| `CategoriesView` | UC-03 | CRUD danh mục (Manager) |
| `InventoryView` | UC-08 | Nhập/xuất/kiểm kê, hàng sắp hết (≤ 10), lịch sử kho |
| `PosView` | UC-05 | Quét barcode, giỏ hàng, khách hàng, giảm giá, thanh toán |
| `OrdersView` | UC-07 | Lọc, xem chi tiết, hoàn tất / hủy đơn online, hủy (hoàn kho), xóa mềm |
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
9. **Web:** tạo `frontend/src/pages/XxxPage.jsx` (đọc bằng `useApi`, ghi bằng `api.post/put/delete`) và thêm một dòng vào `frontend/src/screens.js`.
