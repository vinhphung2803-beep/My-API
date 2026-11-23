-- AttendQR fixed-shift attendance workflow.
-- Run after 001_attendance.sql in PostgreSQL/Neon SQL Editor.

CREATE TABLE IF NOT EXISTS work_shifts (
    id SERIAL PRIMARY KEY,
    shift_code VARCHAR(30) NOT NULL UNIQUE,
    shift_name VARCHAR(100) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    break_minutes INTEGER NOT NULL DEFAULT 0 CHECK (break_minutes >= 0),
    late_grace_minutes INTEGER NOT NULL DEFAULT 0 CHECK (late_grace_minutes >= 0),
    early_leave_grace_minutes INTEGER NOT NULL DEFAULT 0 CHECK (early_leave_grace_minutes >= 0),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK (start_time <> end_time)
);

CREATE TABLE IF NOT EXISTS employee_shifts (
    id SERIAL PRIMARY KEY,
    employee_id INTEGER NOT NULL REFERENCES employees(id) ON DELETE RESTRICT,
    shift_id INTEGER NOT NULL REFERENCES work_shifts(id) ON DELETE RESTRICT,
    effective_from DATE NOT NULL,
    effective_to DATE,
    CHECK (effective_to IS NULL OR effective_to >= effective_from)
);
CREATE INDEX IF NOT EXISTS idx_employee_shift_dates ON employee_shifts(employee_id, effective_from, effective_to);

CREATE TABLE IF NOT EXISTS attendance_adjustments (
    id SERIAL PRIMARY KEY,
    employee_id INTEGER NOT NULL REFERENCES employees(id) ON DELETE RESTRICT,
    work_date DATE NOT NULL,
    adjusted_check_in TIMESTAMPTZ,
    adjusted_check_out TIMESTAMPTZ,
    reason VARCHAR(500) NOT NULL,
    adjusted_by VARCHAR(100) NOT NULL,
    adjusted_at TIMESTAMPTZ NOT NULL,
    CHECK (adjusted_check_in IS NOT NULL OR adjusted_check_out IS NOT NULL),
    CHECK (adjusted_check_in IS NULL OR adjusted_check_out IS NULL OR adjusted_check_out > adjusted_check_in)
);

CREATE INDEX IF NOT EXISTS idx_attendance_adjustments_date ON attendance_adjustments(work_date);
CREATE INDEX IF NOT EXISTS idx_adjustment_employee_date ON attendance_adjustments(employee_id, work_date, adjusted_at DESC);
CREATE INDEX IF NOT EXISTS idx_attendance_records_employee_time ON attendance_records(employee_id, check_time);
