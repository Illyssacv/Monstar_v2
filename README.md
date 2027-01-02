# Mon Staring – Quản lý Pet Shop

Một backend **Spring Boot** + PostgreSQL dùng chung cho ba giao diện:

| Phần | Thư mục | Dành cho |
|---|---|---|
| Web nhân viên (React) | `frontend/` | Bán hàng, kho, đơn online, đóng gói, lịch dịch vụ và hồ sơ thú cưng, chấm công, báo cáo |
| Web khách (React) | `storefront/` | Xem hàng, đặt hàng, theo dõi đơn, đặt lịch dịch vụ, tài khoản, đánh giá |
| App JavaFX | `desktop/` | Máy ở quầy; có các chức năng chính, web nhân viên thì đủ hết |
| REST API | `backend/`, `shared/` | Nghiệp vụ và dữ liệu |

**Tài liệu:** [API](docs/API.md) · [Database](docs/DATABASE.md) · Swagger tại `/swagger/` khi backend chạy

> 🔑 **Database, tài khoản quản trị, sao lưu và khóa bí mật:** xem [tài liệu nội bộ](https://claude.ai/artifact/UWxxDygh1gGVMZEzZo3y8T). Không ghi mật khẩu vào repo này.

## Chạy bằng Docker

Chép `.env.example` thành `.env`, đặt `DB_PASSWORD`, rồi:

```bash
docker compose up -d --build
```

Web nhân viên: <http://localhost:8081> · Web khách: <http://localhost:8082>

**Chạy thật với tên miền:** trỏ hai tên miền về máy chủ, mở cổng 80 và 443, đặt `STAFF_DOMAIN`, `SHOP_DOMAIN` trong `.env`. HTTPS tự động.

```bash
docker compose -f compose.yaml -f compose.prod.yaml up -d --build
```

Database được sao lưu mỗi ngày vào `backups/`.

## Bản demo trên Vercel và Railway

Hai web ở Vercel, backend và PostgreSQL ở Railway. Chỉ để demo: không có sao lưu tự động.

1. **Railway:** tạo project, thêm **PostgreSQL**, rồi thêm service từ repo này. Để trống Root Directory và đặt các biến:

   | Biến | Giá trị |
   |---|---|
   | `RAILWAY_DOCKERFILE_PATH` | `backend/Dockerfile` |
   | `PORT` | `8080` |
   | `DB_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` |
   | `DB_USERNAME`, `DB_PASSWORD` | `${{Postgres.PGUSER}}`, `${{Postgres.PGPASSWORD}}` |
   | `DEMO_DATA` | `true` |
   | `TZ` | `Asia/Ho_Chi_Minh` |
   | `JAVA_TOOL_OPTIONS` | `-Xmx384m` |
   | `MAIL_BREVO_KEY`, `MAIL_FROM` | Khóa API của Brevo và địa chỉ người gửi đã xác minh ở đó. Railway chỉ mở SMTP từ gói Pro |
   | `CORS_ALLOWED_ORIGINS` | Địa chỉ của hai web trên Vercel, cách nhau dấu phẩy |

   Chỉ chạy một bản (replica). Tạo tên miền công khai trỏ vào cổng 8080.
2. **Vercel:** tạo hai project từ repo này, Root Directory là `frontend` và `storefront`. Mỗi project đặt `VITE_API_BASE_URL` = `https://<backend>/api`, đổi biến này thì phải deploy lại.
3. **Đổi ngay mật khẩu của cả ba tài khoản mẫu**, vì mật khẩu mẫu là công khai.

Backend chưa nhận ra IP của từng khách sau proxy của Railway, nên các giới hạn số lượt tính chung cho mọi người.

## Chạy để lập trình

Cần JDK 21+, PostgreSQL 14+, Node.js 22+. Tạo một database trống và cấu hình kết nối theo tài liệu nội bộ. Backend tự tạo bảng khi khởi động; muốn có dữ liệu mẫu (28 món có ảnh, 60 ngày bán hàng, đơn online, lịch hẹn) thì đặt `DEMO_DATA=true` trước lần chạy đầu. Đã bán thật một đơn thì không nạp thêm nữa.

Backend (cổng 8080):

```powershell
.\mvnw.cmd -pl backend -am spring-boot:run
```

Web nhân viên (<http://localhost:5173>); web khách làm tương tự trong `storefront` (<http://localhost:5174>):

```powershell
cd frontend
```

```powershell
npm install
```

```powershell
npm run dev
```

App JavaFX:

```powershell
.\mvnw.cmd -pl desktop -am javafx:run
```

## Cấu hình

Chạy Docker thì đặt trong `.env`, các biến chính được giải thích trong [`.env.example`](.env.example). Chạy tay thì mọi key trong `application.properties` đều đổi được bằng biến môi trường: `db.password` → `DB_PASSWORD`.

- **`MAIL_*`**: chưa cài thì khách không đăng nhập và tự đặt lịch dịch vụ được, nhưng vẫn đặt hàng được. Gửi bằng SMTP (`MAIL_HOST`...), hoặc qua API của Brevo (`MAIL_BREVO_KEY`, `MAIL_FROM`) khi nơi chạy chặn cổng SMTP.
- **Dịch vụ thú cưng**: quản lý thêm dịch vụ và phòng ở **Lịch dịch vụ > Bảng giá**, rồi đặt bộ phận **Chăm sóc thú cưng** cho người làm ở **Nhân viên**. Giờ nhận khách: `SERVICES_OPEN`, `SERVICES_CLOSE`.
- **`VIETQR_*`**: tài khoản nhận tiền. Cài xong hãy tự quét thử với số tiền nhỏ.
- **`GHTK_TOKEN`**, **`TRACKINGMORE_API_KEY`**: để tự cập nhật trạng thái giao hàng.
- Chỉ chạy **một** tiến trình backend, vì phiên nhân viên và kênh tự cập nhật nằm trong RAM.
- Tự dựng reverse proxy khác Caddy thì phải dùng HTTPS và gửi `X-Forwarded-For`; proxy ở máy khác thì thêm IP của nó vào `rate-limit.trusted-proxies`.

## Test

```powershell
.\mvnw.cmd test
```

Test có dùng database bị bỏ qua cho tới khi đặt `TEST_DB_URL` (vd. `jdbc:postgresql://localhost:5432/pet_shop_db`). Test tạo schema riêng rồi xóa đi. Thử cả hệ thống bằng Docker, trên Linux hoặc WSL:

```bash
./deploy/smoke-test.sh
```

GitHub Actions chạy tất cả cho mỗi pull request.

## Thêm chức năng

Phân lớp: **Controller → Service → DAO → PostgreSQL**.

1. Thêm `backend/src/main/resources/db/migration/V<số kế tiếp>__ten.sql`, không sửa file đã phát hành.
2. Viết `model`/`dto` trong `shared`, rồi `XxxDao`, `XxxService`, `XxxController` có `@PreAuthorize`.
3. Web: khai kiểu trong `api/types.ts`, tạo trang trong `pages/`, thêm một dòng vào `screens.ts`.
4. Cập nhật `openapi.yaml`, `docs/API.md`, `docs/DATABASE.md`.

Màu chỉ dùng biến CSS ở đầu `styles.css`. Ghi log qua `Log` / `logger`, không ghi mật khẩu, token hay thông tin khách.
