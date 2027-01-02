#!/usr/bin/env bash
# Dựng cả hệ thống bằng Docker rồi kiểm tra: web, API, phân luồng, sao lưu và khôi phục. CI chạy file này.
# Dùng tên project và cổng riêng, và xóa sạch khi xong, nên không đụng tới hệ thống đang chạy.
set -euo pipefail
cd "$(dirname "$0")/.."
export SHOP_ADDRESS="12 Đường Lê Lợi" VIETQR_BANK=Vietcombank VIETQR_ACCOUNT_NUMBER=0123456789
export COMPOSE_PROJECT_NAME=monstaring-smoke DB_PASSWORD=smoke-test DEMO_DATA=true STAFF_PORT=18081 SHOP_PORT=18082
BACKUPS=$(mktemp -d)
OVERRIDE=$(mktemp --suffix=.yaml)
cat > "$OVERRIDE" <<YAML
services:
  backend:
    environment:
      CORS_ALLOWED_ORIGINS: https://quanly.example,https://shop.example
  backup:
    volumes: !override
      - $BACKUPS:/backups
      - $PWD/deploy/backup.sh:/backup.sh:ro
YAML
dc() { docker compose --env-file /dev/null -f compose.yaml -f "$OVERRIDE" "$@"; }
cleanup() {
    status=$?
    [ $status -eq 0 ] || dc logs --tail 60 || true
    dc down --volumes --remove-orphans > /dev/null 2>&1 || true
    docker run --rm -v "$BACKUPS:/b" postgres:17-alpine sh -c 'rm -rf /b/*' || true
    rm -rf "$BACKUPS" "$OVERRIDE"
    exit $status
}
trap cleanup EXIT

STAFF=http://localhost:18081 SHOP=http://localhost:18082
http() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
expect() { if [ "$2" = "$3" ]; then echo "ok    $1"; else echo "LỖI   $1: cần $2, nhận $3"; exit 1; fi; }
sql() { dc exec -T db psql -U postgres -d pet_shop_db -Atc "$1"; }

dc up -d --build --wait --wait-timeout 240
# "--wait" chỉ chờ container web chạy, Caddy có thể cần thêm một chút mới mở cổng
expect "web nhân viên" 200 "$(http --retry 20 --retry-delay 1 --retry-all-errors $STAFF/)"
expect "tải lại trang con" 200 "$(http $STAFF/online-orders)"
expect "web khách" 200 "$(http $SHOP/)"
expect "API web khách" 200 "$(http $SHOP/api/shop/products)"
expect "web khách không mở đăng nhập nhân viên" 404 "$(http -X POST $SHOP/api/auth/login)"
expect "API nhân viên cần đăng nhập" 401 "$(http $STAFF/api/products)"

# Bảo mật: CSP, và CORS chỉ nhận đúng hai web của cửa hàng khi chạy HTTPS
expect "cấu hình tên miền mở CORS cho đúng hai web" "https://quanly.example,https://shop.example" "$(
    STAFF_DOMAIN=quanly.example SHOP_DOMAIN=shop.example docker compose --env-file /dev/null -f compose.yaml -f compose.prod.yaml config \
        | sed -n 's/^ *CORS_ALLOWED_ORIGINS: //p')"
login() { http -X POST $STAFF/api/auth/login -H "Origin: $1" -H 'Content-Type: application/json' -d '{"username":"manager01","password":"123456"}'; }
expect "đăng nhập từ web qua HTTPS" 200 "$(login https://quanly.example)"
expect "trang web lạ không gọi được API" 403 "$(login https://evil.example)"
for url in $STAFF $SHOP; do
    expect "CSP chặn script lạ ($url)" 1 "$(curl -sI $url/ | grep -ic "^content-security-policy:.*script-src 'self';")"
    expect "trang không có script viết thẳng ($url)" 0 "$(curl -s $url/ | grep -c '<script>' || true)"
done

TOKEN=$(curl -s $STAFF/api/auth/login -H 'Content-Type: application/json' \
    -d '{"username":"manager01","password":"123456"}' | sed 's/.*"token":"\([^"]*\)".*/\1/')
expect "đăng nhập và gọi API" 200 "$(http -H "Authorization: Bearer $TOKEN" $STAFF/api/reports/sales)"
INFO=$(curl -s -H "Authorization: Bearer $TOKEN" $STAFF/api/shop-info)
expect "địa chỉ in hóa đơn giữ đúng dấu tiếng Việt" "$SHOP_ADDRESS" "$(sed 's/.*"address":"\([^"]*\)".*/\1/' <<< "$INFO")"
expect "tạo mã VietQR" 200 "$(http -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"amount":45000}' $STAFF/api/orders/qr)"
# Ảnh: bản Java trong container phải giải mã, thu nhỏ và ghi lại được
base64 -d > "$BACKUPS/anh.png" <<< iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFBQIAX8jx0gAAAABJRU5ErkJggg==
IMAGE=$(curl -s -H "Authorization: Bearer $TOKEN" -H 'Content-Type: image/png' --data-binary @"$BACKUPS/anh.png" $STAFF/api/products/1/images | tr -d '[]' | sed 's/.*,//')     # ảnh mẫu có sẵn đứng trước
rm -f "$BACKUPS/anh.png"
expect "ảnh tải lên hiện ở web khách" "200 image/jpeg" "$(curl -s -o /dev/null -w '%{http_code} %{content_type}' "$SHOP/api/shop/images/$IMAGE")"
expect "robots.txt của web khách" 200 "$(http $SHOP/robots.txt)"
expect "dịch vụ thú cưng trên web khách" 200 "$(http $SHOP/api/shop/services)"
EVENT=$(timeout 5 curl -sN -H "Authorization: Bearer $TOKEN" $STAFF/api/events | head -1 || true)
expect "luồng tự cập nhật qua proxy" "event:ready" "$EVENT"

# Log: đăng nhập sai và lỗi trình duyệt phải vào được file, và không lộ số điện thoại
curl -s -o /dev/null $STAFF/api/auth/login -H 'Content-Type: application/json' -d '{"username":"manager01","password":"sai"}'
expect "web gửi được lỗi về" 204 "$(http -X POST $STAFF/api/shop/logs -H 'Content-Type: application/json' -d '{"app":"STAFF","level":"PANIC","message":"thu log 0912345678"}')"
LOGS=$(dc exec -T backend cat /logs/backend.log)
expect "log ghi đăng nhập sai" 1 "$(grep -c 'WARN .*sai mật khẩu của manager01' <<< "$LOGS")"
expect "log có tầng PANIC, đã che số điện thoại" 1 "$(grep -c 'PANIC .*thu log 0\*\{9\}' <<< "$LOGS")"

# Mỗi khách một giới hạn riêng: IP thật phải đi qua được proxy, còn IP khách tự điền thì không
for i in $(seq 121); do LAST=$(http -H "X-Forwarded-For: 9.9.9.$i" $SHOP/api/shop/products); done
expect "giới hạn số lượt không né được bằng header giả" 429 "$LAST"

IMAGES=$(sql 'SELECT count(*) FROM product_images') ORDER_LINES=$(sql 'SELECT count(*) FROM order_details')
expect "dữ liệu mẫu có ảnh và hóa đơn" yes "$([ "$IMAGES" -gt 28 ] && [ "$ORDER_LINES" -gt 100 ] && echo yes)"
dc run --rm backup now
sql "UPDATE products SET name = 'BỊ SỬA NHẦM'; DELETE FROM order_details" > /dev/null
dc stop backend > /dev/null 2>&1
dc run --rm backup restore "$(ls "$BACKUPS" | grep dump | tail -1)"
expect "khôi phục đủ sản phẩm" 0 "$(sql "SELECT count(*) FROM products WHERE name = 'BỊ SỬA NHẦM'")"
expect "khôi phục đủ ảnh sản phẩm" "$IMAGES" "$(sql 'SELECT count(*) FROM product_images')"
expect "khôi phục đủ hóa đơn" "$ORDER_LINES" "$(sql 'SELECT count(*) FROM order_details')"
dc up -d --wait backend > /dev/null 2>&1
expect "chạy lại sau khôi phục" 200 "$(http -X POST $STAFF/api/auth/login -H 'Content-Type: application/json' -d '{"username":"manager01","password":"123456"}')"
echo "Tất cả đều đạt"
