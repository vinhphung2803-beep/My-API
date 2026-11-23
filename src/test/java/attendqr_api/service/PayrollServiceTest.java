package attendqr_api.service;

import attendqr_api.controller.AttendanceSummaryController;
import attendqr_api.entity.*;
import attendqr_api.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PayrollService THẬT + AttendanceSummaryController THẬT (logic ngày công cũ của dự án) trên kho dữ liệu giả trong bộ nhớ.
 * Kịch bản kỳ 2026-09 (đã qua), ca 08:00-17:00 nghỉ 60', lương 50.000 đ/giờ, hệ số tăng ca 1.5, lễ 2.0. Số kỳ vọng tính tay:
 *  d1 đúng giờ 480' | d2 muộn 460' | d3 làm đến 19:00 => 480' + 120' tăng ca | d4 vắng | d5 chỉ chấm vào (thiếu giờ ra)
 *  d6 nghỉ phép năm đã duyệt | d7 lễ có lương không đi | d8 lễ có lương đi làm 480' | d9 nghỉ không lương | d10 HR điều chỉnh 08:00-17:00.
 *  thường = 1.900' => 1.583.333 | tăng ca 150.000 | làm lễ 800.000 | nghỉ phép 400.000 | lễ không làm 400.000 | tổng 3.333.333.
 */
class PayrollServiceTest {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    static final String PERIOD = "2026-09";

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
    final PayrollService service;
    Employee alice, bob;

    static OffsetDateTime at(int day, int h, int m) { return LocalDate.of(2026, 9, day).atTime(h, m).atZone(ZONE).toOffsetDateTime(); }

    PayrollServiceTest() {
        asgRows.query("findAssignmentsForDate", a -> asgRows.rows.stream().filter(r -> r.getEmployeeId().equals(a[0])
                && !((LocalDate) a[1]).isBefore(r.getEffectiveFrom()) && (r.getEffectiveTo() == null || !((LocalDate) a[1]).isAfter(r.getEffectiveTo()))).toList());
        recRows.query("findByEmployeeIdAndCheckTimeBetweenOrderByCheckTimeAsc", a -> recRows.rows.stream().filter(r -> r.getEmployeeId().equals(a[0])
                && !r.getCheckTime().isBefore((OffsetDateTime) a[1]) && !r.getCheckTime().isAfter((OffsetDateTime) a[2]))
                .sorted(Comparator.comparing(AttendanceRecord::getCheckTime)).toList());
        adjRows.query("findFirstByEmployeeIdAndWorkDateOrderByAdjustedAtDesc", a -> adjRows.rows.stream()
                .filter(r -> r.getEmployeeId().equals(a[0]) && r.getWorkDate().equals(a[1])).max(Comparator.comparing(AttendanceAdjustment::getAdjustedAt)));
        holRows.query("findByHolidayDateBetweenOrderByHolidayDate", a -> holRows.rows.stream()
                .filter(h -> !h.getHolidayDate().isBefore((LocalDate) a[0]) && !h.getHolidayDate().isAfter((LocalDate) a[1])).toList());
        leaveRows.query("findByStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual", a -> leaveRows.rows.stream()
                .filter(r -> ((Collection<?>) a[0]).contains(r.getStatus()) && !r.getEndDate().isBefore((LocalDate) a[1]) && !r.getStartDate().isAfter((LocalDate) a[2])).toList());
        runRows.query("findByPeriodAndStatus", a -> runRows.rows.stream().filter(r -> r.getPeriod().equals(a[0]) && r.getStatus().equals(a[1])).findFirst());
        runRows.query("findAllByOrderByPeriodDescIdDesc", a -> new ArrayList<>(runRows.rows));
        itemRows.query("findByRunIdOrderByEmployeeCode", a -> itemRows.rows.stream().filter(i -> i.getRunId().equals(a[0])).sorted(Comparator.comparing(PayrollItem::getEmployeeCode)).toList());
        itemRows.query("findByRunIdAndEmployeeId", a -> itemRows.rows.stream().filter(i -> i.getRunId().equals(a[0]) && i.getEmployeeId().equals(a[1])).toList());
        itemRows.query("findByEmployeeId", a -> itemRows.rows.stream().filter(i -> i.getEmployeeId().equals(a[0])).toList());
        padjRows.query("findByRunIdOrderByCreatedAtAsc", a -> padjRows.rows.stream().filter(x -> x.getRunId().equals(a[0])).toList());
        padjRows.query("findByRunIdAndEmployeeId", a -> padjRows.rows.stream().filter(x -> x.getRunId().equals(a[0]) && x.getEmployeeId().equals(a[1])).toList());
        accRows.query("findByEmployeeId", a -> accRows.rows.stream().filter(x -> Objects.equals(x.getEmployeeId(), a[0])).findFirst());

        EmployeeRepository employees = Fakes.proxy(EmployeeRepository.class, empRows);
        WorkShiftRepository shifts = Fakes.proxy(WorkShiftRepository.class, shiftRows);
        EmployeeShiftRepository assignments = Fakes.proxy(EmployeeShiftRepository.class, asgRows);
        AttendanceRecordRepository records = Fakes.proxy(AttendanceRecordRepository.class, recRows);
        AttendanceAdjustmentRepository adjustments = Fakes.proxy(AttendanceAdjustmentRepository.class, adjRows);

        alice = emp(employees, "A001", "Alice", "Đang làm việc");
        bob = emp(employees, "B002", "Bob", "Đang làm việc");
        WorkShift s = new WorkShift(); s.setShiftCode("HC"); s.setShiftName("Hành chính"); s.setStartTime(LocalTime.of(8, 0)); s.setEndTime(LocalTime.of(17, 0));
        s.setBreakMinutes(60); s.setLateGraceMinutes(5); s.setEarlyLeaveGraceMinutes(5); s.setActive(true);
        shifts.save(s);
        EmployeeShift a = new EmployeeShift(); a.setEmployeeId(alice.getId()); a.setShiftId(s.getId()); a.setEffectiveFrom(LocalDate.of(2026, 9, 1)); a.setEffectiveTo(LocalDate.of(2026, 9, 10));
        assignments.save(a);
        punch(records, 1, 8, 0, 17, 0); punch(records, 2, 8, 20, 17, 0); punch(records, 3, 8, 0, 19, 0); punch(records, 8, 8, 0, 17, 0);
        AttendanceRecord only = new AttendanceRecord(); only.setEmployeeId(alice.getId()); only.setAttendanceType("CHECK_IN"); only.setCheckTime(at(5, 8, 0)); only.setSource("TEST"); records.save(only);
        AttendanceAdjustment adj = new AttendanceAdjustment(); adj.setEmployeeId(alice.getId()); adj.setWorkDate(LocalDate.of(2026, 9, 10));
        adj.setAdjustedCheckIn(at(10, 8, 0)); adj.setAdjustedCheckOut(at(10, 17, 0)); adj.setReason("Quên chấm"); adj.setAdjustedBy("hr1"); adj.setAdjustedAt(OffsetDateTime.now()); adjustments.save(adj);
        LeaveTypeRepository types = Fakes.proxy(LeaveTypeRepository.class, typeRows);
        LeaveType annual = new LeaveType(); annual.setCode("ANNUAL"); annual.setName("Phép năm"); annual.setPaid(true); annual.setActive(true); types.save(annual);
        LeaveType unpaid = new LeaveType(); unpaid.setCode("UNPAID"); unpaid.setName("Không lương"); unpaid.setPaid(false); unpaid.setActive(true); types.save(unpaid);
        leave(annual, 6); leave(unpaid, 9);
        HolidayRepository hol = Fakes.proxy(HolidayRepository.class, holRows);
        holiday(hol, 7); holiday(hol, 8);
        UserAccount acc = new UserAccount(); acc.setUsername("alice"); acc.setPasswordHash("x"); acc.setRole("EMPLOYEE"); acc.setEmployeeId(alice.getId()); acc.setActive(true); acc.setCreatedAt(OffsetDateTime.now());
        Fakes.proxy(UserAccountRepository.class, accRows).save(acc);

        AttendanceSummaryController summary = new AttendanceSummaryController(employees, assignments, shifts, records, adjustments);
        service = new PayrollService(summary, employees, shifts, hol, Fakes.proxy(LeaveRequestRepository.class, leaveRows), types,
                Fakes.proxy(PayrollRunRepository.class, runRows), Fakes.proxy(PayrollItemRepository.class, itemRows),
                Fakes.proxy(PayrollAdjustmentRepository.class, padjRows),
                new NotificationService(Fakes.proxy(NotificationRepository.class, notiRows), Fakes.proxy(UserAccountRepository.class, accRows)));
    }

    Employee emp(EmployeeRepository r, String code, String name, String status) {
        Employee e = new Employee(); e.setEmployeeCode(code); e.setFullName(name); e.setStatus(status); e.setHourlyRate(new BigDecimal("50000")); e.setDepartment("IT");
        return r.save(e);
    }
    void punch(AttendanceRecordRepository r, int day, int h1, int m1, int h2, int m2) {
        for (Object[] p : new Object[][]{{"CHECK_IN", at(day, h1, m1)}, {"CHECK_OUT", at(day, h2, m2)}}) {
            AttendanceRecord x = new AttendanceRecord(); x.setEmployeeId(alice.getId()); x.setAttendanceType((String) p[0]); x.setCheckTime((OffsetDateTime) p[1]); x.setSource("TEST"); r.save(x);
        }
    }
    void leave(LeaveType t, int day) {
        LeaveRequest l = new LeaveRequest(); l.setEmployeeId(alice.getId()); l.setLeaveTypeId(t.getId()); l.setStartDate(LocalDate.of(2026, 9, day)); l.setEndDate(LocalDate.of(2026, 9, day));
        l.setDays(BigDecimal.ONE); l.setReason("x"); l.setStatus(LeaveRequest.APPROVED); l.setRequestedAt(OffsetDateTime.now()); l.setDecidedAt(OffsetDateTime.now());
        Fakes.proxy(LeaveRequestRepository.class, leaveRows).save(l);
    }
    void holiday(HolidayRepository r, int day) { Holiday h = new Holiday(); h.setHolidayDate(LocalDate.of(2026, 9, day)); h.setName("Lễ " + day); h.setPaid(true); r.save(h); }
    static ResponseStatusException fails(org.junit.jupiter.api.function.Executable ex) { return assertThrows(ResponseStatusException.class, ex); }
    PayrollItem itemOf(PayrollRun run, Employee e) { return itemRows.rows.stream().filter(i -> i.getRunId().equals(run.getId()) && i.getEmployeeId().equals(e.getId())).findFirst().orElseThrow(); }
    static BigDecimal bd(long v) { return BigDecimal.valueOf(v); }

    @Test void generatesExpectedPayrollFromRealAttendanceLogic() {
        PayrollRun run = service.generate(PERIOD, null, null, null, "hr1");
        PayrollItem it = itemOf(run, alice);
        assertEquals(10, it.getScheduledDays());
        assertEquals(5, it.getWorkedDays());
        assertEquals(1, it.getAbsentDays());
        assertEquals(1, it.getIncompleteDays());
        assertEquals(1, it.getLateDays());
        assertEquals(1, it.getPaidLeaveDays());
        assertEquals(1, it.getUnpaidLeaveDays());
        assertEquals(1, it.getPaidHolidayDays());
        assertEquals(0, it.getPendingDays());
        assertEquals(0, it.getShiftProblemDays());
        assertEquals(1900L, it.getRegularMinutes());
        assertEquals(120L, it.getOvertimeMinutes());
        assertEquals(480L, it.getHolidayWorkMinutes());
        assertEquals(bd(1583333), it.getRegularPay());
        assertEquals(bd(150000), it.getOvertimePay());
        assertEquals(bd(800000), it.getHolidayWorkPay());
        assertEquals(bd(400000), it.getLeavePay());
        assertEquals(bd(400000), it.getHolidayPay());
        assertEquals(bd(3333333), it.getGrossPay());
        assertEquals(bd(3333333), it.getNetPay());
        assertTrue(it.getWarnings().contains("thiếu giờ vào/ra"));
        assertEquals(1, itemRows.rows.size());                               // Bob không có ca/khoản nào => không có dòng lương
    }
    @Test void regeneratingIsIdempotentAndKeepsOneDraft() {
        PayrollRun first = service.generate(PERIOD, null, null, null, "hr1");
        PayrollRun second = service.generate(PERIOD, null, null, null, "hr1");
        assertEquals(first.getId(), second.getId());
        assertEquals(1, runRows.rows.size());
        assertEquals(1, itemRows.rows.size());
        assertEquals(bd(3333333), itemOf(second, alice).getNetPay());
    }
    @Test void multipliersAreAppliedAndValidated() {
        PayrollRun run = service.generate(PERIOD, new BigDecimal("2.0"), new BigDecimal("3.0"), "ghi chú", "hr1");
        PayrollItem it = itemOf(run, alice);
        assertEquals(bd(200000), it.getOvertimePay());                        // 50.000 × 2h × 2.0
        assertEquals(bd(1200000), it.getHolidayWorkPay());                    // 50.000 × 8h × 3.0
        assertEquals(400, fails(() -> service.generate("2026-08", new BigDecimal("0.5"), null, null, "hr1")).getStatusCode().value());
    }
    @Test void adjustmentsChangeNetAndSurviveRegeneration() {
        PayrollRun run = service.generate(PERIOD, null, null, null, "hr1");
        PayrollAdjustment allow = service.addAdjustment(run.getId(), alice.getId(), "allowance", bd(100000), "Phụ cấp ăn trưa", "hr1");
        service.addAdjustment(run.getId(), alice.getId(), "DEDUCTION", bd(33333), "Tạm ứng", "hr1");
        assertEquals(bd(3400000), itemOf(run, alice).getNetPay());
        assertEquals(bd(3433333), itemOf(run, alice).getGrossPay());
        service.generate(PERIOD, null, null, null, "hr1");                    // tính lại không làm mất khoản đã nhập
        assertEquals(bd(3400000), itemOf(run, alice).getNetPay());
        service.deleteAdjustment(run.getId(), allow.getId());
        assertEquals(bd(3300000), itemOf(run, alice).getNetPay());
    }
    @Test void employeeWithOnlyAnAdjustmentStillGetsALine() {
        PayrollRun run = service.generate(PERIOD, null, null, null, "hr1");
        service.addAdjustment(run.getId(), bob.getId(), "ALLOWANCE", bd(500000), "Thưởng", "hr1");
        PayrollItem it = itemOf(run, bob);
        assertEquals(0, it.getScheduledDays());
        assertEquals(bd(500000), it.getNetPay());
    }
    @Test void adjustmentValidation() {
        PayrollRun run = service.generate(PERIOD, null, null, null, "hr1");
        assertEquals(400, fails(() -> service.addAdjustment(run.getId(), alice.getId(), "BONUS", bd(1), "x", "hr1")).getStatusCode().value());
        assertEquals(400, fails(() -> service.addAdjustment(run.getId(), alice.getId(), "ALLOWANCE", bd(0), "x", "hr1")).getStatusCode().value());
        assertEquals(400, fails(() -> service.addAdjustment(run.getId(), alice.getId(), "ALLOWANCE", bd(-5), "x", "hr1")).getStatusCode().value());
        assertEquals(400, fails(() -> service.addAdjustment(run.getId(), alice.getId(), "ALLOWANCE", bd(5), " ", "hr1")).getStatusCode().value());
        assertEquals(404, fails(() -> service.addAdjustment(run.getId(), 999, "ALLOWANCE", bd(5), "x", "hr1")).getStatusCode().value());
        assertEquals(404, fails(() -> service.addAdjustment(999, alice.getId(), "ALLOWANCE", bd(5), "x", "hr1")).getStatusCode().value());
        assertEquals(404, fails(() -> service.deleteAdjustment(run.getId(), 999)).getStatusCode().value());
    }
    @Test void finalizeNeedsForceWhenIncompleteDaysThenLocksTheRun() {
        PayrollRun run = service.generate(PERIOD, null, null, null, "hr1");
        assertEquals(409, fails(() -> service.finalizeRun(run.getId(), "admin", false)).getStatusCode().value());   // còn 1 ngày thiếu giờ ra
        assertEquals(PayrollRun.DRAFT, runRows.rows.get(0).getStatus());
        PayrollRun done = service.finalizeRun(run.getId(), "admin", true);
        assertEquals(PayrollRun.FINALIZED, done.getStatus());
        assertEquals("admin", done.getFinalizedBy());
        assertNotNull(done.getFinalizedAt());
        Notification n = notiRows.rows.stream().filter(x -> "PAYROLL_FINALIZED".equals(x.getType())).findFirst().orElseThrow();
        assertTrue(n.getBody().contains("3.333.333"));                       // định dạng tiền Việt Nam
        // đã chốt thì bất biến
        assertEquals(409, fails(() -> service.generate(PERIOD, null, null, null, "hr1")).getStatusCode().value());
        assertEquals(409, fails(() -> service.addAdjustment(run.getId(), alice.getId(), "ALLOWANCE", bd(1), "x", "hr1")).getStatusCode().value());
        assertEquals(409, fails(() -> service.finalizeRun(run.getId(), "admin", true)).getStatusCode().value());
        assertEquals(409, fails(() -> service.deleteAdjustment(run.getId(), 1)).getStatusCode().value());
    }
    @Test void payslipsVisibleOnlyAfterFinalize() {
        PayrollRun run = service.generate(PERIOD, null, null, null, "hr1");
        assertTrue(service.payslips(alice.getId()).isEmpty());               // bản nháp chưa hiện cho nhân viên
        service.finalizeRun(run.getId(), "admin", true);
        List<Map<String, Object>> slips = service.payslips(alice.getId());
        assertEquals(1, slips.size());
        assertEquals(PERIOD, slips.get(0).get("period"));
        assertEquals(bd(3333333), ((PayrollItem) slips.get(0).get("item")).getNetPay());
        assertTrue(service.payslips(bob.getId()).isEmpty());                 // không thấy phiếu của người khác
    }
    @Test void periodValidationFutureAndNotYetEnded() {
        assertEquals(400, fails(() -> service.generate("2026/09", null, null, null, "hr1")).getStatusCode().value());
        assertEquals(400, fails(() -> service.generate("2026-13", null, null, null, "hr1")).getStatusCode().value());
        assertEquals(400, fails(() -> service.generate(null, null, null, null, "hr1")).getStatusCode().value());
        assertEquals(400, fails(() -> service.generate(YearMonth.now(ZONE).plusMonths(1).toString(), null, null, null, "hr1")).getStatusCode().value());
        PayrollRun current = service.generate(YearMonth.now(ZONE).toString(), null, null, null, "hr1");   // tháng hiện tại: tạo nháp được
        assertEquals(400, fails(() -> service.finalizeRun(current.getId(), "admin", true)).getStatusCode().value());   // nhưng chưa chốt được
    }
    @Test void inactiveEmployeesAreNotInPayrollKnownLimitation() {
        alice.setStatus("Đã nghỉ việc");      // daily() cũ chỉ lấy "Đang làm việc"
        PayrollRun run = service.generate(PERIOD, null, null, null, "hr1");
        assertTrue(itemRows.rows.stream().noneMatch(i -> i.getRunId().equals(run.getId()) && i.getEmployeeId().equals(alice.getId())));
    }
}
