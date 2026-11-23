package attendqr_api.controller;

import attendqr_api.entity.PayrollAdjustment;
import attendqr_api.entity.PayrollRun;
import attendqr_api.security.CurrentUser;
import attendqr_api.service.PayrollService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Bảng lương: HR/ADMIN tạo và chỉnh bản nháp; chỉ ADMIN được chốt (xem AccessRules). */
@RestController
@RequestMapping("/api/payroll")
public class PayrollController {
    private final PayrollService service;
    public PayrollController(PayrollService service) { this.service = service; }

    @GetMapping("/runs")
    public List<PayrollRun> runs() { return service.listRuns(); }

    /** Tạo mới hoặc tính lại bản nháp của kỳ (không ghi đè bản đã chốt). */
    @PostMapping("/runs") @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> generate(HttpServletRequest http, @RequestBody Map<String, Object> b) {
        PayrollRun run = service.generate(String.valueOf(b.get("period")), dec(b.get("overtimeMultiplier"), "overtimeMultiplier"),
                dec(b.get("holidayMultiplier"), "holidayMultiplier"), b.get("note") == null ? null : String.valueOf(b.get("note")), CurrentUser.get(http).actor());
        return service.detail(run.getId());
    }

    @GetMapping("/runs/{id}")
    public Map<String, Object> detail(@PathVariable Integer id) { return service.detail(id); }

    @PostMapping("/runs/{id}/finalize")
    public Map<String, Object> finalizeRun(HttpServletRequest http, @PathVariable Integer id, @RequestBody(required = false) Map<String, Object> b) {
        boolean force = b != null && Boolean.parseBoolean(String.valueOf(b.get("force")));
        return service.detail(service.finalizeRun(id, CurrentUser.get(http).actor(), force).getId());
    }

    @PostMapping("/runs/{id}/adjustments") @ResponseStatus(HttpStatus.CREATED)
    public PayrollAdjustment addAdjustment(HttpServletRequest http, @PathVariable Integer id, @RequestBody Map<String, Object> b) {
        Integer employeeId;
        try { employeeId = Integer.valueOf(String.valueOf(b.get("employeeId"))); } catch (NumberFormatException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "employeeId không hợp lệ."); }
        return service.addAdjustment(id, employeeId, String.valueOf(b.get("kind")), dec(b.get("amount"), "amount"),
                b.get("note") == null ? null : String.valueOf(b.get("note")), CurrentUser.get(http).actor());
    }

    @DeleteMapping("/runs/{id}/adjustments/{adjustmentId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAdjustment(@PathVariable Integer id, @PathVariable Integer adjustmentId) { service.deleteAdjustment(id, adjustmentId); }

    private static BigDecimal dec(Object v, String field) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        try { return new BigDecimal(String.valueOf(v)); } catch (NumberFormatException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " phải là số."); }
    }
}
