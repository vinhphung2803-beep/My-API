package attendqr_api.service;

import attendqr_api.core.DayClassifier;
import attendqr_api.entity.Employee;
import attendqr_api.entity.LeaveRequest;
import attendqr_api.entity.PayrollRun;
import attendqr_api.repository.EmployeeRepository;
import attendqr_api.repository.LeaveRequestRepository;
import attendqr_api.repository.PayrollItemRepository;
import attendqr_api.repository.PayrollRunRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** Thống kê cho dashboard quản trị: toàn bộ lấy từ dữ liệu thật (chấm công, nghỉ phép, lương), không có số liệu mẫu. */
@Service
public class DashboardService {
    private static final String ACTIVE = "Đang làm việc";
    private final EmployeeRepository employees;
    private final AttendanceViewService view;
    private final LeaveRequestRepository leaves;
    private final LeaveService leaveService;
    private final PayrollRunRepository runs;
    private final PayrollItemRepository payrollItems;

    public DashboardService(EmployeeRepository employees, AttendanceViewService view, LeaveRequestRepository leaves, LeaveService leaveService,
                            PayrollRunRepository runs, PayrollItemRepository payrollItems) {
        this.employees = employees; this.view = view; this.leaves = leaves; this.leaveService = leaveService; this.runs = runs; this.payrollItems = payrollItems;
    }

    public Map<String, Object> summary(LocalDate date) {
        List<Employee> all = employees.findAll();
        List<Employee> active = all.stream().filter(e -> ACTIVE.equals(e.getStatus())).toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("date", date);

        Map<String, Object> hc = new LinkedHashMap<>();
        hc.put("total", all.size()); hc.put("active", active.size());
        hc.put("byDepartment", active.stream().collect(Collectors.groupingBy(e -> e.getDepartment() == null ? "(chưa có)" : e.getDepartment(), TreeMap::new, Collectors.counting())));
        out.put("headcount", hc);

        List<Map<String, Object>> today = view.daily(date, date, null);
        out.put("today", todayStats(today));
        out.put("departments", departmentStats(today));
        out.put("recentCheckIns", recent(today));
        out.put("trend7Days", trend(date));
        out.put("monthToDate", monthToDate(date));

        Map<String, Object> lv = new LinkedHashMap<>();
        lv.put("pendingCount", leaves.countByStatus(LeaveRequest.PENDING));
        List<LeaveRequest> pending = leaves.findByStatusOrderByRequestedAtAsc(LeaveRequest.PENDING);
        lv.put("pending", leaveService.views(pending.subList(0, Math.min(5, pending.size()))));
        lv.put("onLeaveToday", today.stream().filter(r -> "ON_LEAVE".equals(r.get("displayStatus")))
                .map(r -> Map.of("employeeCode", r.get("employeeCode"), "fullName", r.get("fullName"), "leaveType", String.valueOf(r.get("leaveType")))).toList());
        out.put("leave", lv);

        List<PayrollRun> all2 = runs.findAllByOrderByPeriodDescIdDesc();
        Map<String, Object> pr = new LinkedHashMap<>();
        if (!all2.isEmpty()) {
            PayrollRun last = all2.get(0);
            pr.put("period", last.getPeriod()); pr.put("status", last.getStatus()); pr.put("runId", last.getId());
            pr.put("totals", PayrollService.totals(payrollItems.findByRunIdOrderByEmployeeCode(last.getId())));
        }
        out.put("payroll", pr);
        return out;
    }

    private static Map<String, Object> todayStats(List<Map<String, Object>> rows) {
        Map<String, Long> by = rows.stream().filter(r -> !"NO_SHIFT".equals(r.get("displayStatus")))
                .collect(Collectors.groupingBy(r -> String.valueOf(r.get("displayStatus")), TreeMap::new, Collectors.counting()));
        long scheduled = by.values().stream().mapToLong(Long::longValue).sum();
        long present = rows.stream().filter(r -> DayClassifier.isPresent(String.valueOf(r.get("displayStatus")))).count();
        long late = by.getOrDefault("LATE", 0L) + by.getOrDefault("LATE_AND_EARLY", 0L);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("scheduled", scheduled); m.put("present", present); m.put("late", late);
        m.put("absent", by.getOrDefault("ABSENT", 0L)); m.put("onLeave", by.getOrDefault("ON_LEAVE", 0L)); m.put("holiday", by.getOrDefault("HOLIDAY", 0L));
        m.put("incomplete", by.getOrDefault("INCOMPLETE", 0L)); m.put("notYetStarted", by.getOrDefault("PENDING", 0L) + by.getOrDefault("SCHEDULED", 0L));
        m.put("byStatus", by);
        return m;
    }

    private List<Map<String, Object>> departmentStats(List<Map<String, Object>> rows) {
        Map<Integer, String> dept = employees.findAll().stream().collect(Collectors.toMap(Employee::getId, e -> e.getDepartment() == null ? "(chưa có)" : e.getDepartment()));
        Map<String, long[]> acc = new TreeMap<>();   // [scheduled, present, absent]
        for (Map<String, Object> r : rows) {
            String st = String.valueOf(r.get("displayStatus"));
            if ("NO_SHIFT".equals(st)) continue;
            long[] a = acc.computeIfAbsent(dept.getOrDefault((Integer) r.get("employeeId"), "(chưa có)"), k -> new long[3]);
            a[0]++; if (DayClassifier.isPresent(st)) a[1]++; if ("ABSENT".equals(st)) a[2]++;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        acc.forEach((k, a) -> out.add(new LinkedHashMap<>(Map.of("department", k, "scheduled", a[0], "present", a[1], "absent", a[2]))));
        return out;
    }

    private static List<Map<String, Object>> recent(List<Map<String, Object>> rows) {
        return rows.stream().filter(r -> r.get("checkIn") instanceof OffsetDateTime)
                .sorted(Comparator.comparing((Map<String, Object> r) -> (OffsetDateTime) r.get("checkIn")).reversed()).limit(10)
                .map(r -> { Map<String, Object> m = new LinkedHashMap<>(); m.put("employeeCode", r.get("employeeCode")); m.put("fullName", r.get("fullName"));
                    m.put("checkIn", r.get("checkIn")); m.put("checkOut", r.get("checkOut")); m.put("status", r.get("displayStatus")); return m; }).toList();
    }

    private List<Map<String, Object>> trend(LocalDate end) {
        LocalDate start = end.minusDays(6);
        Map<LocalDate, long[]> byDay = new TreeMap<>();   // [scheduled, present, late, absent]
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) byDay.put(d, new long[4]);
        for (Map<String, Object> r : view.daily(start, end, null)) {
            String st = String.valueOf(r.get("displayStatus"));
            if ("NO_SHIFT".equals(st) || "SHIFT_CONFLICT".equals(st) || "SHIFT_NOT_FOUND".equals(st)) continue;
            long[] a = byDay.get((LocalDate) r.get("workDate"));
            a[0]++; if (DayClassifier.isPresent(st)) a[1]++; if ("LATE".equals(st) || "LATE_AND_EARLY".equals(st)) a[2]++; if ("ABSENT".equals(st)) a[3]++;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        byDay.forEach((d, a) -> { Map<String, Object> m = new LinkedHashMap<>(); m.put("date", d); m.put("scheduled", a[0]); m.put("present", a[1]); m.put("late", a[2]); m.put("absent", a[3]); out.add(m); });
        return out;
    }

    private Map<String, Object> monthToDate(LocalDate date) {
        LocalDate start = date.withDayOfMonth(1);
        long scheduled = 0, worked = 0, late = 0, absent = 0, onLeave = 0;
        for (Map<String, Object> r : view.daily(start, date, null)) {
            String st = String.valueOf(r.get("displayStatus"));
            if ("NO_SHIFT".equals(st) || "SHIFT_CONFLICT".equals(st) || "SHIFT_NOT_FOUND".equals(st)) continue;
            scheduled++;
            if (Set.of("ON_TIME", "LATE", "EARLY_LEAVE", "LATE_AND_EARLY").contains(st)) worked++;
            if ("LATE".equals(st) || "LATE_AND_EARLY".equals(st)) late++;
            if ("ABSENT".equals(st)) absent++;
            if ("ON_LEAVE".equals(st)) onLeave++;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("from", start); m.put("to", date); m.put("scheduledDays", scheduled); m.put("workedDays", worked); m.put("lateDays", late);
        m.put("absentDays", absent); m.put("onLeaveDays", onLeave);
        return m;
    }
}
