-- =====================================================================
--  Bộ phận của nhân viên, tách khỏi role (quyền). Nhân viên đang có thì chưa thuộc bộ phận nào.
-- =====================================================================
ALTER TABLE employees
    ADD COLUMN departments VARCHAR(20)[] NOT NULL DEFAULT '{}',
    ADD CONSTRAINT employees_departments_check
        CHECK (departments <@ ARRAY['SALES', 'ONLINE', 'PACKING', 'STOCK', 'DELIVERY']::VARCHAR(20)[]);
