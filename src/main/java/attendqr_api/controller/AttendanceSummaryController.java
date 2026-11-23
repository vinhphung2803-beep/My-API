package attendqr_api.controller;

import attendqr_api.entity.*;
import attendqr_api.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/attendance")
@CrossOrigin(origins = {"https://vinhphung2803-beep.github.io", "http://localhost:5500", "http://127.0.0.1:5500", "http://localhost:8080"})
public class AttendanceSummaryController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final EmployeeRepository employees;
    private final EmployeeShiftRepository assignments;
    private final WorkShiftRepository shifts;
    private final AttendanceRecordRepository records;
    private final AttendanceAdjustmentRepository adjustments;
    public AttendanceSummaryController(EmployeeRepository employees, EmployeeShiftRepository assignments, WorkShiftRepository shifts, AttendanceRecordRepository records, AttendanceAdjustmentRepository adjustments) {
        this.employees = employees; this.assignments = assignments; this.shifts = shifts; this.records = records; this.adjustments = adjustments;
    }

    @GetMapping("/daily")
    public List<Map<String, Object>> daily(@RequestParam LocalDate from, @RequestParam LocalDate to, @RequestParam(required = false) Integer employeeId) {
        if (to.isBefore(from) || to.isAfter(from.plusDays(31))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng báo cáo tối đa 32 ngày.");
        List<Employee> targets = employeeId == null ? employees.findAll() : List.of(employees.findById(employeeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên.")));
        List<Map<String, Object>> result = new ArrayList<>();
        for (Employee employee : targets) {
            if (!"Đang làm việc".equals(employee.getStatus())) continue;
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) result.add(summarize(employee, date));
        }
        return result;
    }


    @GetMapping("/monthly")
    public Map<String, Object> monthly(@RequestParam YearMonth month, @RequestParam(required = false) Integer employeeId) {
        List<Map<String, Object>> days = daily(month.atDay(1), month.atEndOfMonth(), employeeId);
        Map<String, Map<String, Object>> totals = new LinkedHashMap<>();
        for (Map<String, Object> day : days) {
            String key = String.valueOf(day.get("employeeId"));
            Map<String, Object> total = totals.computeIfAbsent(key, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("employeeId", day.get("employeeId")); m.put("employeeCode", day.get("employeeCode")); m.put("fullName", day.get("fullName"));
                m.put("scheduledDays", 0); m.put("onTimeDays", 0); m.put("lateDays", 0); m.put("earlyLeaveDays", 0); m.put("absentDays", 0); m.put("incompleteDays", 0); m.put("pendingDays", 0); m.put("scheduledDaysFuture", 0); m.put("workedMinutes", 0L);
                return m;
            });
            String status = String.valueOf(day.get("status"));
            if (!"NO_SHIFT".equals(status) && !"SHIFT_CONFLICT".equals(status) && !"SHIFT_NOT_FOUND".equals(status)) total.put("scheduledDays", (Integer) total.get("scheduledDays") + 1);
            if ("ON_TIME".equals(status)) total.put("onTimeDays", (Integer) total.get("onTimeDays") + 1);
            if ("LATE".equals(status) || "LATE_AND_EARLY".equals(status)) total.put("lateDays", (Integer) total.get("lateDays") + 1);
            if ("EARLY_LEAVE".equals(status) || "LATE_AND_EARLY".equals(status)) total.put("earlyLeaveDays", (Integer) total.get("earlyLeaveDays") + 1);
            if ("ABSENT".equals(status)) total.put("absentDays", (Integer) total.get("absentDays") + 1);
            if ("INCOMPLETE".equals(status) || "IN_PROGRESS".equals(status)) total.put("incompleteDays", (Integer) total.get("incompleteDays") + 1);
            if ("PENDING".equals(status)) total.put("pendingDays", (Integer) total.get("pendingDays") + 1);
            if ("SCHEDULED".equals(status)) total.put("scheduledDaysFuture", (Integer) total.get("scheduledDaysFuture") + 1);
            total.put("workedMinutes", ((Number) total.get("workedMinutes")).longValue() + ((Number) day.getOrDefault("workedMinutes", 0)).longValue());
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("month", month.toString()); response.put("employees", new ArrayList<>(totals.values()));
        return response;
    }

    private Map<String, Object> summarize(Employee employee, LocalDate date) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("employeeId", employee.getId()); row.put("employeeCode", employee.getEmployeeCode()); row.put("fullName", employee.getFullName()); row.put("workDate", date);
        List<EmployeeShift> assigned = assignments.findAssignmentsForDate(employee.getId(), date);
        if (assigned.isEmpty()) { row.put("status", "NO_SHIFT"); return row; }
        if (assigned.size() > 1) { row.put("status", "SHIFT_CONFLICT"); return row; }
        WorkShift shift = shifts.findById(assigned.get(0).getShiftId()).orElse(null);
        if (shift == null) { row.put("status", "SHIFT_NOT_FOUND"); return row; }
        OffsetDateTime shiftStart = date.atTime(shift.getStartTime()).atZone(ZONE).toOffsetDateTime();
        LocalDate endDate = shift.getEndTime().isBefore(shift.getStartTime()) ? date.plusDays(1) : date;
        OffsetDateTime shiftEnd = endDate.atTime(shift.getEndTime()).atZone(ZONE).toOffsetDateTime();
        List<AttendanceRecord> punches = records.findByEmployeeIdAndCheckTimeBetweenOrderByCheckTimeAsc(employee.getId(), shiftStart.minusHours(4), shiftEnd.plusHours(4));
        OffsetDateTime checkIn = punches.stream().filter(p -> "CHECK_IN".equals(p.getAttendanceType())).map(AttendanceRecord::getCheckTime).findFirst().orElse(null);
        OffsetDateTime checkOut = punches.stream().filter(p -> "CHECK_OUT".equals(p.getAttendanceType())).map(AttendanceRecord::getCheckTime).reduce((a,b) -> b).orElse(null);
        AttendanceAdjustment adjustment = adjustments.findFirstByEmployeeIdAndWorkDateOrderByAdjustedAtDesc(employee.getId(), date).orElse(null);
        boolean adjusted = adjustment != null;
        if (adjustment != null) {
            if (adjustment.getAdjustedCheckIn() != null) checkIn = adjustment.getAdjustedCheckIn();
            if (adjustment.getAdjustedCheckOut() != null) checkOut = adjustment.getAdjustedCheckOut();
        }
        row.put("shiftId", shift.getId()); row.put("shiftCode", shift.getShiftCode()); row.put("shiftName", shift.getShiftName());
        row.put("scheduledStart", shiftStart); row.put("scheduledEnd", shiftEnd); row.put("checkIn", checkIn); row.put("checkOut", checkOut); row.put("adjusted", adjusted);
        if (adjustment != null) { row.put("adjustmentReason", adjustment.getReason()); row.put("adjustedBy", adjustment.getAdjustedBy()); }
        OffsetDateTime now = OffsetDateTime.now(ZONE);
        if (checkIn == null && checkOut == null) {
            String emptyStatus = date.isAfter(now.toLocalDate()) ? "SCHEDULED" : (date.equals(now.toLocalDate()) && now.isBefore(shiftEnd) ? "PENDING" : "ABSENT");
            row.put("status", emptyStatus); row.put("workedMinutes", 0); return row;
        }
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            String partialStatus = checkIn != null && now.isBefore(shiftEnd) && date.equals(now.toLocalDate()) ? "IN_PROGRESS" : "INCOMPLETE";
            row.put("status", partialStatus); row.put("workedMinutes", 0); return row;
        }
        boolean late = checkIn.isAfter(shiftStart.plusMinutes(shift.getLateGraceMinutes()));
        boolean early = checkOut.isBefore(shiftEnd.minusMinutes(shift.getEarlyLeaveGraceMinutes()));
        String status = late && early ? "LATE_AND_EARLY" : late ? "LATE" : early ? "EARLY_LEAVE" : "ON_TIME";
        long minutes = Math.max(0, Duration.between(checkIn, checkOut).toMinutes() - shift.getBreakMinutes());
        row.put("status", status); row.put("lateMinutes", late ? Duration.between(shiftStart, checkIn).toMinutes() : 0);
        row.put("earlyLeaveMinutes", early ? Duration.between(checkOut, shiftEnd).toMinutes() : 0); row.put("workedMinutes", minutes);
        return row;
    }
}
