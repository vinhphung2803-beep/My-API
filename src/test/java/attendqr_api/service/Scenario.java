package attendqr_api.service;

import attendqr_api.controller.AttendanceSummaryController;
import attendqr_api.core.Role;
import attendqr_api.entity.*;
import attendqr_api.repository.*;
import attendqr_api.security.AuthPrincipal;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/**
 * Dữ liệu kịch bản dùng chung (kỳ 2026-09), chạy trên logic chấm công THẬT. Alice (IT) có ca 09-01..09-10:
 *  d1 đúng giờ | d2 muộn | d3 tăng ca | d4 vắng | d5 thiếu giờ ra | d6 nghỉ phép năm (duyệt) | d7 lễ không đi | d8 lễ đi làm | d9 nghỉ không lương | d10 HR điều chỉnh.
 * Carol (Kế toán) có cùng ca nhưng không chấm công nào => vắng các ngày thường. Bob đang làm việc nhưng không có ca.
 * Carol có 1 đơn nghỉ PENDING 2026-09-15.
 */
final class Scenario {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    final Fakes.Repo<Employee> empRows = new Fakes.Repo<>();
    final Fakes.Repo<WorkShift> shiftRows = new Fakes.Repo<>();
    final Fakes.Repo<EmployeeShift> asgRows = new Fakes.Repo<>();
    final Fakes.Repo<AttendanceRecord> recRows = new Fakes.Repo<>();
    final Fakes.Repo<AttendanceAdjustment> adjRows = new Fakes.Repo<>();
    final Fakes.Repo<Holiday> holRows = new Fakes.Repo<>();
    final Fakes.Repo<LeaveType> typeRows = new Fakes.Repo<>();
    final Fakes.Repo<LeaveRequest> leaveRows = new Fakes.Repo<>();
    final Fakes.Repo<PayrollRun> runRows = new Fakes.Repo<>();
    final Fakes.Repo<PayrollItem> itemRows = new Fakes.Repo<>();
    final Fakes.Repo<PayrollAdjustment> padjRows = new Fakes.Repo<>();
    final Fakes.Repo<Notification> notiRows = new Fakes.Repo<>();
    final Fakes.Repo<UserAccount> accRows = new Fakes.Repo<>();

    final Employee alice, bob, carol;
    final AttendanceSummaryController summary;
    final AttendanceViewService view;
    final LeaveService leaveService;
    final PayrollService payroll;
    final DashboardService dashboard;
    final ScheduleService schedule;
    final ReportService reports;
    final AuthPrincipal aliceP, adminP;

    static OffsetDateTime at(int day, int h, int m) { return LocalDate.of(2026, 9, day).atTime(h, m).atZone(ZONE).toOffsetDateTime(); }
    static LocalDate d(int day) { return LocalDate.of(2026, 9, day); }

    Scenario() {
        asgRows.query("findAssignmentsForDate", a -> asgRows.rows.stream().filter(r -> r.getEmployeeId().equals(a[0])
                && !((LocalDate) a[1]).isBefore(r.getEffectiveFrom()) && (r.getEffectiveTo() == null || !((LocalDate) a[1]).isAfter(r.getEffectiveTo()))).toList());
        asgRows.query("findByEmployeeIdOrderByEffectiveFromDesc", a -> asgRows.rows.stream().filter(r -> r.getEmployeeId().equals(a[0])).toList());
        recRows.query("findByEmployeeIdAndCheckTimeBetweenOrderByCheckTimeAsc", a -> recRows.rows.stream().filter(r -> r.getEmployeeId().equals(a[0])
                && !r.getCheckTime().isBefore((OffsetDateTime) a[1]) && !r.getCheckTime().isAfter((OffsetDateTime) a[2])).sorted(Comparator.comparing(AttendanceRecord::getCheckTime)).toList());
        adjRows.query("findFirstByEmployeeIdAndWorkDateOrderByAdjustedAtDesc", a -> adjRows.rows.stream()
                .filter(r -> r.getEmployeeId().equals(a[0]) && r.getWorkDate().equals(a[1])).max(Comparator.comparing(AttendanceAdjustment::getAdjustedAt)));
        holRows.query("findByHolidayDateBetweenOrderByHolidayDate", a -> holRows.rows.stream()
                .filter(h -> !h.getHolidayDate().isBefore((LocalDate) a[0]) && !h.getHolidayDate().isAfter((LocalDate) a[1])).toList());
        leaveRows.query("findByStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual", a -> leaveRows.rows.stream()
                .filter(r -> ((Collection<?>) a[0]).contains(r.getStatus()) && !r.getEndDate().isBefore((LocalDate) a[1]) && !r.getStartDate().isAfter((LocalDate) a[2])).toList());
        leaveRows.query("countByStatus", a -> leaveRows.rows.stream().filter(r -> r.getStatus().equals(a[0])).count());
        leaveRows.query("findByStatusOrderByRequestedAtAsc", a -> leaveRows.rows.stream().filter(r -> r.getStatus().equals(a[0])).sorted(Comparator.comparing(LeaveRequest::getRequestedAt)).toList());
        leaveRows.query("findByEmployeeIdAndStartDateBetween", a -> leaveRows.rows.stream().filter(r -> r.getEmployeeId().equals(a[0])
                && !r.getStartDate().isBefore((LocalDate) a[1]) && !r.getStartDate().isAfter((LocalDate) a[2])).toList());
        typeRows.query("findByActiveTrueOrderByName", a -> typeRows.rows.stream().filter(LeaveType::getActive).toList());
        runRows.query("findByPeriodAndStatus", a -> runRows.rows.stream().filter(r -> r.getPeriod().equals(a[0]) && r.getStatus().equals(a[1])).findFirst());
        runRows.query("findAllByOrderByPeriodDescIdDesc", a -> runRows.rows.stream().sorted(Comparator.comparing(PayrollRun::getPeriod).reversed()).toList());
        itemRows.query("findByRunIdOrderByEmployeeCode", a -> itemRows.rows.stream().filter(i -> i.getRunId().equals(a[0])).sorted(Comparator.comparing(PayrollItem::getEmployeeCode)).toList());
        itemRows.query("findByRunIdAndEmployeeId", a -> itemRows.rows.stream().filter(i -> i.getRunId().equals(a[0]) && i.getEmployeeId().equals(a[1])).toList());
        itemRows.query("findByEmployeeId", a -> itemRows.rows.stream().filter(i -> i.getEmployeeId().equals(a[0])).toList());
        padjRows.query("findByRunIdOrderByCreatedAtAsc", a -> padjRows.rows.stream().filter(x -> x.getRunId().equals(a[0])).toList());
        padjRows.query("findByRunIdAndEmployeeId", a -> padjRows.rows.stream().filter(x -> x.getRunId().equals(a[0]) && x.getEmployeeId().equals(a[1])).toList());
        accRows.query("findByEmployeeId", a -> accRows.rows.stream().filter(x -> Objects.equals(x.getEmployeeId(), a[0])).findFirst());
        accRows.query("findByRoleInAndActiveTrue", a -> accRows.rows.stream().filter(x -> ((Collection<?>) a[0]).contains(x.getRole()) && x.getActive()).toList());

        EmployeeRepository employees = Fakes.proxy(EmployeeRepository.class, empRows);
        WorkShiftRepository shifts = Fakes.proxy(WorkShiftRepository.class, shiftRows);
        EmployeeShiftRepository assignments = Fakes.proxy(EmployeeShiftRepository.class, asgRows);
        AttendanceRecordRepository records = Fakes.proxy(AttendanceRecordRepository.class, recRows);
        AttendanceAdjustmentRepository adjustments = Fakes.proxy(AttendanceAdjustmentRepository.class, adjRows);
        HolidayRepository holidays = Fakes.proxy(HolidayRepository.class, holRows);
        LeaveTypeRepository types = Fakes.proxy(LeaveTypeRepository.class, typeRows);
        LeaveRequestRepository leaves = Fakes.proxy(LeaveRequestRepository.class, leaveRows);

        alice = emp(employees, "A001", "Alice", "IT"); bob = emp(employees, "B002", "Bob", "IT"); carol = emp(employees, "C003", "Carol", "Kế toán");
        WorkShift s = new WorkShift(); s.setShiftCode("HC"); s.setShiftName("Hành chính"); s.setStartTime(LocalTime.of(8, 0)); s.setEndTime(LocalTime.of(17, 0));
        s.setBreakMinutes(60); s.setLateGraceMinutes(5); s.setEarlyLeaveGraceMinutes(5); s.setActive(true); shifts.save(s);
        for (Employee e : List.of(alice, carol)) {
            EmployeeShift a = new EmployeeShift(); a.setEmployeeId(e.getId()); a.setShiftId(s.getId()); a.setEffectiveFrom(d(1)); a.setEffectiveTo(d(10)); assignments.save(a);
        }
        punch(records, 1, 8, 0, 17, 0); punch(records, 2, 8, 20, 17, 0); punch(records, 3, 8, 0, 19, 0); punch(records, 8, 8, 0, 17, 0);
        AttendanceRecord only = new AttendanceRecord(); only.setEmployeeId(alice.getId()); only.setAttendanceType("CHECK_IN"); only.setCheckTime(at(5, 8, 0)); only.setSource("TEST"); records.save(only);
        AttendanceAdjustment adj = new AttendanceAdjustment(); adj.setEmployeeId(alice.getId()); adj.setWorkDate(d(10)); adj.setAdjustedCheckIn(at(10, 8, 0)); adj.setAdjustedCheckOut(at(10, 17, 0));
        adj.setReason("Quên chấm"); adj.setAdjustedBy("hr1"); adj.setAdjustedAt(OffsetDateTime.now()); adjustments.save(adj);
        LeaveType annual = type(types, "ANNUAL", "Phép năm", true), unpaid = type(types, "UNPAID", "Không lương", false);
        leave(leaves, alice, annual, 6, 6, LeaveRequest.APPROVED); leave(leaves, alice, unpaid, 9, 9, LeaveRequest.APPROVED); leave(leaves, carol, annual, 15, 15, LeaveRequest.PENDING);
        for (int day : new int[]{7, 8}) { Holiday h = new Holiday(); h.setHolidayDate(d(day)); h.setName("Lễ " + day); h.setPaid(true); holidays.save(h); }
        UserAccount aliceAcc = account("alice", "EMPLOYEE", alice.getId()), adminAcc = account("admin", "ADMIN", null);
        aliceP = new AuthPrincipal(aliceAcc.getId(), "alice", Role.EMPLOYEE, alice.getId());
        adminP = new AuthPrincipal(adminAcc.getId(), "admin", Role.ADMIN, null);

        summary = new AttendanceSummaryController(employees, assignments, shifts, records, adjustments);
        view = new AttendanceViewService(summary, holidays, leaves, types);
        NotificationService noti = new NotificationService(Fakes.proxy(NotificationRepository.class, notiRows), Fakes.proxy(UserAccountRepository.class, accRows));
        leaveService = new LeaveService(leaves, types, employees, assignments, holidays, noti);
        PayrollRunRepository runs = Fakes.proxy(PayrollRunRepository.class, runRows);
        PayrollItemRepository items = Fakes.proxy(PayrollItemRepository.class, itemRows);
        payroll = new PayrollService(summary, employees, shifts, holidays, leaves, types, runs, items, Fakes.proxy(PayrollAdjustmentRepository.class, padjRows), noti);
        dashboard = new DashboardService(employees, view, leaves, leaveService, runs, items);
        schedule = new ScheduleService(employees, assignments, shifts, holidays, leaves, types);
        reports = new ReportService(view, employees, leaves, types, runs, items, Fakes.proxy(PayrollAdjustmentRepository.class, padjRows));
    }

    private Employee emp(EmployeeRepository r, String code, String name, String dept) {
        Employee e = new Employee(); e.setEmployeeCode(code); e.setFullName(name); e.setStatus("Đang làm việc"); e.setHourlyRate(new BigDecimal("50000")); e.setDepartment(dept);
        e.setPosition("NV"); e.setEmail(code.toLowerCase() + "@x.vn"); e.setPhone("0900000000");
        return r.save(e);
    }
    private void punch(AttendanceRecordRepository r, int day, int h1, int m1, int h2, int m2) {
        for (Object[] p : new Object[][]{{"CHECK_IN", at(day, h1, m1)}, {"CHECK_OUT", at(day, h2, m2)}}) {
            AttendanceRecord x = new AttendanceRecord(); x.setEmployeeId(alice.getId()); x.setAttendanceType((String) p[0]); x.setCheckTime((OffsetDateTime) p[1]); x.setSource("TEST"); r.save(x);
        }
    }
    private LeaveType type(LeaveTypeRepository r, String code, String name, boolean paid) {
        LeaveType t = new LeaveType(); t.setCode(code); t.setName(name); t.setPaid(paid); t.setActive(true); return r.save(t);
    }
    private void leave(LeaveRequestRepository r, Employee e, LeaveType t, int from, int to, String status) {
        LeaveRequest l = new LeaveRequest(); l.setEmployeeId(e.getId()); l.setLeaveTypeId(t.getId()); l.setStartDate(d(from)); l.setEndDate(d(to));
        l.setDays(BigDecimal.ONE); l.setReason("x"); l.setStatus(status); l.setRequestedAt(OffsetDateTime.now()); if (!LeaveRequest.PENDING.equals(status)) l.setDecidedAt(OffsetDateTime.now());
        r.save(l);
    }
    private UserAccount account(String u, String role, Integer empId) {
        UserAccount a = new UserAccount(); a.setUsername(u); a.setPasswordHash("x"); a.setRole(role); a.setEmployeeId(empId); a.setActive(true); a.setCreatedAt(OffsetDateTime.now());
        return Fakes.proxy(UserAccountRepository.class, accRows).save(a);
    }
}
