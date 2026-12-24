-- =====================================================================
--  Bắt đổi mật khẩu lần đầu và nhật ký thao tác.
-- =====================================================================
ALTER TABLE employees ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

-- Tài khoản vẫn dùng mật khẩu mẫu thì phải đổi ở lần đăng nhập tới
UPDATE employees SET must_change_password = TRUE
WHERE password_hash = '$argon2id$v=19$m=65536,t=3,p=1$np6mvIeZz82GXo0XMbDYZA$KxMA9dbBs1VJ+MHB4cS8iujvUwrKo302D/UznCO/SWI';

-- Ai đã làm gì. Lưu kèm tên đăng nhập và tên đối tượng tại thời điểm đó, nên đổi tên sau này không làm sai lịch sử.
CREATE TABLE audit_log (
    id           BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    employee_id  INTEGER      REFERENCES employees(id),   -- NULL = hệ thống tự làm
    username     VARCHAR(50)  NOT NULL,
    action       VARCHAR(50)  NOT NULL,
    target       VARCHAR(200) NOT NULL,
    detail       VARCHAR(500)
);
CREATE INDEX idx_audit_log_created ON audit_log(created_at DESC);

-- Ba ca làm mặc định: chưa có màn hình tạo ca, nên database mới cũng cần sẵn
INSERT INTO shift_types (name, start_time, end_time)
SELECT * FROM (VALUES ('Ca sáng', TIME '07:30', TIME '12:00'),
                      ('Ca chiều', TIME '13:00', TIME '17:30'),
                      ('Ca tối', TIME '17:30', TIME '22:00')) AS ca
WHERE NOT EXISTS (SELECT 1 FROM shift_types);
