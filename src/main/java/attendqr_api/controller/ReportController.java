package attendqr_api.controller;

import attendqr_api.core.report.ReportTable;
import attendqr_api.service.ReportService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.YearMonth;

/** Xuất báo cáo Excel/PDF cho HR/ADMIN. Dùng ?format=xlsx|pdf (mặc định xlsx). Chỉ đọc dữ liệu. */
@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportService reports;
    public ReportController(ReportService reports) { this.reports = reports; }

    @GetMapping("/attendance-monthly")
    public ResponseEntity<byte[]> attendanceMonthly(@RequestParam String month, @RequestParam(required = false) String department, @RequestParam(defaultValue = "xlsx") String format) {
        YearMonth ym;
        try { ym = YearMonth.parse(month); } catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "month phải có dạng yyyy-MM."); }
        return file(reports.attendanceMonthly(ym, department), format, "cham-cong-" + ym);
    }

    @GetMapping("/attendance-detail")
    public ResponseEntity<byte[]> attendanceDetail(@RequestParam LocalDate from, @RequestParam LocalDate to, @RequestParam(required = false) Integer employeeId, @RequestParam(defaultValue = "xlsx") String format) {
        return file(reports.attendanceDetail(from, to, employeeId), format, "chi-tiet-cong-" + from + "_" + to);
    }

    @GetMapping("/payroll/{runId}")
    public ResponseEntity<byte[]> payroll(@PathVariable Integer runId, @RequestParam(defaultValue = "xlsx") String format) {
        ReportTable t = reports.payroll(runId);
        return file(t, format, "bang-luong-" + runId);
    }

    @GetMapping("/payslip/{runId}/{employeeId}")
    public ResponseEntity<byte[]> payslip(@PathVariable Integer runId, @PathVariable Integer employeeId) {
        return pdf(reports.payslipPdf(runId, employeeId, false), "phieu-luong-" + runId + "-" + employeeId);
    }

    @GetMapping("/leave")
    public ResponseEntity<byte[]> leave(@RequestParam LocalDate from, @RequestParam LocalDate to, @RequestParam(required = false) String status, @RequestParam(defaultValue = "xlsx") String format) {
        return file(reports.leave(from, to, status), format, "nghi-phep-" + from + "_" + to);
    }

    private ResponseEntity<byte[]> file(ReportTable t, String format, String baseName) {
        String f = format == null ? "xlsx" : format.trim().toLowerCase();
        byte[] body = reports.render(t, f);
        return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=\"" + baseName + "." + f + "\"")
                .header("Content-Type", ReportService.contentType(f)).body(body);
    }
    static ResponseEntity<byte[]> pdf(byte[] body, String baseName) {
        return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=\"" + baseName + ".pdf\"").header("Content-Type", "application/pdf").body(body);
    }
}
