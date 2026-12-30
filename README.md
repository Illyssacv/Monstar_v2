# Mon Staring – Quản lý Pet Shop

Backend REST API viết bằng **Spring Boot** + PostgreSQL, dùng chung cho ba giao diện chạy độc lập: web nhân viên (React), web bán hàng cho khách (React) và app JavaFX cho máy ở quầy.

```
Web nhân viên (frontend/)  ──HTTP + Bearer──────┐
App JavaFX (desktop/)      ──HTTP + Bearer──────┼──►  Spring Boot :8080/api  ──JDBC (HikariCP)──►  PostgreSQL pet_shop_db
Web khách (storefront/)    ──HTTP, công khai────┘      (backend/)
```

Web nhân viên có đủ mọi màn hình của app JavaFX, thêm **Đơn online**, **Khuyến mãi**, **Nhật ký**, phiếu nhập kho và xuất Excel, nên chỉ dùng web cũng được.

**Tài liệu:** [API](docs/API.md) · [Database](docs/DATABASE.md)

Cả ba giao diện có chế độ sáng và tối, đổi bằng nút mặt trời / mặt trăng. Web theo cài đặt của máy cho tới khi bạn chọn; app JavaFX mặc định sáng.

> 🔑 **Database, tài khoản quản trị, sao lưu và khóa bí mật:** xem [tài liệu nội bộ](https://claude.ai/artifact/UWxxDygh1gGVMZEzZo3y8T). Không ghi mật khẩu vào repo này.

## 1. Cài đặt & chạy

### Cách 1 – Docker (cả hệ thống bằng một lệnh)

Chỉ cần [Docker](https://docs.docker.com/get-docker/). Chép `.env.example` thành `.env`, đặt `DB_PASSWORD`, rồi:

```bash
docker compose up -d --build
```

- Web nhân viên: <http://localhost:8081> · Web khách: <http://localhost:8082>
- App JavaFX trỏ tới `http://<máy chủ>:8081/api`

**Chạy thật với tên miền:** trỏ hai tên miền về máy chủ, mở cổng 80 và 443, đặt `STAFF_DOMAIN`, `SHOP_DOMAIN` trong `.env`. Caddy tự xin và gia hạn chứng chỉ HTTPS.

```bash
docker compose -f compose.yaml -f compose.prod.yaml up -d --build
```

Tên miền của web khách chỉ mở API công khai; đăng nhập và chức năng nhân viên chỉ có ở tên miền nhân viên. Database không mở cổng ra ngoài và được sao lưu mỗi ngày vào thư mục `backups/`.

### Cách 2 – Chạy từng phần để lập trình

**Yêu cầu:** JDK 21+, PostgreSQL 14+, Node.js 22+. Maven không cần cài (dùng `mvnw`).

Tạo một database trống và cấu hình kết nối theo [tài liệu nội bộ](https://claude.ai/artifact/UWxxDygh1gGVMZEzZo3y8T), rồi chạy backend (để cửa sổ này mở):

```powershell
.\mvnw.cmd -pl backend -am spring-boot:run
```

Hoặc trong IntelliJ: Run `BackendApplication`. Backend tự tạo và nâng cấp bảng (Flyway), thấy dòng `Started BackendApplication` là xong. Muốn có dữ liệu mẫu để thử thì đặt `$env:DEMO_DATA = "true"` trước lần chạy đầu. Sau đó mở giao diện muốn dùng ở cửa sổ khác.

Mọi key trong `application.properties` đều ghi đè được bằng biến môi trường: `db.password` → `DB_PASSWORD`, `server.port` → `SERVER_PORT`, …

### Chạy web nhân viên (React)

Backend phải đang chạy ở port 8080.

```powershell
cd frontend
```

```powershell
npm install
```

```powershell
npm run dev
```

Mở <http://localhost:5173>, đăng nhập. Vite tự chuyển tiếp `/api` sang `http://localhost:8080`; backend ở địa chỉ khác thì đặt `API_PROXY_TARGET` (xem `frontend/.env.example`).

`npm run typecheck` kiểm tra kiểu dữ liệu. `npm run build` cũng kiểm tra kiểu trước, rồi tạo bản tĩnh trong `frontend/dist`. Khi triển khai, cho web server trả `index.html` với mọi đường dẫn không phải file, và chọn một trong hai:

- Cùng origin: reverse proxy `/api` tới backend.
- Khác origin: build với `VITE_API_BASE_URL=https://<backend>/api` và thêm origin của web vào `cors.allowed-origins`.

### Chạy app JavaFX

```powershell
.\mvnw.cmd -pl desktop -am javafx:run
```

Hoặc trong IntelliJ: Run `Launcher`. App chỉ là client, không còn tự bật server. Backend ở máy khác thì sửa `api.base-url` trong `desktop/src/main/resources/application.properties`, đặt biến môi trường `API_BASE_URL`, hoặc đổi ngay trên màn đăng nhập.

### Cài đặt cửa hàng: tài khoản nhận tiền, máy in, điểm thưởng

Đặt trong `.env` (Docker) hoặc biến môi trường, rồi khởi động lại backend:

| Biến | Ý nghĩa |
|---|---|
| `VIETQR_BANK`, `VIETQR_ACCOUNT_NUMBER`, `VIETQR_ACCOUNT_NAME` | Tài khoản nhận tiền. Ngân hàng ghi tên (`Vietcombank`, `MBBank`...) hoặc 6 số BIN. Để trống thì không hiện mã QR |
| `SHOP_NAME`, `SHOP_ADDRESS`, `SHOP_PHONE` | In ở đầu hóa đơn |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | Email gửi mã đăng nhập cho khách, và gửi thêm mã vào ca cho nhân viên. Gmail: `smtp.gmail.com`, cổng `587`, mật khẩu là "mật khẩu ứng dụng". Trống `MAIL_HOST` thì khách không đăng nhập được, mã vào ca chỉ nằm trong hộp thư |
| `SHOP_URL` | Địa chỉ công khai của web khách, để tạo sitemap |
| `ATTENDANCE_GRACE_MINUTES` | Trễ hoặc về sớm không quá số phút này thì bỏ qua (mặc định `5`) |
| `RECEIPT_WIDTH_MM` | Khổ giấy máy in nhiệt: `80` (mặc định) hoặc `58` |
| `SHOP_SHIPPING_FEE`, `SHOP_FREE_SHIPPING_FROM` | Phí giao đồng giá, và tiền hàng được miễn phí giao |
| `LOYALTY_POINT_VALUE`, `LOYALTY_TIERS` | Một điểm đổi được bao nhiêu đồng, và các hạng thành viên. Xem [Khách hàng thân thiết](#khách-hàng-thân-thiết) |

**Cài xong hãy tự quét thử một mã với số tiền nhỏ** để chắc tiền vào đúng tài khoản.

- **Web:** bấm **In hóa đơn**, chọn máy in nhiệt trong hộp thoại của trình duyệt, tỷ lệ 100%, tắt đầu trang và chân trang.
- **App JavaFX:** in thẳng ra máy in mặc định của máy tính, nên đặt máy in nhiệt làm mặc định. Trên Linux cần gói `cups-bsd`; thiếu gói này Java báo đã in nhưng không có gì ra.

### Chạy web bán hàng cho khách

Cũng cần backend ở port 8080.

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

Backend giới hạn số lượt theo IP bằng cửa sổ trượt (sliding window), chỉnh trong `application.properties` của backend:

| Cấu hình | Mặc định | Giới hạn |
|---|---|---|
| `rate-limit.login` | `10/900` | 10 lần đăng nhập sai trong 15 phút |
| `rate-limit.attendance-code` | `5/900` | Mỗi nhân viên xin 5 mã vào ca trong 15 phút |
| `rate-limit.shop-orders` | `5/600` | 5 đơn hàng trong 10 phút |
| `rate-limit.shop-code`, `rate-limit.shop-code-ip` | `5/900`, `10/900` | Mã đăng nhập của khách: theo email, và theo IP |
| `rate-limit.shop-images` | `600/60` | Ảnh sản phẩm, đếm riêng với các request khác |
| `rate-limit.shop` | `120/60` | 120 request bất kỳ của web khách trong 1 phút |
| `rate-limit.client-logs` | `20/60` | 20 lỗi trình duyệt gửi về trong 1 phút |

Triển khai bằng Docker thì Caddy đã lo sẵn phần này. Tự dựng reverse proxy khác thì phải dùng HTTPS và gửi `X-Forwarded-For` (nginx: `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;`), nếu không mọi khách bị tính chung một IP. Proxy ở máy khác thì thêm IP của nó vào `rate-limit.trusted-proxies`.

## 2. Cấu trúc code

```
pom.xml              project Maven gồm 3 module: shared, backend, desktop
compose.yaml         chạy cả hệ thống bằng Docker; compose.prod.yaml thêm tên miền và HTTPS
deploy/              Caddyfile, Dockerfile của web, sao lưu / khôi phục, kiểm tra cả hệ thống
.github/workflows/   CI: test, lint, build và chạy thử Docker cho mỗi pull request
docs/                API.md, DATABASE.md (các bảng và sơ đồ quan hệ)
shared/              ── model/ (dữ liệu trả về), dto/ (body request), log/ (logger 5 tầng), backend và app JavaFX cùng dùng
backend/             ── REST API (Spring Boot), package com.monstaring
  BackendApplication   điểm khởi động
  config/              SecurityConfig (endpoint nào công khai, CORS), WebConfig
  carrier/             kết nối GHTK, TrackingMore (Shopee Express)
  loyalty/ payment/    luật điểm và hạng thành viên, mã VietQR
  controller/          @RestController: nhận request, kiểm tra quyền, gọi service
  service/             nghiệp vụ + validate + transaction
  dao/                 SQL thuần qua JDBC
  http/                lỗi → JSON, giới hạn số lượt theo IP
  live/                báo "dữ liệu vừa đổi" cho các máy đang mở (SSE)
  security/ db/ util/  token, băm mật khẩu, chạy transaction
  resources/db/migration/     V1, V2... nâng cấp database, Flyway tự chạy khi khởi động
  resources/static/swagger/   openapi.yaml + Swagger UI tại /swagger/
desktop/             ── APP JAVAFX, package com.example.demofx
  Launcher, HelloApplication   khởi động app, đổi màn Login ↔ MainShell
  api/                 ApiClient (HttpClient + Bearer), FxAsync (chạy nền), LiveUpdates (nhận SSE), SessionContext
  ui/                  LoginView, MainShell (sidebar theo quyền), các màn hình *View, in hóa đơn
frontend/src/        ── WEB NHÂN VIÊN (React + TypeScript + Vite)
  screens.ts           khai báo màn hình: đường dẫn, nhãn menu, quyền tối thiểu
  api/                 types.ts (kiểu dữ liệu API), client.ts (fetch + Bearer, xử lý 401), useApi.ts (GET + tải lại), live.ts (nhận SSE)
  auth/                phiên đăng nhập, thứ bậc vai trò
  components/          AppShell (sidebar theo quyền), DataTable, Dialog, thông báo, biểu đồ
  pages/               các màn hình *Page, tương ứng *View bên JavaFX
  lib/                 định dạng tiền, ngày; công thức xem trước giảm giá, hoàn tiền (backend luôn tính lại)
storefront/src/      ── WEB KHÁCH HÀNG (React + TypeScript + Vite): sản phẩm, giỏ hàng, đặt hàng, theo dõi đơn
```

Phân lớp backend: **Controller → Service → DAO → PostgreSQL**. Controller không chứa SQL, DAO không chứa nghiệp vụ.

## 3. Các luồng chính

### Giao diện sáng / tối

Màu nằm hết trong các biến ở đầu `styles.css` của mỗi giao diện (`frontend`, `storefront`, `desktop`), cùng tên. `frontend` và `desktop` cùng giá trị; web khách có kiểu riêng: nền phẳng, tranh nét mực, thẻ màu phấn, đường kẻ thay cho đổ bóng. Thành phần mới chỉ dùng biến, không viết mã màu trực tiếp, thì tự đúng ở cả hai chế độ. Chữ nhỏ màu nhấn dùng `--accent-text-small` để đủ tương phản trên nền sáng.

Sản phẩm chưa có ảnh thì web khách hiện hình minh họa chọn theo tên và danh mục, xem `storefront/src/components/ProductArt.tsx`. Nhãn **Bán chạy** tính từ số bán thật: tối đa 4 món bán nhiều nhất trong 30 ngày, từ 5 sản phẩm trở lên.

### Điện thoại và máy tính bảng

Hai web dùng được từ khổ 320px. Trên web nhân viên, bảng tự thành thẻ khi màn hình hẹp hơn 700px: `DataTable` lấy tên cột làm nhãn, cột đầu làm tiêu đề, nên đặt cột dễ nhận ra nhất lên đầu. Màn hình cảm ứng có nút lớn hơn và ô nhập 16px (nhỏ hơn thì iPhone, iPad tự phóng to). App JavaFX chỉ dành cho máy tính.

### Đăng nhập & phân quyền

1. Client gửi `POST /api/auth/login {username, password}`.
2. `AuthService` tìm nhân viên, so mật khẩu bằng **Argon2id**, rồi chặn tài khoản không `ACTIVE` (`403`).
3. Tạo token ngẫu nhiên 256-bit lưu trong `SessionStore` (RAM, hết hạn sau `session.timeout-minutes` không hoạt động).
4. Client lưu token, mọi request sau gắn `Authorization: Bearer <token>`.
5. `TokenFilter` đổi token thành người đang đăng nhập, `@PreAuthorize` trên controller kiểm tra quyền tối thiểu. Thứ bậc: **MANAGER ⊇ CASHIER ⊇ ASSISTANT**.
6. Nhận `401` ⇒ client tự quay về màn đăng nhập.
7. Mật khẩu do quản lý đặt chỉ là tạm: lần đăng nhập đầu phải đổi, trước đó mọi chức năng khác trả `403`.

### Nhật ký thao tác

Hủy / xóa hóa đơn, trả hàng, thêm / sửa / xóa sản phẩm (kèm giá cũ → mới), nhập và chỉnh kho, sửa lô hàng, mã khuyến mãi và thay đổi tài khoản được ghi vào `audit_log` trong cùng transaction với thao tác đó. Quản lý xem ở **Nhật ký** trên web nhân viên; API không có cách sửa hay xóa.

### Bán hàng (POS checkout) – một transaction

1. Thu ngân quét barcode/chọn sản phẩm → giỏ hàng, chọn khách, mã khuyến mãi, điểm, giảm giá, phương thức CASH/QR/CARD.
2. `POST /api/orders/checkout`.
3. `OrderService.checkout` trong **một transaction**:
   1. Trừ kho từng sản phẩm bằng `UPDATE … WHERE stock_quantity >= qty` — thiếu hàng ⇒ rollback toàn bộ.
   2. Ghi `orders` + `order_details`.
   3. Ghi `inventory_transactions` loại `SALE`, trừ điểm đã đổi, cộng điểm mới cho khách.
4. Client gửi kèm `requestId`. Mạng rớt rồi bấm lại thì backend nhận ra mã cũ và trả hóa đơn đã tạo, không bán hai lần.
5. Hủy hóa đơn (`PUT /api/orders/{id}/status`) ⇒ hoàn kho, ghi phiếu `ADJUST`.
6. Trả vài món (`POST /api/orders/{id}/returns`) ⇒ hoàn kho, hoàn tiền, trừ điểm cho đúng các món đó. Giảm giá chia theo giá trị hàng.

### Khách hàng thân thiết

- **Tích điểm:** mỗi 10.000 đ tiền hàng thực trả được 1 điểm, nhân hệ số của hạng khách đang có lúc mua. Đơn online được tích khi hoàn tất.
- **Đổi điểm:** 1 điểm = 100 đ (`loyalty.point-value`, `0` là tắt), dùng theo bội số 10 điểm để tiền giảm chẵn nghìn. Chỉ đổi ở quầy, vì số điện thoại khách nhập trên web chưa được xác minh.
- **Hạng:** tính lại mỗi lần từ tổng tiền hàng khách đã thực trả, nên trả hàng hoặc hủy hóa đơn thì hạng tự đổi theo.

  | Hạng (`loyalty.tiers`) | Tổng chi tiêu từ | Hệ số điểm |
  |---|---|---|
  | Thành viên | 0 đ | × 1 |
  | Bạc | 2.000.000 đ | × 1,2 |
  | Vàng | 5.000.000 đ | × 1,5 |
  | Kim cương | 15.000.000 đ | × 2 |

- **Hủy hóa đơn** trả lại đúng số điểm đã đổi và thu lại điểm đã tích. **Trả vài món** thì cả hai chia theo giá trị hàng trả.
- Điểm không bao giờ âm: khách đã tiêu hết điểm rồi mới trả hàng thì chỉ thu lại được phần còn. Mọi thay đổi nằm trong `point_entries`, xem ở nút **Lịch sử** của màn hình Khách hàng.

### Mã khuyến mãi và giá giảm

- **Mã khuyến mãi:** quản lý tạo ở **Khuyến mãi** trên web nhân viên: giảm theo % (làm tròn xuống 1.000 đ, chặn mức tối đa) hoặc số tiền cố định, kèm thời hạn, đơn tối thiểu, tổng số lượt và số lượt mỗi khách. Mã dùng được cả ở quầy và web khách, mỗi đơn một mã, cộng được với điểm và ô giảm giá.
- Số lượt đếm từ các đơn chưa hủy, nên hủy đơn là trả lại lượt. Backend khóa mã trong lúc bán nên hai đơn cùng lúc không vượt giới hạn.
- **Giá giảm:** đặt trong form sản phẩm, có thể kèm ngày kết thúc. Hết ngày đó giá tự về như cũ. Web khách hiện giá gốc gạch ngang và số % giảm.

### Chuyển khoản VietQR

Backend tự tạo mã VietQR có sẵn số tiền và mã hóa đơn, không gọi dịch vụ ngoài. Chọn **Chuyển khoản QR** rồi bấm **Thanh toán** thì mã hiện ra; thu ngân xem tiền đã vào tài khoản mới bấm **Đã nhận tiền**, lúc đó hóa đơn mới được ghi. Hệ thống **không tự biết** tiền đã về.

### Ca thu ngân

Mỗi người có một ca riêng, mở ở màn hình **Ca thu ngân**. Tiền mặt bán hàng, hoàn hàng và đơn cửa hàng tự giao được cộng trừ vào ca của người thao tác, trong cùng transaction với hóa đơn. Đơn có mã vận đơn thì không tính, vì hãng vận chuyển thu hộ rồi chuyển khoản. Chưa mở ca vẫn bán được nhưng tiền lúc đó không được đối chiếu.

### Đặt hàng online

1. Khách gửi `POST /api/shop/orders` từ `storefront/` (không đăng nhập). Trong **một transaction**: trừ kho để giữ hàng, tạo đơn `PENDING`, lưu thông tin giao hàng vào `online_orders`.
2. Khách nhận link chứa mã theo dõi ngẫu nhiên để xem đơn, và tự hủy được khi đơn còn `PENDING`.
3. Nhân viên xử lý ở **Đơn online** (web nhân viên) hoặc **Hóa đơn** (app JavaFX) theo từng bước:

   | Trạng thái | Ý nghĩa | Bước tiếp theo |
   |---|---|---|
   | `PENDING` | Chờ xác nhận | Gọi khách rồi bấm **Xác nhận đơn** |
   | `CONFIRMED` | Đã xác nhận, đang chuẩn bị hàng | **Bắt đầu giao** |
   | `SHIPPING` | Đang giao, cập nhật được tiến độ | **Đã giao, đã thu tiền** |
   | `PAID` | Hoàn tất, cộng điểm | |
   | `CANCELLED` | Đã hủy, hoàn kho | |

   Đơn chỉ đi tới, không quay lại. Nhân viên hủy được ở mọi bước và phải chọn lý do; khách xem được lý do này. Giờ của từng bước lưu trong `online_order_history`.

   Giữa hai bước xác nhận và giao, màn hình **Đóng gói** (web nhân viên) hiện các món cần lấy, tích đủ thì bấm **Đã gói xong**. Màn hình này không có thông tin khách nên mọi nhân viên mở được; ghi chú của khách cũng không hiện, vì khách hay ghi số điện thoại vào đó. Đánh dấu gói xong không đổi trạng thái đơn, và chưa đánh dấu vẫn giao được.

   Khi bắt đầu giao, nhân viên ghi người giao hoặc hãng vận chuyển, kèm mã và link vận đơn nếu có. Trong lúc giao, nhân viên thêm các mốc ("Đã lấy hàng", "Chưa gặp được bạn, cửa hàng sẽ giao lại"...). Khách thấy tất cả trên trang đơn hàng. Nút **Nhắn Zalo** trên web nhân viên soạn sẵn tin nhắn, sao chép và mở khung chat Zalo với số của khách để dán vào.
4. Đơn chưa xác nhận quá `orders.pending-expire-hours` giờ (mặc định 72) thì `PendingOrderCleaner` tự hủy và trả hàng về kho. Đã xác nhận thì không bao giờ tự hủy. Đặt `0` để tắt.
5. Web khách sinh sẵn mã theo dõi, nên gửi lại do mạng rớt vẫn chỉ ra một đơn.
6. Phí giao đồng giá `shop.shipping-fee` (mặc định 25.000 đ), miễn phí khi tiền hàng từ `shop.free-shipping-from` (mặc định 500.000 đ, `0` là không miễn). Phí nằm trong thành tiền và doanh thu, nhưng không được tính điểm.
7. Khi đơn đổi trạng thái, web khách báo ngay trong trang và trên "Đơn của tôi". Khách bật thông báo thì trình duyệt máy tính báo cả khi đang ở tab khác (cần HTTPS, và còn mở một tab của cửa hàng).

"Đơn online" là tài khoản hệ thống `online-shop` đã khóa, không đăng nhập được.

### Tài khoản khách trên web

Không bắt buộc, khách vẫn đặt hàng được như thường. Khách nhập email, nhận mã 6 số để vào, không có mật khẩu; email mới thì tự có tài khoản. Cần cài `MAIL_HOST`, chưa cài thì web ẩn chỗ đăng nhập.

- Đơn đặt lúc đã đăng nhập, cùng các đơn đang lưu trên trình duyệt lúc đăng nhập, gắn vào tài khoản và xem được ở mọi thiết bị. Đơn đã thuộc tài khoản khác thì không chuyển.
- **Không tìm đơn theo số điện thoại**, vì số khách tự khai chưa được xác minh. Cũng vì vậy web chưa hiện điểm và hạng thành viên. Muốn có thì cần xác minh số bằng SMS (có phí).
- Phiên giữ 60 ngày từ lần dùng cuối, nằm trong database nên khởi động lại backend không mất. Token của khách không mở được API của nhân viên.
- Đăng xuất thì xóa luôn danh sách đơn trên trình duyệt đó. Xóa tài khoản thì đơn vẫn còn, xem bằng link của đơn.

### Ảnh, đánh giá và tìm kiếm Google

- **Ảnh sản phẩm:** quản lý tải lên ở màn hình **Sản phẩm**, tối đa 6 ảnh. Trình duyệt thu nhỏ trước, backend giải mã rồi ghi lại thành JPEG cạnh dài 1200 điểm, nên file giả ảnh bị loại và vị trí chụp trong ảnh điện thoại không lộ ra. Ảnh nằm trong database nên bản sao lưu có luôn ảnh. Link ảnh dán tay vẫn dùng được, hiện sau ảnh tải lên.
- **Đánh giá:** chỉ viết được từ trang đơn đã giao xong, mỗi món một đánh giá, sửa lại được. Web chỉ hiện tên gọi ("An"), không có họ. Quản lý nhận thư khi có đánh giá mới và ẩn được ở màn hình **Đánh giá**; đánh giá ẩn không tính vào điểm.
- **Gợi ý:** trang sản phẩm hiện món hay mua cùng trong 180 ngày, chưa đủ thì thêm món cùng danh mục.
- **Google:** mỗi sản phẩm có tiêu đề, mô tả và dữ liệu có cấu trúc riêng. `/sitemap.xml` cần `SHOP_URL`, bản chạy thật (`compose.prod.yaml`) tự đặt từ `SHOP_DOMAIN`. Web khách vẽ bằng JavaScript: Google đọc được, còn Zalo và Facebook khi chia sẻ link sản phẩm chỉ hiện tên cửa hàng.

### Tự cập nhật từ hãng vận chuyển

Khi giao đơn, nhân viên chọn hãng và nhập mã vận đơn. Sau đó `CarrierSync` tự ghi mốc tiến độ cho khách và chuyển trạng thái đơn:

| Hãng báo | Đơn online |
|---|---|
| Đã lấy hàng, đang vận chuyển, đang giao, hẹn giao lại | Chuyển sang Đang giao, thêm mốc tiến độ |
| Đã giao, tiền thu hộ khớp với đơn | Tự hoàn tất: tính doanh thu, cộng điểm. Tắt bằng `delivery.auto-complete=false` |
| Đã giao một phần, hoặc tiền thu hộ khác với đơn | Hiện **Cần xử lý**, nhân viên kiểm tra rồi tự hoàn tất |
| Shipper báo tạm (đã lấy, đã giao...) | Chỉ thêm mốc tiến độ, không đổi trạng thái vì có thể được sửa lại |
| Không giao được, đang trả hàng, đã trả hàng, hủy vận đơn | Hiện **Cần xử lý** cho nhân viên. Không tự hủy, vì phải nhận lại hàng rồi mới cộng kho |

| Hãng | Cách kết nối | Cần có |
|---|---|---|
| GHTK | API và webhook chính thức của GHTK | `GHTK_TOKEN` (trang quản lý shop GHTK) |
| Shopee Express | Qua [TrackingMore](https://www.trackingmore.com), dịch vụ tra vận đơn có tính phí. SPX chỉ cấp API riêng cho từng shop | `TRACKINGMORE_API_KEY` |

Khóa là bí mật nên đặt bằng biến môi trường, không ghi vào file được commit:

```powershell
$env:GHTK_TOKEN = "<token GHTK>"
```

Có khóa là backend tự hỏi hãng mỗi `delivery.poll-minutes` phút (mặc định 10), chạy được cả trên máy cá nhân. Muốn cập nhật tức thì từ GHTK thì cần thêm tên miền có HTTPS:

1. Đặt `GHTK_WEBHOOK_SECRET` là một chuỗi ngẫu nhiên từ 16 ký tự.
2. Đăng ký với GHTK đường dẫn `https://<tên miền>/api/carriers/ghtk/webhook?hash=<chuỗi đó>`.

Hãng khác có trên TrackingMore thì thêm vào `trackingmore.couriers` theo dạng `Tên hãng=mã`, cách nhau dấu phẩy.

### Tự cập nhật giữa các máy

1. Web nhân viên và app JavaFX giữ một kết nối `GET /api/events` (Server-Sent Events) suốt phiên đăng nhập.
2. Service nào vừa đổi dữ liệu thì gọi `LiveUpdates.publish(...)` sau khi commit. Tin chỉ có tên loại dữ liệu (`orders`, `products`).
3. Màn hình đang mở tự đọc lại qua API thường. Mất kết nối thì client tự nối lại và tải lại hết.
4. Web khách không giữ kết nối: trang đơn chờ hỏi lại mỗi 15 giây, danh sách sản phẩm mỗi 60 giây, chỉ khi tab đang mở.

Các kết nối nằm trong RAM nên chỉ chạy **một** tiến trình backend. nginx cần `proxy_read_timeout` trên 20 giây cho `/api/events` (mặc định 60 giây là đủ).

### Kho hàng

- **Lô hàng:** mỗi lần nhập một sản phẩm tạo một lô (`stock_batches`) có giá nhập, hạn sử dụng và số lô. Tồn kho của sản phẩm luôn bằng tổng các lô; database tự kiểm tra lúc commit và từ chối nếu lệch. Trong code, chỉ `Stock` được đổi tồn kho.
- **Phiếu nhập:** nhiều sản phẩm một lần, quét được barcode. Phiếu sai thì quản lý hủy được khi chưa bán hay xuất món nào của phiếu.
- **Thứ tự bán:** lô gần hết hạn ra trước. Lô đã hết hạn không bán được ở quầy lẫn trên web khách, cho tới khi xuất bỏ. Hạn sử dụng là ngày cuối còn bán được.
- **Trả hàng, hủy hóa đơn:** hàng về đúng lô đã lấy.
- **Cảnh báo:** hàng hết hạn trong 30 ngày tới, và hàng sắp hết theo mức riêng của từng sản phẩm (**Báo sắp hết khi còn**, mặc định 10).
- Hệ thống chọn lô theo hạn sử dụng, không biết khách cầm gói nào trên kệ. Muốn số liệu đúng thì xếp hàng gần hết hạn ra trước.
- Giá nhập chỉ quản lý xem được. Sửa sản phẩm dùng optimistic lock qua cột `version` (bán hàng không làm đổi `version`).

### Lãi gộp

Lãi gộp = tiền hàng thực thu (đã trừ giảm giá, điểm và hàng trả, không gồm phí giao) − giá nhập của đúng các lô đã bán. Giá nhập được chép vào hóa đơn lúc bán (`order_batches.unit_cost`), nên sửa giá của lô sau đó không làm đổi lãi cũ. Món không rõ giá nhập (hàng có từ trước khi nâng cấp) được đếm riêng và không tính vào lãi. Hàng xuất bỏ chưa tính vào báo cáo này.

Quản lý xem ở **Báo cáo** và tải về file Excel gồm ba trang: tổng quan, theo ngày, theo sản phẩm.

### Log

Backend, app JavaFX và hai web dùng chung 5 tầng. Chọn tầng theo việc người đọc log phải làm:

| Tầng | Khi nào dùng | Ví dụ |
|---|---|---|
| `debug` | Chi tiết để dò lỗi, bình thường tắt | Từng request, lý do từ chối, transaction bị hủy |
| `info` | Việc đáng ghi lại, mọi thứ bình thường | Đăng nhập, bán hóa đơn, nhập kho |
| `warn` | Bất thường nhưng hệ thống tự xử lý được | Đăng nhập sai, request chậm quá 3 giây, hãng vận chuyển chưa trả lời |
| `error` | Một thao tác thất bại, cần có người xem | Lỗi máy chủ, máy in không nhận hóa đơn, lỗi JavaScript |
| `panic` | Hệ thống ngừng phục vụ được hoặc dữ liệu có thể sai, **cần xử lý ngay** | Mất database, kho lệch với lô hàng, giao diện không vẽ được |

`panic` chỉ ghi log, không tự tắt chương trình.

| Nơi ghi | Xem ở đâu |
|---|---|
| Backend, và lỗi của hai web gửi về | Docker: lệnh bên dưới. Chạy tay: `logs/backend.log` (`LOG_DIR`) |
| App JavaFX | `.monstaring/logs/app.log` trong thư mục người dùng |
| Ai đã sửa, hủy, xóa gì | Màn hình **Nhật ký**, lưu trong database |

```bash
docker compose exec backend grep -E "ERROR|PANIC" /logs/backend.log
```

- Mỗi request có một mã 8 ký tự. Người dùng gặp "Lỗi máy chủ, mã lỗi `21389912`" thì tìm mã đó trong log là ra đúng chỗ.
- Backend giữ file 14 ngày, tối đa 500 MB; app JavaFX tối đa 50 MB. Log màn hình của mỗi container Docker tối đa 50 MB.
- Cần dò lỗi thì tạm đặt `LOG_LEVEL=DEBUG` rồi khởi động lại.
- Trong code: `Log.of(TenLop.class)` (module `shared`) hoặc `logger` (`src/lib/logger.ts`), không dùng `System.out`, `console` hay SLF4J trực tiếp. Truyền giá trị qua `{}`. Không ghi mật khẩu, token, tên, số điện thoại hay địa chỉ của khách.

### Bảo mật web

- **SQL injection:** mọi giá trị đi vào câu SQL qua tham số của `PreparedStatement`. Đừng nối chuỗi người dùng nhập vào SQL.
- **XSS:** React tự escape mọi chữ hiển thị, code không chèn HTML thô, link vận đơn chỉ nhận `http(s)`. Lớp thứ hai là CSP trong `deploy/Caddyfile`: trình duyệt chỉ chạy script của chính web, nên đừng viết `<script>` thẳng trong `index.html`.
- **CORS:** mặc định khi chạy Docker không mở cho origin nào, vì hai web gọi API qua cùng địa chỉ. `compose.prod.yaml` tự thêm hai tên miền HTTPS của cửa hàng. Đặt proxy HTTPS riêng ở phía trước thì khai địa chỉ web vào `CORS_ALLOWED_ORIGINS`, nếu không đăng nhập sẽ báo `Invalid CORS request`.
- **CSRF:** token nằm trong header, không dùng cookie.

### Chấm công

Nhân viên chọn tên, bấm **Gửi mã**, rồi nhập mã 6 số để vào ca. Mã nằm trong **Hộp thư** trên web của chính nhân viên đó (mở được bằng điện thoại), và gửi thêm qua email nếu đã cài `MAIL_HOST` và nhân viên có email. Mã dùng một lần trong 5 phút, sai 5 lần thì bị hủy. Tự ra ca bằng tài khoản của mình thì không cần mã. Không đăng nhập được thì quản lý bấm **Ghi công tay**.

- **Giờ công** chỉ tính phần nằm trong ca đã phân. Đến sớm, ở lại muộn, nghỉ giữa hai ca đều không tính. Ngày không có lịch ghi riêng ở cột **Ngoài lịch**.
- **Đi trễ, về sớm** chỉ tính khi quá `ATTENDANCE_GRACE_MINUTES` phút, so với đầu ca đầu và cuối ca cuối mà nhân viên có mặt.
- **Quên ra ca** thì ngày đó 0 giờ và bị đánh dấu, tới khi quản lý sửa. **Vắng** là có ca đã qua, không có mặt, không có đơn nghỉ được duyệt.
- Bảng công tính lại từ dữ liệu gốc mỗi lần xem, nên sửa chấm công, lịch hay đơn nghỉ của tháng cũ thì bảng tháng đó đổi theo. Trả lương xong nên giữ file Excel.
- Mã vào ca và số lần xin mã nằm trong RAM. Muốn gửi qua SMS thì viết thêm một lớp `CodeSender`.
- Nghỉ phép tính theo ngày trọn. Duyệt đơn không tự xóa hay tự chuyển các ca đã phân: ca từ hôm nay trở đi hiện ở mục **Ca cần người thay** (tab **Nghỉ phép**) để quản lý bấm **Xếp thay**, hai bên đều nhận thư.
- **Gợi ý người thay:** đủ vai trò, chung ít nhất một bộ phận với người nghỉ, không nghỉ hay xin nghỉ hôm đó. Rảnh cả ngày lên trước, rồi tới người ít ca trong tuần. Chọn người khác vẫn được.
- App JavaFX chỉ có vào ca, ra ca, phân ca. Nghỉ phép, bảng công và sửa giờ công làm trên web.

### Hộp thư

Mỗi nhân viên có một hộp thư riêng trên web, thư mới hiện ngay không cần tải lại trang.

| Ai nhận | Khi nào |
|---|---|
| Thu ngân, quản lý | Có đơn online mới, khách tự hủy đơn |
| Quản lý | Có đơn xin nghỉ (kèm ca sẽ trống và gợi ý người thay), duyệt nghỉ xong mà còn ca trống, chốt ca lệch tiền, báo cáo của ngày hôm trước (từ 6 giờ sáng) |
| Bộ phận giao hàng | Đơn đã gói xong, đang gói lại, hoặc đã gói hay đang giao mà bị hủy |
| Bộ phận đóng gói | Đơn online được xác nhận (kèm danh sách món), đơn đã xác nhận bị hủy |
| Bộ phận kiểm kho | Mỗi sáng nếu có hàng sắp hết, hết hạn hoặc còn dưới 30 ngày |
| Người được chọn, hoặc mọi nhân viên | Quản lý bấm **Tạo thông báo** trong Hộp thư. Các dòng khác đều tự gửi |
| Nhân viên liên quan | Đơn nghỉ được duyệt, từ chối hoặc bị hủy; được phân ca hoặc bị xóa ca; quản lý sửa giờ công |

- **Vai trò** quyết định dùng được màn hình nào. **Bộ phận** (Bán hàng, Đơn online, Đóng gói, Kiểm kho, Giao hàng) chỉ dùng để chia việc và lọc người nhận, không cấp thêm quyền; đặt ở màn hình **Nhân viên**, một người có thể thuộc nhiều bộ phận.
- Thêm bộ phận: thêm vào `Department.java`, `DEPARTMENT_LABELS` trong `labels.ts` và `CHECK` của cột `departments`.
- Thêm loại thư mới: gọi `InboxService.toRole`, `toDepartment` hoặc `toEmployee` trong transaction của việc đó, rồi `live.publish(Topic.INBOX)` sau khi commit. Loại mới phải thêm vào `CHECK` của cột `kind`.
- Đừng ghi tên, số điện thoại hay địa chỉ khách vào thư. Mã vào ca không lưu vào database.
- Thư tự xóa sau 90 ngày. App JavaFX chưa có hộp thư.

## 4. Danh sách API & Swagger

**Swagger UI:** khi backend chạy, mở <http://localhost:8080/swagger/> (cần internet để tải giao diện Swagger từ CDN).

1. Mở `POST /auth/login` → **Try it out** → Execute với tài khoản của bạn.
2. Copy `token` trong response → bấm **Authorize** (góc phải) → dán token.
3. Gọi thử bất kỳ endpoint nào. Token được nhớ khi tải lại trang.

Spec nằm ở `backend/src/main/resources/static/swagger/openapi.yaml` (viết tay, OpenAPI 3.0). **Thêm/sửa route thì nhớ sửa file này.**

Chi tiết request, response và ví dụ PowerShell: [docs/API.md](docs/API.md). Import vào Postman / Insomnia: `http://localhost:8080/swagger/openapi.yaml`.

Tiền tố `/api`. Cột quyền là vai trò tối thiểu.

| Nhóm | Endpoint | Quyền |
|---|---|---|
| Auth | `POST /auth/login` | công khai |
| | `POST /auth/logout`, `POST /auth/password`, `GET /auth/me` | đã đăng nhập |
| Nhật ký | `GET /audit` | MANAGER |
| Hệ thống | `GET /health` | công khai |
| Danh mục | `GET /categories` | ASSISTANT |
| | `POST /categories`, `PUT/DELETE /categories/{id}` | MANAGER |
| Sản phẩm | `GET /products`, `/products/{id}`, `/products/low-stock`, `/products/barcode/{code}` | ASSISTANT |
| | `POST /products`, `PUT/DELETE /products/{id}` | MANAGER |
| Kho | `POST /inventory/adjust`, `GET /inventory/transactions`, `/inventory/batches`, `/inventory/expiring`, `POST /inventory/receipts` | ASSISTANT |
| | `GET /inventory/receipts`, `/inventory/receipts/{id}`, `POST /inventory/receipts/{id}/cancel`, `PUT /inventory/batches/{id}` | MANAGER |
| Nhà cung cấp | `GET /suppliers` | ASSISTANT |
| | `POST /suppliers`, `PUT/DELETE /suppliers/{id}` | MANAGER |
| Hóa đơn | `POST /orders/checkout`, `GET /orders`, `GET /orders/{id}`, `PUT /orders/{id}/status` | CASHIER |
| | `POST /orders/{id}/returns`, `POST /orders/qr`, `GET /orders/{id}/qr`, `GET /shop-info` | CASHIER |
| | `DELETE /orders/{id}` (xóa mềm) | MANAGER |
| Ca thu ngân | `GET/POST /cash-shifts`, `GET /cash-shifts/current`, `POST /cash-shifts/{id}/close` | CASHIER |
| Khách hàng | `GET/POST /customers`, `GET/PUT/DELETE /customers/{id}`, `GET /customers/{id}/history`, `GET /customers/loyalty` | CASHIER |
| Khuyến mãi | `GET /vouchers/check` | CASHIER |
| | `GET/POST /vouchers`, `PUT/DELETE /vouchers/{id}` | MANAGER |
| Nhân viên | `GET/POST /employees`, `GET/PUT/DELETE /employees/{id}` | MANAGER |
| Chấm công | `GET /attendance/today`, `POST /attendance/code`, `POST /attendance/punch`, `GET /timesheet` | ASSISTANT |
| | `GET/PUT /attendance`, `GET /timesheet.xlsx` | MANAGER |
| Hộp thư | `GET /inbox`, `POST /inbox/{id}/read`, `POST /inbox/read` | ASSISTANT |
| | `POST /inbox/notices` | MANAGER |
| Nghỉ phép | `GET/POST /leaves`, `POST /leaves/{id}/cancel` | ASSISTANT |
| | `POST /leaves/{id}/decision` | MANAGER |
| Lịch làm | `GET /shift-types`, `GET /schedules` | ASSISTANT |
| | `POST /schedules`, `DELETE /schedules/{id}`, `GET /schedules/uncovered`, `PUT /schedules/{id}/cover` | MANAGER |
| Báo cáo | `GET /reports/sales`, `/reports/profit`, `/reports/sales.xlsx` | MANAGER |
| Web khách | `GET /shop/products`, `GET /shop/shipping`, `GET /shop/voucher`, `POST /shop/logs`, `POST /shop/orders`, `GET /shop/orders/{token}`, `POST /shop/orders/{token}/cancel` | công khai |
| Đóng gói | `GET /packing`, `PUT/DELETE /packing/{orderId}` | ASSISTANT |
| Đơn online | `GET /online-orders`, `/online-orders/{id}`, `PUT /online-orders/{id}/shipment`, `POST /online-orders/{id}/shipment/refresh`, `POST /online-orders/{id}/updates` | CASHIER |
| Hãng vận chuyển | `GET /carriers` | CASHIER |
| | `POST /carriers/ghtk/webhook?hash=` | GHTK gọi, cần mã bảo mật |
| Tự cập nhật | `GET /events` (SSE) | ASSISTANT |

Lỗi luôn trả `{"error": "..."}`, lỗi `500` kèm `requestId`. Mọi response có header `X-Request-Id`. Lỗi ràng buộc DB: trùng → `409`, sai khóa ngoại / CHECK → `400`.

## 5. Màn hình

Bản web nhân viên có đủ các màn hình này với tên `*Page` thay cho `*View`, thêm `OnlineOrdersPage` (đơn khách đặt trên web), `VouchersPage` (mã khuyến mãi) và `AuditPage` (nhật ký).

| Màn hình | Use case | Chức năng |
|---|---|---|
| `ProductsView` | UC-02, UC-09 | Tìm/lọc, cảnh báo tồn thấp, CRUD (Manager) |
| `CategoriesView` | UC-03 | CRUD danh mục (Manager) |
| `InventoryView` | UC-08 | Nhập/xuất/kiểm kê, hàng sắp hết, sắp hết hạn, lịch sử kho. Phiếu nhập nhiều sản phẩm, lô hàng và nhà cung cấp chỉ có trên web |
| `PosView` | UC-05 | Quét barcode, giỏ hàng, khách hàng, mã khuyến mãi, đổi điểm, giảm giá, thanh toán |
| `CashShiftView` | – | Mở ca, chốt ca, chênh lệch tiền mặt |
| `OrdersView` | UC-07 | Lọc, xem chi tiết, in, trả hàng, hoàn tất / hủy đơn online, hủy (hoàn kho), xóa mềm |
| `CustomersView` | UC-06 | CRUD, hạng, điểm, lịch sử mua hàng và lịch sử điểm |
| `AttendanceView` | – | Vào ca bằng mã, ra ca, lịch 7 ngày, phân ca, bảng chấm công |
| `EmployeesView` | UC-04 | Tài khoản, đổi mật khẩu, khóa tài khoản |
| `ReportsView` | UC-01 | KPI, lãi gộp, biểu đồ doanh thu theo ngày, top sản phẩm. Lãi theo sản phẩm, theo ngày và file Excel chỉ có trên web |

## 6. Chạy test

```powershell
.\mvnw.cmd test
```

Các test có dùng database (`SalesConcurrencyTest`, `CarrierSyncTest`, `AccountAndAuditTest`, `PaymentTest`, `LoyaltyTest`, `InventoryTest`) cần PostgreSQL thật nên mặc định bị bỏ qua. Để chạy, đặt `TEST_DB_URL` trước; test tạo một schema riêng rồi xóa đi, không đụng tới bảng đang có:

```powershell
$env:TEST_DB_URL = "jdbc:postgresql://localhost:5432/pet_shop_db"
```

GitHub Actions chạy toàn bộ test này cho mỗi pull request, kèm một lượt dựng cả hệ thống bằng Docker, sao lưu rồi khôi phục. Chạy lượt đó trên máy mình (cần Docker, Linux hoặc WSL):

```bash
./deploy/smoke-test.sh
```

## 7. Thêm một chức năng mới (quy trình)

1. **DB:** thêm file `backend/src/main/resources/db/migration/V<số tiếp theo>__ten.sql`. Không sửa file đã phát hành: máy đã chạy rồi sẽ báo lỗi. Thêm bảng thì cập nhật `docs/DATABASE.md`.
2. **Model/DTO:** `com.monstaring.model` (dữ liệu trả về), `com.monstaring.dto` (body request).
3. **DAO:** viết SQL trong `dao/XxxDao`.
4. **Service:** nghiệp vụ + `Validate` + transaction trong `service/XxxService`. Việc đáng nhớ thì ghi `log.info` sau khi transaction xong.
5. **Controller:** thêm method trong `controller/XxxController` với `@PreAuthorize("hasRole('...')")` là quyền tối thiểu. Spring tự ráp DAO → Service → Controller.
6. **Swagger:** thêm path + schema vào `backend/src/main/resources/static/swagger/openapi.yaml`.
7. **Web:** khai báo kiểu dữ liệu trong `frontend/src/api/types.ts`, tạo `frontend/src/pages/XxxPage.tsx` (đọc bằng `useApi<Kiểu>`, ghi bằng `api.post/put/delete`) và thêm một dòng vào `frontend/src/screens.ts`.
8. **App JavaFX** (nếu cần): gọi qua `ApiClient` bên trong `FxAsync.run(...)`, tạo `ui/XxxView` và thêm mục vào `MainShell`.
