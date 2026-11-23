-- Chạy một lần trên Neon (SQL Editor) trước khi deploy backend mới.
-- Bảng embedding khuôn mặt (face_store) do Face Service tự tạo.
CREATE TABLE IF NOT EXISTS attendance_records (
    id               SERIAL PRIMARY KEY,
    employee_id      INTEGER NOT NULL REFERENCES employees(id),
    attendance_type  VARCHAR(10) NOT NULL CHECK (attendance_type IN ('CHECK_IN', 'CHECK_OUT')),
    check_time       TIMESTAMPTZ NOT NULL,
    source           VARCHAR(20) NOT NULL DEFAULT 'FACE',
    similarity       DOUBLE PRECISION,
    liveness_status  VARCHAR(30),
    model_version    VARCHAR(100)
);
CREATE INDEX IF NOT EXISTS idx_attendance_employee_time
    ON attendance_records (employee_id, check_time DESC);
