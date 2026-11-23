-- CHỈ DÙNG ĐỂ KIỂM THỬ CỤC BỘ. Bảng employees của dự án đã tồn tại trên Neon và KHÔNG có DDL trong repo;
-- file này được SUY RA từ entity Employee.java (kiểu cột có thể khác thực tế). Đừng chạy trên Neon.
CREATE TABLE IF NOT EXISTS employees (
    id SERIAL PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    employee_code VARCHAR(50) NOT NULL UNIQUE,
    gender VARCHAR(20) NOT NULL,
    birth_date DATE NOT NULL,
    email VARCHAR(255) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    address TEXT,
    position VARCHAR(100) NOT NULL,
    department VARCHAR(100) NOT NULL,
    hourly_rate NUMERIC(12,2) NOT NULL,
    start_date DATE,
    status VARCHAR(50) NOT NULL DEFAULT 'Đang làm việc',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
