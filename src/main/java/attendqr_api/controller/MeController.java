package attendqr_api.controller;

import attendqr_api.entity.Employee;
import attendqr_api.repository.EmployeeRepository;
import attendqr_api.security.AuthPrincipal;
import attendqr_api.security.CurrentUser;
import attendqr_api.service.AttendanceViewService;
import attendqr_api.service.LeaveService;
import attendqr_api.service.PayrollService;
import attendqr_api.service.ReportService;
import attendqr_api.service.ScheduleService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Cổng thông tin nhân viên: CHỈ dữ liệu của chính tài khoản đang đăng nhập (employeeId lấy từ token, không nhận từ client). */
@RestController
@RequestMapping("/api/me")
public class MeController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final EmployeeRepository employees;
    private final AttendanceViewService view;
    private final ScheduleService schedule;
    private final LeaveService leave;
    private final PayrollService payroll;
    private final ReportService reports;

    public MeController(EmployeeRepository employees, AttendanceViewService view, ScheduleService schedule, LeaveService leave, PayrollService payroll, ReportService reports) {
        this.employees = employees; this.view = view; this.schedule = schedule; this.leave = leave; this.payroll = payroll; this.reports = reports;
    }

    @GetMapping("/profile")
    public Map<String, Object> profile(HttpServletRequest http) {
        AuthPrincipal me = CurrentUser.get(http);
        Employee e = employee(http);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("username", me.username()); m.put("role", me.role().name());
        m.put("employeeId", e.getId()); m.put("employeeCode", e.getEmployeeCode()); m.put("fullName", e.getFullName());
        m.put("department", e.getDepartment()); m.put("position", e.getPosition()); m.put("email", e.getEmail()); m.put("phone", e.getPhone());
        m.put("startDate", e.getStartDate()); m.put("status", e.getStatus());
        return m;   // không trả lương giờ ở hồ sơ; lương xem ở phiếu lương đã chốt
    }

    /** Ngày công của tôi trong khoảng (mặc định tháng hiện tại, tối đa 32 ngày) kèm thống kê. */
    @GetMapping("/attendance")
    public Map<String, Object> attendance(HttpServletRequest http, @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate f = from == null ? today.withDayOfMonth(1) : from, t = to == null ? today : to;
        if (t.isBefore(f) || f.plusDays(31).isBefore(t)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng ngày không hợp lệ (tối đa 32 ngày).");
        List<Map<String, Object>> rows = view.daily(f, t, CurrentUser.requireEmployeeId(http));
        Map<String, Long> counts = new TreeMap<>();
        for (Map<String, Object> r : rows) { String s = String.valueOf(r.get("displayStatus")); if (!"NO_SHIFT".equals(s)) counts.merge(s, 1L, Long::sum); }
        long worked = rows.stream().mapToLong(r -> r.get("workedMinutes") instanceof Number n ? n.longValue() : 0L).sum();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", f); out.put("to", t); out.put("days", rows); out.put("countsByStatus", counts); out.put("workedMinutes", worked);
        return out;
    }

    @GetMapping("/schedule")
    public List<Map<String, Object>> mySchedule(HttpServletRequest http, @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        LocalDate f = from == null ? LocalDate.now(ZONE) : from;
        return schedule.calendar(List.of(employee(http)), f, to == null ? f.plusDays(13) : to);
    }

    @GetMapping("/leave-balance")
    public List<Map<String, Object>> leaveBalance(HttpServletRequest http, @RequestParam(required = false) Integer year) {
        return leave.balance(CurrentUser.requireEmployeeId(http), year == null ? LocalDate.now(ZONE).getYear() : year);
    }

    @GetMapping("/payslips")
    public List<Map<String, Object>> payslips(HttpServletRequest http) { return payroll.payslips(CurrentUser.requireEmployeeId(http)); }

    /** Tải phiếu lương PDF của chính mình; chỉ kỳ đã chốt (kỳ nháp trả 404). */
    @GetMapping("/payslips/{runId}/pdf")
    public ResponseEntity<byte[]> payslipPdf(HttpServletRequest http, @PathVariable Integer runId) {
        Integer me = CurrentUser.requireEmployeeId(http);
        return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=\"phieu-luong-" + runId + ".pdf\"")
                .header("Content-Type", "application/pdf").body(reports.payslipPdf(runId, me, true));
    }

    private Employee employee(HttpServletRequest http) {
        return employees.findById(CurrentUser.requireEmployeeId(http)).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ nhân viên."));
    }
}
