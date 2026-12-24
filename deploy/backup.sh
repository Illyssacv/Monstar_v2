#!/bin/sh
# Sao lưu và khôi phục database, chạy trong container "backup".
#   schedule        mỗi ngày một bản lúc BACKUP_HOUR giờ (container tự chạy)
#   now             sao lưu ngay
#   restore <file>  khôi phục từ một file trong thư mục backups
set -eu
DB=pet_shop_db
DIR=/backups

backup() {
    file="$DIR/$DB-$(date +%Y%m%d-%H%M%S).dump"
    # Ghi ra tên tạm và đọc thử trước, nên file .dump luôn là bản đầy đủ
    pg_dump --format=custom --file="$file.part" "$DB"
    pg_restore --list "$file.part" > /dev/null
    mv "$file.part" "$file"
    echo "Đã sao lưu: $(basename "$file") ($(du -h "$file" | cut -f1))"
    # Chỉ xóa bản cũ sau khi có bản mới
    find "$DIR" -name "$DB-*.dump" -mtime "+${BACKUP_KEEP_DAYS:-14}" -delete
    find "$DIR" -name "$DB-*.part" -mmin +60 -delete
}

seconds_until_backup() {
    now=$(( $(date +%-H) * 3600 + $(date +%-M) * 60 + $(date +%-S) ))
    wait=$(( ${BACKUP_HOUR:-2} * 3600 - now ))
    [ "$wait" -gt 0 ] || wait=$(( wait + 86400 ))
    echo "$wait"
}

case "${1:-schedule}" in
now)
    backup
    ;;
schedule)
    # Máy vừa bật lại mà đã lỡ bản gần nhất thì sao lưu ngay
    [ -n "$(find "$DIR" -name "$DB-*.dump" -mmin -1500)" ] || backup || echo "Sao lưu thất bại"
    while :; do
        sleep "$(seconds_until_backup)"
        backup || echo "Sao lưu thất bại, sẽ thử lại vào ngày mai"
        sleep 1
    done
    ;;
restore)
    file="$DIR/$(basename "${2:?Thiếu tên file, ví dụ: restore pet_shop_db-20261224-020000.dump}")"
    [ -f "$file" ] || { echo "Không thấy $file"; exit 1; }
    stamp=$(date +%Y%m%d_%H%M%S)
    new="${DB}_restore_$stamp"
    old="${DB}_before_$stamp"
    # Khôi phục vào database mới trước; hỏng giữa chừng thì database đang dùng vẫn nguyên
    psql -d postgres -v ON_ERROR_STOP=1 -qc "CREATE DATABASE $new ENCODING 'UTF8' TEMPLATE template0"
    if ! pg_restore --exit-on-error --no-owner --dbname="$new" "$file"; then
        psql -d postgres -qc "DROP DATABASE $new"
        echo "Khôi phục thất bại, database đang dùng không bị đụng tới"
        exit 1
    fi
    if ! psql -d postgres -v ON_ERROR_STOP=1 -q -c "ALTER DATABASE $DB RENAME TO $old" -c "ALTER DATABASE $new RENAME TO $DB"; then
        psql -d postgres -qc "DROP DATABASE IF EXISTS $new"
        echo "Database đang được dùng. Chạy \"docker compose stop backend\" trước rồi thử lại"
        exit 1
    fi
    echo "Đã khôi phục từ $(basename "$file"). Dữ liệu trước đó còn trong database $old"
    ;;
*)
    echo "Lệnh không đúng: $1 (dùng: schedule, now, restore <file>)"
    exit 1
    ;;
esac
