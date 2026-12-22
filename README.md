# Mon Staring – Quản lý Pet Shop (Swing + MySQL)

Ứng dụng desktop **Java Swing** (look and feel **FlatLaf**, có chế độ sáng / tối) dùng **MySQL**, tổ chức theo **Clean Architecture**: nghiệp vụ không phụ thuộc vào MySQL hay Swing.

```
presentation (Swing) ─┐
                      ├─► application (use case + port) ─► domain (entity)
infrastructure (JDBC, ┘        ▲ interface
 Argon2, config) ──── hiện thực ┘
bootstrap: ráp tất cả lại, chạy main()
```

> Nhánh này (`feature/mysql-swing`) là bản Swing + MySQL. Bản PostgreSQL + JavaFX + REST API nằm ở nhánh `main`.

## 1. Cài đặt & chạy

**Yêu cầu:** JDK 21+, MySQL 8.0.16+. Maven không cần cài (dùng `mvnw`).

**Bước 1 – Tạo database**

```sql
CREATE DATABASE monstaring_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

> ⚠️ `01_schema.sql` **xóa (DROP) rồi tạo lại** các bảng – luôn chạy vào database riêng của app, đừng chạy vào database của project khác.

**Bước 2 – Tạo bảng và dữ liệu mẫu** (đúng thứ tự)

```powershell
mysql -u root -p --default-character-set=utf8mb4 monstaring_db -e "source database/01_schema.sql"
```

```powershell
mysql -u root -p --default-character-set=utf8mb4 monstaring_db -e "source database/02_seed.sql"
```

Không có `mysql` trong PATH thì mở 2 file này bằng MySQL Workbench / IntelliJ Database rồi chạy.

**Bước 3 – Cấu hình kết nối**

`src/main/resources/application.properties` (được commit):

```properties
db.url=jdbc:mysql://localhost:3306/monstaring_db
db.username=root
admin.username=admin      # tài khoản admin tự tạo khi khởi động
admin.password=admin123
ui.theme=light            # light | dark
```

Mật khẩu MySQL đặt trong file **`src/main/resources/application-local.properties`** (đã `.gitignore`, không commit):

```properties
db.password=<mật khẩu MySQL>
```

Hoặc dùng biến môi trường: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `UI_THEME`.

**Bước 4 – Chạy**

```powershell
.\mvnw.cmd compile exec:java
```

Hoặc trong IntelliJ: Run `com.monstaring.bootstrap.Main`.

**Bước 5 – Đăng nhập**

Lần khởi động đầu tiên app **tự tạo tài khoản admin** (vai trò MANAGER – toàn quyền) nếu chưa có: `admin` / `admin123`. Đổi mật khẩu ngay trong màn Nhân viên. Các tài khoản mẫu từ `02_seed.sql` dùng mật khẩu `123456`:

| Tài khoản | Vai trò | Màn hình mở đầu |
|---|---|---|
| `admin` | MANAGER | Báo cáo |
| `manager01` | MANAGER | Báo cáo |
| `cashier01` | CASHIER | Bán hàng (POS) |
| `assistant01` | ASSISTANT | Sản phẩm |

Mã thẻ chấm công mẫu: `NV001`, `NV002`, `NV003`.

## 2. Cấu trúc code (Clean Architecture)

Quy tắc phụ thuộc: **chỉ hướng vào trong** – `domain` không import gì của tầng khác, `application` không biết JDBC / Swing, `presentation` không biết hạ tầng.

```
src/main/java/com/monstaring/
  domain/                    LÕI – không phụ thuộc thư viện nào
    model/                   entity: Product, Order, Employee, Role...
    exception/               BusinessException (lỗi nghiệp vụ)
  application/               USE CASE
    service/                 AuthService, OrderService... + Validate
    port/                    interface: XxxRepository, TransactionManager, PasswordHasher
    dto/                     dữ liệu vào/ra của use case
    auth/                    Session, SessionStore
    AppServices              các use case giao cho tầng giao diện + người dùng đang đăng nhập
  infrastructure/            HIỆN THỰC PORT
    persistence/             Jdbc (HikariCP, transaction theo luồng, dịch lỗi MySQL), JdbcXxxRepository
    security/                Argon2PasswordHasher
    config/                  AppConfig (application.properties + application-local + biến môi trường)
  presentation/swing/        GIAO DIỆN
    MainFrame, LoginPanel, Shell, Ui, BeanTable, view/ (9 màn hình)
  bootstrap/                 COMPOSITION ROOT
    Main                     main(): FlatLaf, mở MainFrame
    Container                tạo Jdbc → repository → service → AppServices; tạo admin mặc định
```

Ví dụ một luồng: `PosView` → `OrderService.checkout()` → `TransactionManager.inTransaction(...)` → `ProductRepository`, `OrderRepository`... (interface) → `JdbcProductRepository`, `JdbcOrderRepository` (MySQL). Đổi sang PostgreSQL chỉ cần viết lại `infrastructure/persistence`, không đụng service hay giao diện.

## 3. Các luồng chính

### Khởi động

1. `bootstrap.Main` đọc cấu hình, cài FlatLaf (accent `#2F6FED`, bo góc), mở `MainFrame`.
2. `MainFrame` hiện `LoginPanel` ngay, đồng thời ở luồng nền gọi `Container`: kết nối MySQL, ráp repository → service, tạo tài khoản admin nếu chưa có.
3. Kết nối lỗi ⇒ nút Đăng nhập bị khóa, hiện lý do (sai mật khẩu, MySQL chưa chạy…).

### Đăng nhập & phân quyền

1. `AuthService.login` tìm nhân viên, so mật khẩu bằng **Argon2id**, chặn tài khoản không `ACTIVE`.
2. `Shell` chỉ hiện menu mà vai trò được phép: **MANAGER ⊇ CASHIER ⊇ ASSISTANT**.

| Màn hình | Quyền tối thiểu |
|---|---|
| Sản phẩm, Kho hàng, Chấm công & Lịch | ASSISTANT |
| Bán hàng (POS), Hóa đơn, Khách hàng | CASHIER |
| Danh mục, Nhân viên, Báo cáo | MANAGER |

Trong màn Sản phẩm, chỉ MANAGER thấy nút Thêm/Sửa/Xóa; trong Hóa đơn chỉ MANAGER xóa được; trong Chấm công chỉ MANAGER phân ca và xem bảng chấm công.

### Mọi thao tác dữ liệu

View gọi `Ui.run(this, () -> service.xxx(...), kếtQuả -> ...)`: truy vấn chạy trên `SwingWorker` (giao diện không bị đơ), xong thì cập nhật bảng trên luồng giao diện. Lỗi nghiệp vụ (`BusinessException`) hiện thành hộp thoại tiếng Việt; lỗi ràng buộc MySQL (trùng 1062, khóa ngoại 1451/1452, CHECK 3819) được `Jdbc` dịch sang `BusinessException` ngay ở tầng hạ tầng. Thành công hiện thành thông báo nổi ở góc dưới trái, tự ẩn sau 4 giây.

### Bán hàng (POS) – một transaction

1. Quét barcode (khớp đúng 1 sản phẩm ⇒ tự vào giỏ) hoặc bấm ô sản phẩm.
2. Chỉnh số lượng (+ / −), chọn khách, giảm giá, phương thức CASH / QR / CARD.
3. `OrderService.checkout` trong **một transaction** (`TransactionManager.inTransaction`): trừ kho có điều kiện (thiếu hàng ⇒ rollback), ghi `orders` + `order_details`, ghi `inventory_transactions` loại `SALE`, cộng điểm khách.
4. Hủy hóa đơn ở màn Hóa đơn ⇒ hoàn kho, ghi phiếu `ADJUST`.

### Kho hàng

Phiếu `IMPORT` (+), `EXPORT` (−), `ADJUST` (± kiểm kê). `CHECK (stock_quantity >= 0)` chặn âm kho; sửa sản phẩm dùng optimistic lock (`version`).

### Chấm công

Quét mã thẻ → băm **SHA-256** → tìm nhân viên → chưa check-in thì check-in, đã check-in thì check-out, đã check-out thì báo lỗi.

## 4. Màn hình

| Màn hình | Use case | Chức năng |
|---|---|---|
| `ProductsView` | UC-02, UC-09 | Tìm/lọc danh mục, nhãn vàng khi tồn ≤ 10, nhãn đỏ khi hết hàng, thêm/sửa/xóa (Manager) |
| `CategoriesView` | UC-03 | Thêm/sửa/xóa danh mục |
| `InventoryView` | UC-08 | Phiếu kho, danh sách sắp hết hàng, lịch sử kho |
| `PosView` | UC-05 | Lưới sản phẩm, lọc danh mục, quét barcode, giỏ hàng tăng/giảm từng món, thanh toán |
| `OrdersView` | UC-07 | Lọc theo ngày/trạng thái/từ khóa, chi tiết, hủy (hoàn kho), xóa mềm |
| `CustomersView` | UC-06 | Tìm, thêm/sửa/xóa, điểm thưởng |
| `AttendanceView` | – | Quét thẻ, lịch 7 ngày tới, phân ca, bảng chấm công 7 ngày qua |
| `EmployeesView` | UC-04 | Tài khoản, đổi mật khẩu / mã thẻ, khóa tài khoản |
| `ReportsView` | UC-01 | KPI, biểu đồ cột doanh thu theo ngày (Java2D), top 5 sản phẩm |

Thao tác chung: chọn dòng rồi bấm **Sửa / Xóa**, hoặc **nhấp đúp** để sửa. Nút đổi giao diện sáng / tối và nút đăng xuất ở cuối sidebar.

Màu, cỡ chữ, bo góc nằm trong `src/main/resources/themes/`: `FlatLightLaf.properties` và `FlatDarkLaf.properties` (bảng màu `App.*`), `FlatLaf.properties` (kiểu dùng chung cho cả hai).

## 5. Thêm một chức năng mới

1. **DB:** thêm bảng/cột vào `database/01_schema.sql` (dữ liệu mẫu vào `02_seed.sql`).
2. **Domain:** entity trong `domain/model`.
3. **Port:** khai báo `application/port/XxxRepository` (interface, không dùng kiểu của java.sql).
4. **Use case:** `application/service/XxxService` – nghiệp vụ, `Validate`, `tx.inTransaction(...)` khi cần nhiều thao tác; dữ liệu sai thì ném `BusinessException`.
5. **Hạ tầng:** `infrastructure/persistence/JdbcXxxRepository implements XxxRepository`, mỗi hàm bọc trong `jdbc.call(c -> ...)`.
6. **Ráp:** tạo repository + service trong `bootstrap/Container`, thêm field vào `AppServices`.
7. **Màn hình:** `presentation/swing/view/XxxView extends JPanel` (dùng `Ui.page`, `BeanTable`, `Ui.run`), thêm 1 dòng `addMenu(...)` trong `Shell`.
