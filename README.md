# Mon Staring – Quản lý Pet Shop (Swing + MySQL)

Ứng dụng desktop **Java Swing** (look and feel **FlatLaf**, có chế độ sáng / tối) kết nối thẳng **MySQL** qua JDBC. Không còn HTTP API: giao diện gọi trực tiếp tầng Service.

```
Swing UI (com.monstaring.ui)  ──gọi hàm──►  Service  ──►  DAO (JDBC, HikariCP)  ──►  MySQL pet_shop_db
```

> Nhánh này (`feature/mysql-swing`) là bản Swing + MySQL. Bản PostgreSQL + JavaFX + REST API nằm ở nhánh `main`.

## 1. Cài đặt & chạy

**Yêu cầu:** JDK 21+, MySQL 8.0.16+. Maven không cần cài (dùng `mvnw`).

**Bước 1 – Tạo database**

```sql
CREATE DATABASE pet_shop_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

> ⚠️ `01_schema.sql` **xóa (DROP) rồi tạo lại** các bảng. Nếu máy đã có database `pet_shop_db` của project khác, hãy đặt tên khác (vd. `monstaring_db`) và sửa `db.url` ở bước 3.

**Bước 2 – Tạo bảng và dữ liệu mẫu** (đúng thứ tự)

```powershell
mysql -u root -p --default-character-set=utf8mb4 pet_shop_db -e "source database/01_schema.sql"
```

```powershell
mysql -u root -p --default-character-set=utf8mb4 pet_shop_db -e "source database/02_seed.sql"
```

Không có `mysql` trong PATH thì mở 2 file này bằng MySQL Workbench / IntelliJ Database rồi chạy.

**Bước 3 – Cấu hình kết nối**

`src/main/resources/application.properties` (được commit):

```properties
db.url=jdbc:mysql://localhost:3306/pet_shop_db
db.username=root
ui.theme=light            # light | dark
```

Mật khẩu MySQL đặt trong file **`src/main/resources/application-local.properties`** (đã `.gitignore`, không commit):

```properties
db.password=<mật khẩu MySQL>
```

Hoặc dùng biến môi trường: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `UI_THEME`.

**Bước 4 – Chạy**

```powershell
.\mvnw.cmd compile exec:java
```

Hoặc trong IntelliJ: Run `com.monstaring.App`.

**Bước 5 – Đăng nhập** (mật khẩu chung `123456`)

| Tài khoản | Vai trò | Màn hình mở đầu |
|---|---|---|
| `manager01` | MANAGER | Báo cáo |
| `cashier01` | CASHIER | Bán hàng (POS) |
| `assistant01` | ASSISTANT | Sản phẩm |

Mã thẻ chấm công mẫu: `NV001`, `NV002`, `NV003`.

## 2. Cấu trúc code

```
database/            01_schema.sql, 02_seed.sql (MySQL)
docs/                ERD
src/main/java/com/monstaring/
  App                 main(): cài FlatLaf, mở MainFrame
  Services            kết nối DB + ráp DAO → Service; giữ người dùng đang đăng nhập
  ui/
    MainFrame         cửa sổ chính: kết nối DB ở nền → LoginPanel → Shell
    LoginPanel        màn đăng nhập
    Shell             sidebar menu theo quyền, nút sáng/tối, đăng xuất, thanh trạng thái
    Ui                helper: chạy nền (SwingWorker), báo lỗi, form, combo, định dạng tiền/ngày
    BeanTable         JTable hiển thị List<T>, khai báo cột bằng lambda
    view/             9 màn hình *View
  service/   nghiệp vụ + validate + transaction (ném AppException khi dữ liệu sai)
  dao/       SQL thuần qua JDBC
  db/ config/ security/ model/ dto/ util/
```

Phân lớp: **View → Service → DAO → MySQL**. View không viết SQL, DAO không chứa nghiệp vụ.

## 3. Các luồng chính

### Khởi động

1. `App.main` đọc cấu hình, cài FlatLaf (accent `#2F6FED`, bo góc), mở `MainFrame`.
2. `MainFrame` hiện `LoginPanel` ngay, đồng thời tạo `Services` ở luồng nền (khởi tạo HikariCP → MySQL).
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

View gọi `Ui.run(this, () -> service.xxx(...), kếtQuả -> ...)`: truy vấn chạy trên `SwingWorker` (giao diện không bị đơ), xong thì cập nhật bảng trên luồng giao diện. Lỗi nghiệp vụ (`AppException`) và lỗi MySQL (trùng dữ liệu 1062, khóa ngoại 1451/1452, CHECK 3819) hiện thành hộp thoại tiếng Việt. Thành công hiện ở thanh trạng thái dưới cùng.

### Bán hàng (POS) – một transaction

1. Quét barcode (khớp đúng 1 sản phẩm ⇒ tự vào giỏ) hoặc bấm ô sản phẩm.
2. Chỉnh số lượng (+ / −), chọn khách, giảm giá, phương thức CASH / QR / CARD.
3. `OrderService.checkout` trong **một transaction**: trừ kho có điều kiện (thiếu hàng ⇒ rollback), ghi `orders` + `order_details`, ghi `inventory_transactions` loại `SALE`, cộng điểm khách.
4. Hủy hóa đơn ở màn Hóa đơn ⇒ hoàn kho, ghi phiếu `ADJUST`.

### Kho hàng

Phiếu `IMPORT` (+), `EXPORT` (−), `ADJUST` (± kiểm kê). `CHECK (stock_quantity >= 0)` chặn âm kho; sửa sản phẩm dùng optimistic lock (`version`).

### Chấm công

Quét mã thẻ → băm **SHA-256** → tìm nhân viên → chưa check-in thì check-in, đã check-in thì check-out, đã check-out thì báo lỗi.

## 4. Màn hình

| Màn hình | Use case | Chức năng |
|---|---|---|
| `ProductsView` | UC-02, UC-09 | Tìm/lọc danh mục, tồn ≤ 10 tô đỏ, thêm/sửa/xóa (Manager) |
| `CategoriesView` | UC-03 | Thêm/sửa/xóa danh mục |
| `InventoryView` | UC-08 | Phiếu kho, danh sách sắp hết hàng, lịch sử kho |
| `PosView` | UC-05 | Lưới sản phẩm, quét barcode, giỏ hàng, thanh toán |
| `OrdersView` | UC-07 | Lọc theo ngày/trạng thái/từ khóa, chi tiết, hủy (hoàn kho), xóa mềm |
| `CustomersView` | UC-06 | Tìm, thêm/sửa/xóa, điểm thưởng |
| `AttendanceView` | – | Quét thẻ, lịch 7 ngày tới, phân ca, bảng chấm công 7 ngày qua |
| `EmployeesView` | UC-04 | Tài khoản, đổi mật khẩu / mã thẻ, khóa tài khoản |
| `ReportsView` | UC-01 | KPI, biểu đồ cột doanh thu theo ngày (Java2D), top 5 sản phẩm |

Thao tác chung: chọn dòng rồi bấm **Sửa / Xóa**, hoặc **nhấp đúp** để sửa. Nút **Giao diện sáng / tối** ở cuối sidebar.

## 5. Thêm một chức năng mới

1. **DB:** thêm bảng/cột vào `database/01_schema.sql` (dữ liệu mẫu vào `02_seed.sql`).
2. **Model / DTO:** `model/` (dữ liệu đọc ra), `dto/` (dữ liệu nhập vào).
3. **DAO:** viết SQL trong `dao/XxxDao`.
4. **Service:** nghiệp vụ + `Validate` + `Database.tx(...)` trong `service/XxxService`; dữ liệu sai thì ném `AppException`.
5. **Ráp:** khởi tạo DAO + Service trong `Services`.
6. **Màn hình:** tạo `ui/view/XxxView extends JPanel` (dùng `Ui.page`, `BeanTable`, `Ui.run`), thêm 1 dòng `addMenu(...)` trong `Shell` với quyền tối thiểu.
