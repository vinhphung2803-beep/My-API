package attendqr_api.controller;

import attendqr_api.entity.AttendanceAdjustment;
import attendqr_api.repository.AttendanceAdjustmentRepository;
import attendqr_api.repository.EmployeeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.Map;

@RestController
@RequestMapping("/api/attendance/adjustments")
@CrossOrigin(origins = {"https://vinhphung2803-beep.github.io", "http://localhost:5500", "http://127.0.0.1:5500", "http://localhost:8080"})
public class AttendanceAdjustmentController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final AttendanceAdjustmentRepository adjustments;
    private final EmployeeRepository employees;
    public AttendanceAdjustmentController(AttendanceAdjustmentRepository adjustments, EmployeeRepository employees) { this.adjustments = adjustments; this.employees = employees; }

    @PutMapping
    public AttendanceAdjustment upsert(@RequestBody Map<String, String> body) {
        Integer employeeId = parseInt(body.get("employeeId"), "employeeId");
        LocalDate date;
        try { date = LocalDate.parse(body.get("workDate")); } catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "workDate phải có định dạng yyyy-MM-dd."); }
        if (!employees.existsById(employeeId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên.");
        String reason = body.getOrDefault("reason", "").trim();
        String adjustedBy = body.getOrDefault("adjustedBy", "").trim();
        if (reason.isBlank() || adjustedBy.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phải nhập lý do và người điều chỉnh HR.");
        OffsetDateTime in = parseTime(body.get("adjustedCheckIn"));
        OffsetDateTime out = parseTime(body.get("adjustedCheckOut"));
        if (in == null && out == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phải cung cấp ít nhất giờ vào hoặc giờ ra điều chỉnh.");
        if (in != null && out != null && !out.isAfter(in)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giờ ra phải sau giờ vào.");
        AttendanceAdjustment a = new AttendanceAdjustment();
        a.setEmployeeId(employeeId); a.setWorkDate(date); a.setAdjustedCheckIn(in); a.setAdjustedCheckOut(out);
        a.setReason(reason); a.setAdjustedBy(adjustedBy); a.setAdjustedAt(OffsetDateTime.now(ZONE));
        return adjustments.save(a);
    }

    @GetMapping
    public AttendanceAdjustment get(@RequestParam Integer employeeId, @RequestParam LocalDate workDate) {
        return adjustments.findFirstByEmployeeIdAndWorkDateOrderByAdjustedAtDesc(employeeId, workDate).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ngày công chưa có điều chỉnh."));
    }

    private Integer parseInt(String v, String field) { try { return Integer.valueOf(v); } catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " không hợp lệ."); } }
    private OffsetDateTime parseTime(String v) { if (v == null || v.isBlank()) return null; try { return OffsetDateTime.parse(v).withOffsetSameInstant(ZONE.getRules().getOffset(Instant.now())); } catch (Exception e) { try { return LocalDateTime.parse(v).atZone(ZONE).toOffsetDateTime(); } catch (Exception ignored) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giờ điều chỉnh phải là ISO datetime, ví dụ 2026-11-16T08:00:00+07:00."); } } }
}
