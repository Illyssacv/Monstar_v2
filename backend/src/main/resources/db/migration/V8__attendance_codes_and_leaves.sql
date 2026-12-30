-- =====================================================================
--  Vào ca bằng mã gửi qua email thay cho thẻ barcode, duyệt nghỉ phép, sửa chấm công có lý do.
-- =====================================================================
ALTER TABLE employees DROP COLUMN barcode_hash;

-- Lần sửa gần nhất của quản lý; lịch sử đầy đủ nằm ở audit_log
ALTER TABLE attendance
    ADD COLUMN edited_by    INTEGER REFERENCES employees(id),
    ADD COLUMN edit_reason  VARCHAR(200),
    ADD CONSTRAINT attendance_order_check CHECK (check_out >= check_in),
    ADD CONSTRAINT attendance_edit_check  CHECK ((edited_by IS NULL) = (edit_reason IS NULL));

ALTER TABLE employee_leaves
    ADD COLUMN decided_at     TIMESTAMPTZ,
    ADD COLUMN decision_note  VARCHAR(200),
    DROP CONSTRAINT employee_leaves_status_check,
    ADD CONSTRAINT employee_leaves_status_check CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'));
CREATE INDEX idx_employee_leaves_employee ON employee_leaves(employee_id, start_date);
CREATE INDEX idx_employee_leaves_pending  ON employee_leaves(id) WHERE status = 'PENDING';
