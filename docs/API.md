# Mon Staring – REST API Documentation

> **Base URL mặc định:** `http://localhost:8080/api`
> **Định dạng dữ liệu:** JSON (`Content-Type: application/json; charset=utf-8`)
> **Đặc tả OpenAPI 3.0:** [openapi.yaml](../backend/src/main/resources/static/swagger/openapi.yaml) — Swagger UI tại `http://localhost:8080/swagger/`, import vào Postman / Insomnia qua `http://localhost:8080/swagger/openapi.yaml`.

---

## 1. Xác thực & Phân quyền

- Mọi endpoint (trừ `POST /api/auth/login` và `/api/shop/*`) yêu cầu HTTP header:
  ```http
  Authorization: Bearer <token>
  ```
- Token ngẫu nhiên 256-bit, tự động gia hạn khi có request và hết hạn sau `session.timeout-minutes` phút không hoạt động (mặc định 480 phút).
- Phân quyền kế thừa theo thứ bậc:
  - `MANAGER` ⊇ `CASHIER` ⊇ `ASSISTANT`
  - Endpoint yêu cầu `ASSISTANT` cho phép cả `CASHIER` và `MANAGER`.
  - Endpoint yêu cầu `CASHIER` cho phép cả `MANAGER`.
  - Endpoint yêu cầu `MANAGER` chỉ cho phép `MANAGER`.

Tài khoản quản trị và tài khoản mẫu: xem [tài liệu nội bộ](https://claude.ai/artifact/UWxxDygh1gGVMZEzZo3y8T).

---

## 2. Quy ước mã lỗi HTTP

Mọi lỗi đều trả về JSON theo cấu trúc:
```json
{
  "error": "Thông báo lỗi chi tiết bằng tiếng Việt"
}
```

| HTTP Status | Ý nghĩa |
|---|---|
| `400 Bad Request` | Dữ liệu đầu vào sai hoặc thiếu trường bắt buộc |
| `401 Unauthorized` | Thiếu token, token không hợp lệ hoặc đã hết hạn |
| `403 Forbidden` | Tài khoản không đủ quyền (`Role`) để truy cập endpoint |
| `404 Not Found` | Không tìm thấy bản ghi theo `id` / `barcode` |
| `409 Conflict` | Trùng dữ liệu UNIQUE, hết hàng / âm kho, xung đột Optimistic Lock (`version`), hoặc đã check-out |
| `429 Too Many Requests` | Quá giới hạn số lượt theo IP; header `Retry-After` cho biết số giây phải chờ |
| `500 Internal Server Error` | Lỗi hệ thống hoặc lỗi kết nối PostgreSQL |

Mọi response có header `X-Request-Id`. Lỗi `500` trả thêm mã đó: `{ "error": "Lỗi máy chủ, mã lỗi 21389912", "requestId": "21389912" }`, dùng để tìm trong log của backend.

---

## 3. Danh sách Endpoints

### 3.1. Xác thực (`/auth`)

#### `POST /api/auth/login` *(Công khai)*
Đăng nhập bằng username và password (Argon2id).
- **Request:**
  ```json
  { "username": "<tên đăng nhập>", "password": "<mật khẩu>" }
  ```
- **Response `200 OK`:**
  ```json
  {
    "token": "a1b2c3...",
    "employeeId": 1,
    "username": "admin",
    "fullName": "Quản lý",
    "role": "MANAGER",
    "mustChangePassword": false
  }
  ```
- `mustChangePassword` là `true`: phải gọi `POST /api/auth/password` trước, mọi endpoint khác trả `403`.

#### `POST /api/auth/password` *(Đã đăng nhập)*
Tự đổi mật khẩu. Các phiên khác của tài khoản này bị đăng xuất.
- **Request:** `{ "currentPassword": "...", "newPassword": "..." }`, mật khẩu mới tối thiểu 8 ký tự.
- **Response:** `204 No Content`. Sai mật khẩu hiện tại trả `400` và bị tính vào giới hạn đăng nhập sai.

#### `POST /api/auth/logout` *(ASSISTANT+)*
Thu hồi token phiên hiện tại.
- **Response:** `204 No Content`

#### `GET /api/auth/me` *(ASSISTANT+)*
Lấy thông tin người dùng đang đăng nhập từ token.
- **Response `200 OK`:**
  ```json
  { "employeeId": 1, "username": "manager01", "fullName": "Hoàng Trọng Nghĩa", "role": "MANAGER" }
  ```

---

### 3.2. Danh mục sản phẩm (`/categories` – UC-03)

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/categories` | `ASSISTANT` | Lấy danh sách danh mục chưa xóa |
| `POST` | `/api/categories` | `MANAGER` | Tạo danh mục mới (`201 Created`) |
| `PUT` | `/api/categories/{id}` | `MANAGER` | Cập nhật danh mục |
| `DELETE` | `/api/categories/{id}` | `MANAGER` | Xóa mềm danh mục (`204 No Content`) |

- **Request body (`POST` / `PUT`):**
  ```json
  { "name": "Thức ăn cho chó", "description": "Hạt, pate, snack cho chó" }
  ```
- **Response:**
  ```json
  { "id": 1, "name": "Thức ăn cho chó", "description": "Hạt, pate, snack cho chó" }
  ```

---

### 3.3. Sản phẩm (`/products` – UC-02, UC-09)

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/products` | `ASSISTANT` | Tìm kiếm theo `?q=&categoryId=` |
| `GET` | `/api/products/low-stock` | `ASSISTANT` | Sản phẩm có số bán được xuống tới mức `lowStockAt` của nó |
| `GET` | `/api/products/barcode/{code}` | `ASSISTANT` | Tra cứu sản phẩm theo mã barcode |
| `GET` | `/api/products/{id}` | `ASSISTANT` | Chi tiết sản phẩm theo ID |
| `POST` | `/api/products` | `MANAGER` | Thêm sản phẩm mới (`201 Created`) |
| `PUT` | `/api/products/{id}` | `MANAGER` | Cập nhật sản phẩm (hỗ trợ Optimistic Lock qua `version`) |
| `DELETE` | `/api/products/{id}` | `MANAGER` | Xóa mềm sản phẩm (`204 No Content`) |

- **Request body (`POST` / `PUT`):**
  ```json
  {
    "categoryId": 1,
    "name": "Hạt Royal Canin Mini Adult 2kg",
    "barcode": "8935000000011",
    "price": 420000,
    "salePrice": null,
    "saleEndsOn": null,
    "stockQuantity": 25,
    "unit": "túi",
    "description": "Dành cho chó nhỏ trưởng thành",
    "imageUrl": null,
    "version": 0
  }
  ```
  > `salePrice` là giá giảm (thấp hơn `price`), `saleEndsOn` là ngày cuối còn giảm. `null` là không giảm / không có ngày kết thúc, nên khi `PUT` phải gửi lại giá đang có. Response có thêm `sellingPrice` là giá bán lúc này.
  > `lowStockAt` là mức báo sắp hết hàng, `null` là giữ mức cũ. Response có `stockQuantity` (gồm hàng hết hạn) và `sellableQuantity` (số bán được).
  > `imageUrl` khi `PUT`: `null` = giữ ảnh cũ, chuỗi rỗng = xóa ảnh.
  > Khi `PUT`, gửi kèm `version` hiện tại của sản phẩm. Nếu có người khác đã cập nhật trước đó, server trả về `409 Conflict`.

---

### 3.4. Kho hàng (`/inventory`, `/suppliers` – UC-08)

#### `POST /api/inventory/adjust` *(ASSISTANT+)*
Nhập / xuất / điều chỉnh một sản phẩm.
- **Request:** `{ "productId": 1, "type": "EXPORT", "quantity": 2, "note": "Hỏng", "batchId": null }`
  - `type`: `IMPORT` (tạo lô mới, nhận thêm `unitCost` và `expiresOn`), `EXPORT`, `ADJUST` (kiểm kê, số lượng được âm).
  - `batchId`: lô cần xuất hoặc điều chỉnh. `null` thì tự chọn lô gần hết hạn trước.
- **Response:** sản phẩm sau khi đổi. Không đủ hàng thì `409`.

#### `POST /api/inventory/receipts` *(ASSISTANT+)*
Phiếu nhập nhiều sản phẩm, mỗi dòng tạo một lô (`201 Created`). Gửi lại cùng `requestId` thì không nhập hai lần.
```json
{
  "supplierId": 1,
  "items": [ { "productId": 1, "quantity": 10, "unitCost": 294000, "expiresOn": "2027-06-30", "batchCode": "L01" } ],
  "note": null,
  "requestId": "9f0c1e5b7a3d4c21"
}
```

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/inventory/receipts`, `/api/inventory/receipts/{id}` | `MANAGER` | 200 phiếu gần nhất, và một phiếu kèm `items` |
| `POST` | `/api/inventory/receipts/{id}/cancel` | `MANAGER` | Hủy phiếu, trừ hàng khỏi kho. `409` nếu đã bán hoặc xuất bớt |
| `GET` | `/api/inventory/batches?productId=` | `ASSISTANT` | Các lô còn hàng. `unitCost` là `null` nếu không phải quản lý |
| `GET` | `/api/inventory/expiring?days=30` | `ASSISTANT` | Lô đã hết hạn hoặc hết hạn trong số ngày tới |
| `PUT` | `/api/inventory/batches/{id}` | `MANAGER` | Sửa `code`, `expiresOn`, `unitCost`; giá mới chỉ áp dụng cho các lần bán sau |
| `GET` | `/api/inventory/transactions?productId=` | `ASSISTANT` | 200 lần đổi tồn kho gần nhất |
| `GET` | `/api/suppliers` | `ASSISTANT` | Nhà cung cấp |
| `POST` / `PUT` / `DELETE` | `/api/suppliers`, `/api/suppliers/{id}` | `MANAGER` | Thêm, sửa, xóa mềm: `{ "name", "phone", "address", "note" }` |

---

### 3.5. Bán hàng POS & Hóa đơn (`/orders` – UC-05, UC-07)

#### `POST /api/orders/checkout` *(CASHIER+)*
Thanh toán giỏ hàng POS trong **một transaction duy nhất**: trừ kho chống âm, tạo hóa đơn + chi tiết, ghi lịch sử kho `SALE`, trừ điểm đã đổi và cộng điểm mới cho khách hàng (nếu có).
- **Request:**
  ```json
  {
    "customerId": 1,
    "items": [
      { "productId": 1, "quantity": 1 },
      { "productId": 2, "quantity": 2 }
    ],
    "discount": 10000,
    "paymentMethod": "CASH",
    "note": "Khách mua mang về",
    "requestId": "9f0c1e5b7a3d4c21"
  }
  ```
  - `customerId`: `null` nếu là khách lẻ.
  - `paymentMethod`: `CASH` | `QR` | `CARD`.
  - `requestId` *(tùy chọn, tối đa 64 ký tự)*: mã client sinh cho mỗi lần thanh toán. Gửi lại cùng mã trong 15 phút thì nhận lại hóa đơn cũ, không bán hai lần.
  - `discount`: phần thu ngân tự giảm, chưa gồm mã khuyến mãi và điểm.
  - `voucherCode` *(tùy chọn)*: mã khuyến mãi. Mã không dùng được thì trả `404` hoặc `409` kèm lý do, không bán.
  - `pointsUsed` *(tùy chọn)*: số điểm khách đổi, là bội số của `redeemStep`. Cần `customerId`. Khách không đủ điểm thì trả `409`.
  - `code` *(tùy chọn)*: mã hóa đơn nhận từ `POST /api/orders/qr`.
  - `expectedTotal` *(tùy chọn)*: số tiền đã báo khách. Tổng tiền đã khác số này (giá hoặc khuyến mãi vừa đổi) thì trả `409`.
- **Response `201 Created`:** đối tượng `Order` đầy đủ kèm danh sách `items`. `discount` là tổng các khoản giảm, trong đó có `voucherDiscount` và `pointsDiscount`; `pointsEarned` là điểm hóa đơn đang cộng cho khách.

Tính tiền dịch vụ thú cưng: thêm `"appointmentIds": [12]` cho lịch hẹn đã làm xong, hoặc `"services": [{ "serviceId": 1, "size": "SMALL", "quantity": 1 }]` khi bán thẳng (`SMALL` dưới 5 kg, `MEDIUM` 5–15 kg, `LARGE` trên 15 kg). Hóa đơn trả về có thêm `services`. Hủy hóa đơn thì lịch hẹn quay lại chờ tính tiền.

#### `GET /api/orders` *(CASHIER+)*
Tra cứu danh sách hóa đơn.
- **Query params:**
  - `from` (`YYYY-MM-DD`, mặc định `to - 30 ngày`)
  - `to` (`YYYY-MM-DD`, mặc định hôm nay)
  - `status` (`PENDING` | `CONFIRMED` | `SHIPPING` | `PAID` | `CANCELLED`, hoặc `OPEN` là mọi đơn online chưa xong)
  - `q` (mã hóa đơn, tên hoặc SĐT khách hàng)

#### `GET /api/orders/{id}` *(CASHIER+)*
Xem chi tiết hóa đơn kèm danh sách `items`.

#### `PUT /api/orders/{id}/status` *(CASHIER+)*
Đổi trạng thái theo thứ tự `PENDING → CONFIRMED → SHIPPING → PAID`, được bỏ qua bước giữa. `→ PAID` cộng điểm cho khách. `→ CANCELLED` (từ mọi bước) hoàn lại tồn kho, trả lại điểm đã đổi, thu lại điểm đã tích và ghi lịch sử kho. Đi lùi hoặc đổi đơn đã hủy trả `409 Conflict`.
- `reason` *(tùy chọn, tối đa 200 ký tự)*: lý do hủy, ghi vào lịch sử kho; với đơn online thì khách xem được.
- **Request:**
  ```json
  { "status": "CANCELLED" }
  ```

#### `POST /api/orders/{id}/returns` *(CASHIER+)*
Khách trả một phần hoặc toàn bộ hàng của hóa đơn `PAID`: hoàn kho, trả lại điểm đã đổi và thu lại điểm đã tích theo phần hàng trả, ghi tiền hoàn. Hóa đơn giữ nguyên `finalAmount`, phần đã hoàn nằm ở `refundedAmount`, `returns` và `items[].returnedQuantity`.
- **Request:** `{ "items": [{ "productId": 1, "quantity": 1 }], "refundMethod": "CASH", "reason": "Sai loại", "requestId": "..." }`, `refundMethod` là `CASH` hoặc `TRANSFER`.
- **Response:** `201 Created` với hóa đơn sau khi trả. Trả quá số đã mua, hoặc hóa đơn chưa thanh toán / đã hủy thì `409`.
- Giảm giá của hóa đơn được chia theo giá trị hàng, làm tròn tới 1.000 đ; trả hết thì tổng hoàn đúng bằng số đã thu. Phí giao hàng không hoàn.

#### `POST /api/orders/qr` *(CASHIER+)*
Cấp trước mã hóa đơn và mã VietQR cho lần bán sắp thanh toán. **Request:** `{ "amount": 45000 }`. **Response:** `{ "code", "amount", "bankName", "accountNumber", "accountName", "image" }`, `image` là PNG dạng base64. Chưa cài tài khoản nhận tiền thì `409`.

#### `GET /api/orders/{id}/qr` *(CASHIER+)*
Mã VietQR của đơn online chưa thu tiền, gồm cả phí giao hàng.

#### `GET /api/shop-info` *(CASHIER+)*
Tên, địa chỉ, điện thoại cửa hàng, khổ giấy in và `qrEnabled`.

#### Ca thu ngân `/api/cash-shifts` *(CASHIER+)*

| Method | Đường dẫn | Mô tả |
|---|---|---|
| `GET` | `/api/cash-shifts/current` | Ca đang mở của tôi, `204` nếu chưa mở |
| `GET` | `/api/cash-shifts?from=&to=` | Các ca trong 30 ngày qua; nhân viên chỉ thấy ca của mình |
| `POST` | `/api/cash-shifts` | Mở ca: `{ "openingCash": 500000 }` |
| `POST` | `/api/cash-shifts/{id}/close` | Chốt ca: `{ "countedCash": 929000, "note": null }`. Quản lý chốt giúp được ca của người khác |

`expectedCash = openingCash + cashIn − cashOut`, `difference = countedCash − expectedCash` (âm là thiếu tiền).

#### `DELETE /api/orders/{id}` *(MANAGER)*
Xóa mềm (ẩn) hóa đơn. Trả `204 No Content`. Đơn online chưa xong trả `409 Conflict`, phải hoàn tất hoặc hủy trước.

---

### 3.6. Khách hàng (`/customers` – UC-06)

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/customers` | `CASHIER` | Tìm khách theo `?q=` (tên hoặc SĐT) |
| `GET` | `/api/customers/{id}` | `CASHIER` | Chi tiết khách hàng |
| `POST` | `/api/customers` | `CASHIER` | Tạo khách hàng (`201 Created`) |
| `PUT` | `/api/customers/{id}` | `CASHIER` | Cập nhật thông tin khách |
| `DELETE` | `/api/customers/{id}` | `CASHIER` | Xóa mềm khách (`204 No Content`) |
| `GET` | `/api/customers/{id}/history` | `CASHIER` | `orders` và `points` (mỗi loại tối đa 100 dòng mới nhất) |
| `GET` | `/api/customers/loyalty` | `CASHIER` | Luật điểm: `vndPerPoint`, `pointValue`, `redeemStep`, `tiers` |

Khách trả về có thêm `loyaltyPoints`, `totalSpent` (tiền hàng đã thực trả) và `tier` (hạng), do backend tính.

- **Request body (`POST` / `PUT`):**
  ```json
  {
    "fullName": "Trần Thị Mai",
    "phone": "0912345678",
    "email": "mai.tran@gmail.com",
    "address": "Hà Đông, Hà Nội"
  }
  ```

---

#### Mã khuyến mãi `/api/vouchers`

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/vouchers` | `MANAGER` | Mọi mã, `used` là số đơn chưa hủy đang dùng mã |
| `POST` / `PUT` / `DELETE` | `/api/vouchers`, `/api/vouchers/{id}` | `MANAGER` | Thêm, sửa, xóa mềm |
| `GET` | `/api/vouchers/check?code=&customerId=` | `CASHIER` | Mã còn dùng được không. Đơn tối thiểu chỉ xét khi bán |

- **Request body:** `{ "code": "TET15", "name": "Tết", "kind": "PERCENT", "value": 15, "maxDiscount": 60000, "minOrder": 300000, "startsOn": null, "endsOn": "2027-02-10", "maxUses": 100, "maxUsesPerCustomer": 1, "active": true }`. `kind` là `PERCENT` hoặc `AMOUNT`; các giới hạn `null` là không giới hạn.

---

### 3.7. Chấm công, hộp thư, nghỉ phép & phân ca (`/attendance`, `/inbox`, `/timesheet`, `/leaves`, `/schedules`)

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/attendance/today` | `ASSISTANT` | Nhân viên đang làm, giờ vào, ra hôm nay và email đã che bớt |
| `POST` | `/api/attendance/code` | `ASSISTANT` | Gửi mã 6 số vào hộp thư của nhân viên, và email nếu có: `{ "employeeId": 3 }`. Trả `{ "email", "emailFailed", "minutes" }`, không bao giờ trả mã |
| `POST` | `/api/attendance/punch` | `ASSISTANT` | Vào ca hoặc ra ca |
| `GET` | `/api/attendance` | `MANAGER` | Lượt chấm công theo `?from=&to=&employeeId=` (mặc định 7 ngày gần nhất) |
| `PUT` | `/api/attendance` | `MANAGER` | Sửa giờ, hoặc ghi tay cho ngày chưa có lượt nào. Giờ cũ và lý do vào nhật ký |
| `GET` | `/api/timesheet?month=2026-12` | `ASSISTANT` | Bảng công tháng, mặc định tháng này. Nhân viên thường chỉ xem của mình |
| `GET` | `/api/timesheet.xlsx?month=` | `MANAGER` | Bảng công dạng Excel: trang tổng hợp và trang chi tiết từng ngày |
| `GET` | `/api/inbox` | `ASSISTANT` | Hộp thư của chính mình: mã vào ca còn dùng được và 100 thư mới nhất |
| `POST` | `/api/inbox/notices` | `MANAGER` | Gửi thông báo: `{ "title", "body", "employeeIds": [3, 4], "requestId" }`. `employeeIds` là `null` thì gửi mọi nhân viên trừ người gửi. Trả `{ "recipients": 2 }` |
| `POST` | `/api/inbox/{id}/read`, `/api/inbox/read` | `ASSISTANT` | Đánh dấu đã đọc một thư, hoặc mọi thư tới `{ "lastId": 42 }` |
| `GET` | `/api/leaves` | `ASSISTANT` | 200 đơn nghỉ gần nhất. Nhân viên thường chỉ xem của mình |
| `POST` | `/api/leaves` | `ASSISTANT` | Gửi đơn cho chính mình (`201 Created`) |
| `POST` | `/api/leaves/{id}/cancel` | `ASSISTANT` | Rút đơn của mình khi chưa duyệt |
| `POST` | `/api/leaves/{id}/decision` | `MANAGER` | `{ "approved": false, "note": "Thiếu người" }`. Từ chối phải có `note`; dùng được cả để hủy đơn đã duyệt |
| `GET` | `/api/shift-types` | `ASSISTANT` | Danh sách các loại ca (`Ca sáng`, `Ca chiều`, `Ca tối`) |
| `GET` | `/api/schedules` | `ASSISTANT` | Lịch làm theo `?from=&to=&employeeId=` (nhân viên thường chỉ xem lịch của mình; Manager xem tất cả) |
| `POST` | `/api/schedules` | `MANAGER` | Phân ca mới (`201 Created`). Trùng ngày nghỉ đã duyệt trả `428`, gửi lại kèm `"confirmed": true` nếu vẫn muốn |
| `DELETE` | `/api/schedules/{id}` | `MANAGER` | Xóa phân ca (`204 No Content`) |
| `GET` | `/api/schedules/uncovered` | `MANAGER` | Ca từ hôm nay bị trống vì người làm được duyệt nghỉ, kèm `candidates` phù hợp nhất lên đầu |
| `PUT` | `/api/schedules/{id}/cover` | `MANAGER` | `{ "employeeId": 5 }`: chuyển ca cho người thay. `409` nếu ca đã có người thay, hoặc người này đang nghỉ hay đã có đúng ca đó |

- **Request `POST /api/attendance/punch`:** `action` là `CHECK_IN` hoặc `CHECK_OUT`. Không cần `code` khi nhân viên tự ra ca bằng tài khoản của mình.
  ```json
  { "employeeId": 3, "action": "CHECK_IN", "code": "123456" }
  ```
- **Request `PUT /api/attendance`:** `checkOut` là `null` nếu chưa ra ca.
  ```json
  { "employeeId": 3, "workDate": "2026-12-08", "checkIn": "07:30", "checkOut": "12:00", "reason": "Quên ra ca" }
  ```
- **Request `POST /api/leaves`:**
  ```json
  { "startDate": "2026-12-20", "endDate": "2026-12-21", "reason": "Việc nhà" }
  ```
- **Request `POST /api/schedules`:**
  ```json
  { "employeeId": 2, "shiftTypeId": 1, "workDate": "2026-12-09" }
  ```

---

### 3.8. Nhân viên (`/employees` – UC-04)

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/employees` | `MANAGER` | Danh sách nhân viên (`?q=&all=true` để hiện cả tài khoản `INACTIVE`) |
| `GET` | `/api/employees/{id}` | `MANAGER` | Chi tiết nhân viên |
| `POST` | `/api/employees` | `MANAGER` | Tạo tài khoản nhân viên (`201 Created`) |
| `PUT` | `/api/employees/{id}` | `MANAGER` | Cập nhật (`password` để trống, `departments` là `null` = giữ nguyên). Đổi vai trò, mật khẩu hoặc khóa thì nhân viên đó bị đăng xuất. Tự khóa / tự hạ quyền chính mình trả `400` |
| `DELETE` | `/api/employees/{id}` | `MANAGER` | Khóa tài khoản (`status = INACTIVE`) và thu hồi session (`204 No Content`) |

- **Request body (`POST` / `PUT`):**
  ```json
  {
    "fullName": "Nguyễn Văn A",
    "username": "staff02",
    "password": "secret",
    "role": "CASHIER",
    "departments": ["SALES", "PACKING"],
    "phone": "0901234567",
    "email": "staff02@monstaring.vn",
    "status": "ACTIVE"
  }
  ```

---

### 3.9. Báo cáo doanh thu (`/reports/sales` – UC-01)

#### `GET /api/reports/sales` *(MANAGER)*
Thống kê doanh thu từ các hóa đơn `PAID` chưa bị xóa, theo ngày thu tiền (đơn online tính vào ngày hoàn tất, không phải ngày đặt). Hàng trả lại được trừ vào ngày bán của hóa đơn.
- **Query params:**
  - `from` (`YYYY-MM-DD`, mặc định đầu tháng hiện tại)
  - `to` (`YYYY-MM-DD`, mặc định hôm nay)
- **Response `200 OK`:**
  ```json
  {
    "summary": { "orderCount": 12, "revenue": 5420000, "averageOrder": 451667 },
    "byDay": [
      { "date": "2026-12-07", "orderCount": 3, "revenue": 1250000 }
    ],
    "topProducts": [
      { "productId": 1, "name": "Hạt Royal Canin Mini Adult 2kg", "quantity": 5, "revenue": 2100000 }
    ]
  }
  ```

#### `GET /api/reports/profit?from=&to=` *(MANAGER)*
Lãi gộp: `summary`, `byDay[]`, `byProduct[]`, mỗi phần có `quantity`, `revenue` (tiền hàng thực thu), `cost` (giá nhập lúc bán), `profit`, `unknownQuantity` (món không rõ giá nhập, không tính vào `profit`).

#### `GET /api/reports/sales.xlsx?from=&to=` *(MANAGER)*
Doanh thu và lãi gộp trong một file Excel.

---

### 3.10. Web bán hàng cho khách (`/shop`, `/online-orders`)

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/shop/products` | Công khai | Sản phẩm đang bán. `available` tối đa 20, không lộ tồn kho thật. `price` là giá bán lúc này, `originalPrice` chỉ có khi đang giảm |
| `GET` | `/api/shop/shipping` | Công khai | Phí giao hàng: `fee`, và `freeFrom` là tiền hàng được miễn phí (`null` nếu không miễn) |
| `GET` | `/api/shop/voucher?code=` | Công khai | Xem trước mã khuyến mãi, không lộ số lượt |
| `POST` | `/api/shop/logs` | Công khai | Hai web gửi lỗi trình duyệt về để ghi log (`204`): `{ "app": "STAFF"\|"SHOP", "level": "ERROR"\|"PANIC", "message", "stack", "page" }`. Tối đa 20 lần mỗi phút |
| `POST` | `/api/shop/orders` | Công khai | Đặt hàng (`voucherCode` tùy chọn), tạo đơn `PENDING` và giữ hàng (`201 Created`) |
| `GET` | `/api/shop/orders/{token}` | Ai có mã theo dõi | Xem đơn |
| `POST` | `/api/shop/orders/{token}/cancel` | Ai có mã theo dõi | Hủy đơn còn `PENDING`, hoàn kho |
| `GET` | `/api/shop/products/{id}/related` | công khai | Mã các sản phẩm hay được mua cùng (180 ngày) |
| `GET` | `/api/shop/products/{id}/reviews` | công khai | 50 đánh giá mới nhất đang hiện |
| `GET`, `POST` | `/api/shop/orders/{token}/reviews` | công khai | Đánh giá của đơn; gửi `{ "productId", "rating", "comment" }`, chỉ khi đơn đã `PAID` và món chưa trả lại. Gửi lại là sửa |
| `GET` | `/api/shop/images/{id}` | công khai | Ảnh sản phẩm (JPEG), trình duyệt giữ một năm |
| `GET` | `/api/shop/account/available` | công khai | `{ "available": true }` khi cửa hàng đã cài email |
| `POST` | `/api/shop/account/code` | công khai | `{ "email" }`: gửi mã đăng nhập 6 số. Trả lời như nhau dù email đã có tài khoản hay chưa |
| `POST` | `/api/shop/account/login` | công khai | `{ "email", "code", "orders": [mã theo dõi] }` → `{ "token", "account" }` |
| `GET`, `PUT`, `DELETE` | `/api/shop/account` | khách đăng nhập | Xem, sửa thông tin giao hàng, xóa tài khoản |
| `GET` | `/api/shop/account/orders`, `/products` | khách đăng nhập | Đơn của tài khoản, và mã sản phẩm từng mua |
| `POST` | `/api/shop/account/logout` | khách đăng nhập | Đăng xuất trên máy này |
| `GET` | `/api/shop/robots.txt`, `/sitemap.xml` | công khai | Caddy đưa `/robots.txt`, `/sitemap.xml` của web khách tới đây |
| `GET`, `POST`, `PUT` | `/api/products/{id}/images` | `ASSISTANT` xem, `MANAGER` sửa | Mã các ảnh; `POST` gửi nguyên file JPEG hoặc PNG; `PUT` gửi thứ tự mới `[3, 1, 2]` |
| `DELETE` | `/api/products/{id}/images/{imageId}` | `MANAGER` | Xóa một ảnh |
| `GET`, `PUT` | `/api/reviews`, `/api/reviews/{id}/hidden` | `MANAGER` | Đánh giá của khách; `{ "hidden": true }` để ẩn |
| `GET` | `/api/shop/services` | công khai | Dịch vụ đặt được trên web, giờ nhận khách |
| `GET` | `/api/shop/services/{id}/slots?date=` | công khai | Các giờ trong ngày, còn chỗ hay không |
| `GET` | `/api/shop/services/rooms?from=&to=` | công khai | Còn phòng khách sạn hay không |
| `GET`, `POST` | `/api/shop/account/pets` | khách đăng nhập | Các bé do tài khoản này tạo; cũng có `PUT`, `DELETE` `/{id}` |
| `GET`, `POST` | `/api/shop/account/appointments` | khách đăng nhập | Lịch hẹn; đặt xong ở trạng thái `PENDING`. Hủy: `POST /{id}/cancel` |
| `GET`, `POST` | `/api/pets?q=&customerId=&due=` | `CASHIER` | Hồ sơ thú cưng; `PUT`, `DELETE` `/{id}`; `/{id}/vaccinations`, `/{id}/food` |
| `GET` | `/api/services`, `/api/services/rooms` | `CASHIER` | Bảng giá và phòng; thêm, sửa, xóa cần `MANAGER` |
| `GET` | `/api/appointments/day?date=`, `/hotel?from=&to=`, `/pending`, `/unpaid`, `/{id}` | `CASHIER` | Lịch theo ngày, khách sạn, chờ xác nhận, chờ tính tiền |
| `POST`, `PUT` | `/api/appointments`, `/{id}` | `CASHIER` | Đặt, đổi lịch. Trùng giờ trả `409`; nhân viên nghỉ hoặc ngoài ca trả `428`, gửi lại kèm `"confirmed": true` |
| `PUT` | `/api/appointments/{id}/status` | `CASHIER` | `PENDING` → `CONFIRMED` → `DOING` → `DONE`; hủy bằng `CANCELLED` kèm `note` |
| `GET`, `PUT` | `/api/appointments/mine?date=`, `/{id}/work` | `ASSISTANT` | Việc của chính mình, không có thông tin liên hệ và giá |
| `GET` | `/api/packing` | `ASSISTANT` | Đơn online đã xác nhận, chưa giao: mã đơn, các món, ai gói lúc nào. Không có thông tin khách và số tiền |
| `PUT`, `DELETE` | `/api/packing/{orderId}` | `ASSISTANT` | Đánh dấu đã gói xong, hoặc bỏ đánh dấu (`204`). `409` nếu đơn không còn ở bước đã xác nhận |
| `GET` | `/api/online-orders` | `CASHIER` | Tối đa 200 đơn online theo `?status=` (`OPEN` là mọi đơn chưa xong), đơn chưa xong cũ nhất lên đầu |
| `GET` | `/api/online-orders/{id}` | `CASHIER` | Chi tiết đơn online theo mã hóa đơn, kèm địa chỉ giao, `items` và tiến độ |
| `PUT` | `/api/online-orders/{id}/shipment` | `CASHIER` | Ghi người giao / hãng vận chuyển và mã vận đơn |
| `POST` | `/api/online-orders/{id}/shipment/refresh` | `CASHIER` | Hỏi hãng vận chuyển ngay. `409` nếu chưa nhập khóa API hoặc hãng chưa có tin |
| `POST` | `/api/online-orders/{id}/updates` | `CASHIER` | Thêm một mốc tiến độ (`201 Created`) |

- **`GET /api/carriers`** *(CASHIER+)*: các hãng tự cập nhật được: `[{ "name": "GHTK", "autoSync": true }]`. `autoSync` là `false` khi chưa nhập khóa API.
- **`POST /api/carriers/ghtk/webhook?hash=<mã bảo mật>`**: GHTK gọi khi đơn đổi trạng thái, nhận JSON hoặc form với `label_id`, `partner_id`, `status_id`, `action_time`, `reason`, `pick_money`, `return_part_package`. Sai mã trả `403`. Tin không khớp đơn nào vẫn trả `200` để GHTK không gửi lại.
- **Request `PUT /api/online-orders/{id}/shipment`:** `{ "carrier": "GHN", "phone": null, "trackingCode": "GHN123", "trackingUrl": "https://..." }`. Chỉ `carrier` là bắt buộc.
- **Request `POST /api/online-orders/{id}/updates`:** `{ "message": "Đã lấy hàng" }`, tối đa 200 ký tự.
- Hai endpoint trên trả về đơn sau khi cập nhật; đơn đã xong hoặc đã hủy trả `409`. Khách xem được các thông tin này.
- **Request `POST /api/shop/orders`:**
  ```json
  {
    "recipientName": "Trần Thị Mai",
    "phone": "0912345678",
    "address": "Hà Đông, Hà Nội",
    "note": "Gọi trước khi giao",
    "paymentMethod": "CASH",
    "expectedTotal": 464000,
    "items": [ { "productId": 1, "quantity": 1 }, { "productId": 2, "quantity": 2 } ]
  }
  ```
  - `paymentMethod`: `CASH` | `QR`, đều thu khi giao hàng.
  - `expectedTotal` *(tùy chọn)*: tổng tiền khách đang thấy, gồm phí giao hàng; khác giá hiện tại thì trả `409`.
  - `trackingToken` *(tùy chọn)*: 32 ký tự base64url ngẫu nhiên do client sinh. Gửi lại cùng mã thì nhận lại đơn cũ. Không gửi thì server tự sinh.
  - `voucherCode` *(tùy chọn)*: mã khuyến mãi. Mã không dùng được thì trả `404` hoặc `409` kèm lý do.
  - Mỗi sản phẩm tối đa 20, mỗi số điện thoại tối đa 3 đơn chờ.
- **Response:** `orderId`, `trackingToken`, `code`, `status`, `recipientName`, `phone`, `address`, `note`, `paymentMethod`, `voucherCode`, `discount`, `shippingFee`, `finalAmount` (đã gồm phí giao, đã trừ giảm giá), `createdAt`, `expiresAt` (lúc đơn chờ sẽ tự hủy, `null` nếu đã xử lý), `cancelReason`, `items`, `history` (`status`, `at` của từng bước), `shipment` (`carrier`, `phone`, `trackingCode`, `trackingUrl`, hoặc `null`), `updates` (`message`, `at`, mới nhất trước), `attention` (việc hãng báo cần nhân viên xử lý, luôn `null` với khách), `packedAt` (lúc gói xong, luôn `null` với khách). Với `/api/online-orders` thì `trackingToken` là `null`, và danh sách không kèm `items`, `history` và `updates`.

---

### 3.11. Tự cập nhật (`/events`)

#### `GET /api/events` *(ASSISTANT+)*
Luồng Server-Sent Events báo dữ liệu vừa đổi ở bất kỳ máy nào. Gửi token trong header `Authorization` như mọi endpoint khác.

```
event:ready
data:

event:change
data:orders,products
```

- `ready`: vừa kết nối xong. `change`: loại dữ liệu vừa đổi (`orders`, `products`), client tự đọc lại qua API tương ứng.
- Server gửi `:ping` mỗi 20 giây, và đóng luồng khi phiên đăng nhập hết hạn hoặc bị thu hồi.

---

### 3.12. Nhật ký và tình trạng hệ thống

- `GET /api/audit?from=&to=&q=` *(MANAGER)*: nhật ký thao tác, mặc định 7 ngày gần nhất, tối đa 500 dòng: `[{ "at", "username", "action", "target", "detail" }]`.
- `GET /api/health` *(Công khai)*: `{ "status": "ok" }` khi backend và database hoạt động.

---

## 4. Ví dụ test nhanh bằng PowerShell

```powershell
# 1. Đăng nhập lấy token
$login = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/auth/login `
  -ContentType "application/json" `
  -Body '{"username":"<tên đăng nhập>","password":"<mật khẩu>"}'
$headers = @{ Authorization = "Bearer $($login.token)" }

# 2. Lấy danh sách sản phẩm
Invoke-RestMethod -Uri http://localhost:8080/api/products -Headers $headers

# 3. Xem báo cáo doanh thu
Invoke-RestMethod -Uri "http://localhost:8080/api/reports/sales?from=2026-12-01&to=2026-12-31" -Headers $headers
```
