"""Kiểm thử ràng buộc của db/003_hr_system.sql trên PostgreSQL THẬT.
Chạy:  DATABASE_URL=postgresql://user:pass@localhost/attendqr python db/test/test_schema.py
Mỗi ca chạy trong transaction rồi ROLLBACK nên không để lại dữ liệu. Cần đã chạy 001, 002, 003 (và bảng employees)."""
import os, sys
import psycopg2
from psycopg2 import errors

URL = os.environ.get("DATABASE_URL", "postgresql://attend:attend@localhost/attendqr")
conn = psycopg2.connect(URL)
passed = failed = 0

def case(name, sql_steps, expect=None):
    """expect=None: mọi bước phải thành công. expect=<LớpLỗi>: bước CUỐI phải ném đúng lỗi đó."""
    global passed, failed
    cur = conn.cursor()
    try:
        for i, (sql, args) in enumerate(sql_steps):
            last = i == len(sql_steps) - 1
            try:
                cur.execute(sql, args)
            except Exception as e:
                if last and expect and isinstance(e, expect):
                    passed += 1; print("PASS", name); return
                raise
        if expect:
            failed += 1; print("FAIL", name, "-> lẽ ra phải lỗi", expect.__name__)
        else:
            passed += 1; print("PASS", name)
    except Exception as e:
        failed += 1; print("FAIL", name, "->", type(e).__name__, str(e).splitlines()[0])
    finally:
        conn.rollback()

E = ("INSERT INTO employees(full_name,employee_code,gender,birth_date,email,phone,position,department,hourly_rate) "
     "VALUES (%s,%s,'Nam','1990-01-01','a@b.co','0900','Dev','IT',50000) RETURNING id", )
def emp(code): return (E[0], (f"Nhân viên {code}", code))
NOW = "now()"
def acct(u, role="HR", eid="NULL"): return (f"INSERT INTO user_accounts(username,password_hash,role,employee_id,created_at) VALUES ('{u}','h','{role}',{eid},now())", None)

# ---- tài khoản
case("account: HR không cần employee_id", [acct("hr1")])
case("account: vai trò lạ bị từ chối", [acct("x1", "BOSS")], errors.CheckViolation)
case("account: EMPLOYEE bắt buộc employee_id", [acct("e1", "EMPLOYEE")], errors.CheckViolation)
case("account: username trùng không phân biệt hoa thường", [acct("Admin"), acct("aDMIN")], errors.UniqueViolation)
case("account: 1 nhân viên chỉ 1 tài khoản", [emp("T1"), ("INSERT INTO user_accounts(username,password_hash,role,employee_id,created_at) SELECT 'u1','h','EMPLOYEE',id,now() FROM employees WHERE employee_code='T1'", None),
     ("INSERT INTO user_accounts(username,password_hash,role,employee_id,created_at) SELECT 'u2','h','EMPLOYEE',id,now() FROM employees WHERE employee_code='T1'", None)], errors.UniqueViolation)
case("account: không xóa được nhân viên đang có tài khoản", [emp("T2"), ("INSERT INTO user_accounts(username,password_hash,role,employee_id,created_at) SELECT 'u3','h','EMPLOYEE',id,now() FROM employees WHERE employee_code='T2'", None),
     ("DELETE FROM employees WHERE employee_code='T2'", None)], errors.ForeignKeyViolation)

# ---- ngày lễ
case("holiday: trùng ngày bị từ chối", [("INSERT INTO holidays(holiday_date,name) VALUES ('2099-01-01','Tết')", None), ("INSERT INTO holidays(holiday_date,name) VALUES ('2099-01-01','Tết 2')", None)], errors.UniqueViolation)

# ---- nghỉ phép
def leave(code, s, e, status="PENDING", days=1, lt="ANNUAL"):
    decided = "now()" if status != "PENDING" else "NULL"
    return (f"INSERT INTO leave_requests(employee_id,leave_type_id,start_date,end_date,days,reason,status,requested_at,decided_at) "
            f"SELECT e.id,t.id,'{s}','{e}',{days},'lý do','{status}',now(),{decided} FROM employees e, leave_types t WHERE e.employee_code='{code}' AND t.code='{lt}'", None)
case("leave: đơn hợp lệ", [emp("L1"), leave("L1", "2099-03-01", "2099-03-02", days=2)])
case("leave: end < start bị từ chối", [emp("L2"), leave("L2", "2099-03-05", "2099-03-01")], errors.CheckViolation)
case("leave: days <= 0 bị từ chối", [emp("L3"), leave("L3", "2099-03-01", "2099-03-01", days=0)], errors.CheckViolation)
case("leave: trạng thái lạ bị từ chối", [emp("L4"), leave("L4", "2099-03-01", "2099-03-01", status="WAITING")], errors.CheckViolation)
case("leave: đã quyết định phải có decided_at (APPROVED không decided_at lỗi)", [emp("L5"),
     ("INSERT INTO leave_requests(employee_id,leave_type_id,start_date,end_date,days,reason,status,requested_at) SELECT e.id,t.id,'2099-04-01','2099-04-01',1,'x','APPROVED',now() FROM employees e,leave_types t WHERE e.employee_code='L5' AND t.code='SICK'", None)], errors.CheckViolation)
case("leave: 2 đơn PENDING/APPROVED trùng ngày bị chặn ở DB", [emp("L6"), leave("L6", "2099-05-01", "2099-05-05", days=5), leave("L6", "2099-05-05", "2099-05-07", "APPROVED", 3)], errors.ExclusionViolation)
case("leave: đơn liền kề (không trùng) được phép", [emp("L7"), leave("L7", "2099-05-01", "2099-05-05", days=5), leave("L7", "2099-05-06", "2099-05-07", days=2)])
case("leave: đơn đã REJECTED/CANCELLED không chặn đơn mới cùng ngày", [emp("L8"), leave("L8", "2099-06-01", "2099-06-03", "REJECTED", 3), leave("L8", "2099-06-01", "2099-06-03", "CANCELLED", 3), leave("L8", "2099-06-01", "2099-06-03", days=3)])
case("leave: khác nhân viên cùng ngày được phép", [emp("L9"), emp("L10"), leave("L9", "2099-07-01", "2099-07-02", days=2), leave("L10", "2099-07-01", "2099-07-02", days=2)])

# ---- thông báo
case("notification: người nhận phải tồn tại", [("INSERT INTO notifications(recipient_account_id,type,title,body,created_at) VALUES (999999,'X','t','b',now())", None)], errors.ForeignKeyViolation)

# ---- bảng lương
def run(period, status="DRAFT", ot=1.5, hol=1.0):
    fin = "now()" if status == "FINALIZED" else "NULL"
    return (f"INSERT INTO payroll_runs(period,status,overtime_multiplier,holiday_multiplier,created_by,created_at,finalized_at) VALUES ('{period}','{status}',{ot},{hol},'t',now(),{fin})", None)
case("payroll: kỳ hợp lệ", [run("2099-01")])
for bad in ("2099-13", "2099-1", "99-01", "2099/01", "abcd-ef"):
    case(f"payroll: định dạng kỳ sai '{bad}'", [run(bad)], errors.CheckViolation)
case("payroll: mỗi kỳ chỉ 1 bản nháp", [run("2099-02"), run("2099-02")], errors.UniqueViolation)
case("payroll: mỗi kỳ chỉ 1 bản đã chốt", [run("2099-03", "FINALIZED"), run("2099-03", "FINALIZED")], errors.UniqueViolation)
case("payroll: 1 nháp + 1 đã chốt cùng kỳ được phép", [run("2099-04"), run("2099-04", "FINALIZED")])
case("payroll: hệ số tăng ca < 1 bị từ chối", [run("2099-05", ot=0.5)], errors.CheckViolation)
case("payroll: FINALIZED phải có finalized_at", [("INSERT INTO payroll_runs(period,status,overtime_multiplier,holiday_multiplier,created_by,created_at) VALUES ('2099-06','FINALIZED',1.5,1,'t',now())", None)], errors.CheckViolation)
ITEM = ("INSERT INTO payroll_items(run_id,employee_id,employee_code,full_name,hourly_rate,scheduled_days,worked_days,absent_days,incomplete_days,pending_days,late_days,"
        "paid_leave_days,unpaid_leave_days,paid_holiday_days,regular_minutes,overtime_minutes,holiday_work_minutes,paid_leave_minutes,paid_holiday_minutes,"
        "regular_pay,overtime_pay,holiday_work_pay,leave_pay,holiday_pay,allowance_total,deduction_total,gross_pay,net_pay) "
        "SELECT r.id,e.id,e.employee_code,e.full_name,50000,1,1,0,0,0,0,0,0,0,480,0,0,0,0,400000,0,0,0,0,0,0,400000,400000 FROM payroll_runs r, employees e WHERE r.period='%s' AND r.status='DRAFT' AND e.employee_code='%s'")
case("payroll: item hợp lệ", [emp("P1"), run("2099-07"), (ITEM % ("2099-07", "P1"), None)])
case("payroll: 1 nhân viên chỉ 1 dòng lương mỗi run", [emp("P2"), run("2099-08"), (ITEM % ("2099-08", "P2"), None), (ITEM % ("2099-08", "P2"), None)], errors.UniqueViolation)
case("payroll: không xóa được run đang có item", [emp("P3"), run("2099-09"), (ITEM % ("2099-09", "P3"), None), ("DELETE FROM payroll_runs WHERE period='2099-09'", None)], errors.ForeignKeyViolation)
def adj(code, period, kind, amount): return (f"INSERT INTO payroll_adjustments(run_id,employee_id,kind,amount,note,created_by,created_at) SELECT r.id,e.id,'{kind}',{amount},'n','t',now() FROM payroll_runs r,employees e WHERE r.period='{period}' AND r.status='DRAFT' AND e.employee_code='{code}'", None)
case("payroll adj: khoản hợp lệ", [emp("P4"), run("2099-10"), adj("P4", "2099-10", "ALLOWANCE", 100000)])
case("payroll adj: số tiền <= 0 bị từ chối", [emp("P5"), run("2099-11"), adj("P5", "2099-11", "DEDUCTION", 0)], errors.CheckViolation)
case("payroll adj: loại lạ bị từ chối", [emp("P6"), run("2099-12"), adj("P6", "2099-12", "BONUS", 5)], errors.CheckViolation)

# ---- bảng cũ không bị đụng tới
cur = conn.cursor()
cur.execute("SELECT count(*) FROM information_schema.columns WHERE table_name='attendance_records'")
n = cur.fetchone()[0]
if n == 8: passed += 1; print("PASS legacy: attendance_records vẫn nguyên 8 cột")
else: failed += 1; print("FAIL legacy: attendance_records có", n, "cột")
conn.rollback()
print(f"\n== {passed} passed, {failed} failed ==")
sys.exit(1 if failed else 0)
