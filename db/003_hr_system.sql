-- AttendQR: tài khoản/phân quyền, ngày lễ, nghỉ phép, thông báo, bảng lương.
-- Chạy SAU 001 và 002 trên PostgreSQL/Neon. CHỈ THÊM bảng mới, không sửa/xóa bảng hiện có. Chạy lại nhiều lần an toàn.

-- ---------------------------------------------------------------- tài khoản
CREATE TABLE IF NOT EXISTS user_accounts (
    id            SERIAL PRIMARY KEY,
    username      VARCHAR(60)  NOT NULL,
    password_hash VARCHAR(200) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('ADMIN', 'HR', 'EMPLOYEE')),
    employee_id   INTEGER REFERENCES employees(id) ON DELETE RESTRICT,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL,
    last_login_at TIMESTAMPTZ,
    CHECK (role <> 'EMPLOYEE' OR employee_id IS NOT NULL)   -- tài khoản nhân viên phải gắn với hồ sơ nhân viên
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_user_accounts_username ON user_accounts (lower(username));
CREATE UNIQUE INDEX IF NOT EXISTS uq_user_accounts_employee ON user_accounts (employee_id) WHERE employee_id IS NOT NULL;

-- ---------------------------------------------------------------- ngày lễ
CREATE TABLE IF NOT EXISTS holidays (
    id           SERIAL PRIMARY KEY,
    holiday_date DATE         NOT NULL UNIQUE,
    name         VARCHAR(150) NOT NULL,
    paid         BOOLEAN      NOT NULL DEFAULT TRUE   -- lễ có hưởng lương: ca được phân trong ngày này vẫn được trả công
);

-- ---------------------------------------------------------------- nghỉ phép
CREATE TABLE IF NOT EXISTS leave_types (
    id                SERIAL PRIMARY KEY,
    code              VARCHAR(30)  NOT NULL UNIQUE,
    name              VARCHAR(100) NOT NULL,
    paid              BOOLEAN      NOT NULL,
    annual_quota_days NUMERIC(5,1) CHECK (annual_quota_days IS NULL OR annual_quota_days >= 0),  -- NULL = không giới hạn
    active            BOOLEAN      NOT NULL DEFAULT TRUE
);
-- Loại nghỉ mặc định (cấu hình, HR có thể sửa). Hạn mức 12 ngày là GIẢ ĐỊNH ban đầu, không phải quy định pháp lý.
INSERT INTO leave_types (code, name, paid, annual_quota_days) VALUES
    ('ANNUAL', 'Nghỉ phép năm', TRUE, 12),
    ('SICK',   'Nghỉ ốm',       TRUE, NULL),
    ('UNPAID', 'Nghỉ không lương', FALSE, NULL)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS leave_requests (
    id            SERIAL PRIMARY KEY,
    employee_id   INTEGER      NOT NULL REFERENCES employees(id)   ON DELETE RESTRICT,
    leave_type_id INTEGER      NOT NULL REFERENCES leave_types(id) ON DELETE RESTRICT,
    start_date    DATE         NOT NULL,
    end_date      DATE         NOT NULL,
    days          NUMERIC(5,1) NOT NULL CHECK (days > 0),   -- số ngày CÓ CA LÀM trong khoảng (không tính ngày không có ca, ngày lễ)
    reason        VARCHAR(500) NOT NULL,
    status        VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    requested_at  TIMESTAMPTZ  NOT NULL,
    decided_by    VARCHAR(100),
    decided_at    TIMESTAMPTZ,
    decision_note VARCHAR(500),
    CHECK (end_date >= start_date),
    CHECK (status = 'PENDING' OR decided_at IS NOT NULL)
);
CREATE INDEX IF NOT EXISTS idx_leave_requests_employee ON leave_requests (employee_id, start_date);
CREATE INDEX IF NOT EXISTS idx_leave_requests_status   ON leave_requests (status, requested_at DESC);

-- Chặn ở mức DB việc một nhân viên có 2 đơn PENDING/APPROVED trùng ngày (cần extension btree_gist).
-- Nếu hệ quản trị không cho tạo extension, bỏ qua (ứng dụng vẫn kiểm tra trùng ở tầng service).
DO $$
BEGIN
    CREATE EXTENSION IF NOT EXISTS btree_gist;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ex_leave_no_overlap') THEN
        ALTER TABLE leave_requests ADD CONSTRAINT ex_leave_no_overlap
            EXCLUDE USING gist (employee_id WITH =, daterange(start_date, end_date, '[]') WITH &&)
            WHERE (status IN ('PENDING', 'APPROVED'));
    END IF;
EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE 'Bỏ qua ràng buộc chống trùng đơn nghỉ ở mức DB: %', SQLERRM;
END $$;

-- ---------------------------------------------------------------- thông báo (mỗi người nhận một dòng)
CREATE TABLE IF NOT EXISTS notifications (
    id                   SERIAL PRIMARY KEY,
    recipient_account_id INTEGER       NOT NULL REFERENCES user_accounts(id) ON DELETE RESTRICT,
    type                 VARCHAR(40)   NOT NULL,
    title                VARCHAR(200)  NOT NULL,
    body                 VARCHAR(1000) NOT NULL,
    ref_type             VARCHAR(30),
    ref_id               INTEGER,
    created_at           TIMESTAMPTZ   NOT NULL,
    read_at              TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_notifications_recipient ON notifications (recipient_account_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_unread    ON notifications (recipient_account_id) WHERE read_at IS NULL;

-- ---------------------------------------------------------------- bảng lương
CREATE TABLE IF NOT EXISTS payroll_runs (
    id                  SERIAL PRIMARY KEY,
    period              VARCHAR(7)   NOT NULL CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('DRAFT', 'FINALIZED')),
    overtime_multiplier NUMERIC(4,2) NOT NULL CHECK (overtime_multiplier >= 1),
    holiday_multiplier  NUMERIC(4,2) NOT NULL CHECK (holiday_multiplier >= 1),
    note                VARCHAR(300),
    created_by          VARCHAR(100) NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL,
    finalized_by        VARCHAR(100),
    finalized_at        TIMESTAMPTZ,
    CHECK (status = 'DRAFT' OR finalized_at IS NOT NULL)
);
-- Mỗi kỳ tối đa 1 bản nháp và 1 bản đã chốt.
CREATE UNIQUE INDEX IF NOT EXISTS uq_payroll_run_draft     ON payroll_runs (period) WHERE status = 'DRAFT';
CREATE UNIQUE INDEX IF NOT EXISTS uq_payroll_run_finalized ON payroll_runs (period) WHERE status = 'FINALIZED';

CREATE TABLE IF NOT EXISTS payroll_items (
    id                    SERIAL PRIMARY KEY,
    run_id                INTEGER       NOT NULL REFERENCES payroll_runs(id) ON DELETE RESTRICT,
    employee_id           INTEGER       NOT NULL REFERENCES employees(id)    ON DELETE RESTRICT,
    employee_code         VARCHAR(50)   NOT NULL,     -- ảnh chụp (snapshot) tại thời điểm tính lương
    full_name             VARCHAR(255)  NOT NULL,
    department            VARCHAR(100),
    hourly_rate           NUMERIC(12,2) NOT NULL,
    scheduled_days        INTEGER       NOT NULL,
    worked_days           INTEGER       NOT NULL,
    absent_days           INTEGER       NOT NULL,
    incomplete_days       INTEGER       NOT NULL,
    shift_problem_days    INTEGER       NOT NULL DEFAULT 0,   -- ngày lỗi phân ca (trùng/không tìm thấy ca)
    pending_days          INTEGER       NOT NULL,
    late_days             INTEGER       NOT NULL,
    paid_leave_days       INTEGER       NOT NULL,
    unpaid_leave_days     INTEGER       NOT NULL,
    paid_holiday_days     INTEGER       NOT NULL,
    regular_minutes       BIGINT        NOT NULL,
    overtime_minutes      BIGINT        NOT NULL,
    holiday_work_minutes  BIGINT        NOT NULL,
    paid_leave_minutes    BIGINT        NOT NULL,
    paid_holiday_minutes  BIGINT        NOT NULL,
    regular_pay           NUMERIC(14,2) NOT NULL,
    overtime_pay          NUMERIC(14,2) NOT NULL,
    holiday_work_pay      NUMERIC(14,2) NOT NULL,
    leave_pay             NUMERIC(14,2) NOT NULL,
    holiday_pay           NUMERIC(14,2) NOT NULL,
    allowance_total       NUMERIC(14,2) NOT NULL,
    deduction_total       NUMERIC(14,2) NOT NULL,
    gross_pay             NUMERIC(14,2) NOT NULL,
    net_pay               NUMERIC(14,2) NOT NULL,
    warnings              VARCHAR(500),
    UNIQUE (run_id, employee_id)
);
CREATE INDEX IF NOT EXISTS idx_payroll_items_employee ON payroll_items (employee_id);

CREATE TABLE IF NOT EXISTS payroll_adjustments (
    id          SERIAL PRIMARY KEY,
    run_id      INTEGER       NOT NULL REFERENCES payroll_runs(id) ON DELETE RESTRICT,
    employee_id INTEGER       NOT NULL REFERENCES employees(id)    ON DELETE RESTRICT,
    kind        VARCHAR(20)   NOT NULL CHECK (kind IN ('ALLOWANCE', 'DEDUCTION')),
    amount      NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    note        VARCHAR(300)  NOT NULL,
    created_by  VARCHAR(100)  NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_payroll_adj_run ON payroll_adjustments (run_id, employee_id);
