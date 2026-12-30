-- =====================================================================
--  Hộp thư của nhân viên: hoạt động mới, báo cáo ngày và thông báo của quản lý. Mã vào ca không lưu ở đây, chỉ nằm trong RAM.
-- =====================================================================
CREATE TABLE inbox_messages (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    employee_id  INTEGER       NOT NULL REFERENCES employees(id),
    -- Quyền tối thiểu để đọc: nhân viên bị hạ quyền thì không còn thấy thư cũ của quyền cao hơn
    min_role     VARCHAR(20)   NOT NULL CHECK (min_role IN ('MANAGER', 'CASHIER', 'ASSISTANT')),
    kind         VARCHAR(20)   NOT NULL CHECK (kind IN ('ORDER', 'LEAVE', 'SCHEDULE', 'ATTENDANCE', 'CASH', 'REPORT', 'NOTICE', 'PACKING', 'STOCK')),
    title        VARCHAR(150)  NOT NULL,
    body         VARCHAR(1000),
    link         VARCHAR(100),                 -- màn hình liên quan trên web nhân viên
    source_key   VARCHAR(100),                 -- chống gửi trùng, vd. báo cáo của một ngày
    sent_by      INTEGER       REFERENCES employees(id),   -- chỉ có với thông báo do quản lý viết
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    read_at      TIMESTAMPTZ,
    UNIQUE (employee_id, source_key),
    CHECK ((kind = 'NOTICE') = (sent_by IS NOT NULL))
);
CREATE INDEX idx_inbox_messages_employee ON inbox_messages(employee_id, id DESC);
CREATE INDEX idx_inbox_messages_created  ON inbox_messages(created_at);
