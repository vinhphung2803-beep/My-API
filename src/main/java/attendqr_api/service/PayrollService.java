package attendqr_api.service;

import attendqr_api.controller.AttendanceSummaryController;
import attendqr_api.core.PayrollCalculator;
import attendqr_api.core.PayrollCalculator.DayInput;
import attendqr_api.core.PayrollCalculator.LeaveKind;
import attendqr_api.entity.*;
import attendqr_api.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Bảng lương tháng. Dữ liệu công lấy từ AttendanceSummaryController.daily() (logic chấm công hiện có, đã áp dụng điều chỉnh của HR),
 * kết hợp nghỉ phép đã duyệt và ngày lễ; công thức ở PayrollCalculator.
 * GIỚI HẠN: daily() chỉ trả nhân viên đang "Đang làm việc", nên người đã nghỉ việc giữa kỳ không có trong bảng lương.
 */
@Service
public class PayrollService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal MAX_ADJ = new BigDecimal("10000000000");

    private final AttendanceSummaryController summary;
    private final EmployeeRepository employees;
    private final WorkShiftRepository shifts;
    private final HolidayRepository holidays;
    private final LeaveRequestRepository leaves;
    private final LeaveTypeRepository leaveTypes;
    private final PayrollRunRepository runs;
    private final PayrollItemRepository items;
    private final PayrollAdjustmentRepository adjustments;
    private final NotificationService notifications;

    public PayrollService(AttendanceSummaryController summary, EmployeeRepository employees, WorkShiftRepository shifts,
                          HolidayRepository holidays, LeaveRequestRepository leaves, LeaveTypeRepository leaveTypes,
                          PayrollRunRepository runs, PayrollItemRepository items, PayrollAdjustmentRepository adjustments,
                          NotificationService notifications) {
        this.summary = summary; this.employees = employees; this.shifts = shifts; this.holidays = holidays; this.leaves = leaves;
        this.leaveTypes = leaveTypes; this.runs = runs; this.items = items; this.adjustments = adjustments; this.notifications = notifications;
    }

    /** Tạo hoặc tính lại bản NHÁP của kỳ. Bản đã chốt không bao giờ bị ghi đè. Giữ nguyên phụ cấp/khấu trừ đã nhập. */
    @Transactional
    public PayrollRun generate(String period, BigDecimal overtimeMultiplier, BigDecimal holidayMultiplier, String note, String actor) {
        YearMonth ym = parsePeriod(period);
        if (ym.isAfter(YearMonth.now(ZONE))) throw bad("Không tính lương cho tháng chưa tới.");
        if (runs.findByPeriodAndStatus(period, PayrollRun.FINALIZED).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Kỳ " + period + " đã chốt lương, không thể tính lại.");
        BigDecimal ot = overtimeMultiplier == null ? new BigDecimal("1.5") : overtimeMultiplier, hol = holidayMultiplier == null ? new BigDecimal("2.0") : holidayMultiplier;
        params(ot, hol);   // kiểm tra hợp lệ
        PayrollRun run = runs.findByPeriodAndStatus(period, PayrollRun.DRAFT).orElseGet(() -> {
            PayrollRun r = new PayrollRun();
            r.setPeriod(period); r.setStatus(PayrollRun.DRAFT); r.setCreatedBy(actor); r.setCreatedAt(OffsetDateTime.now(ZONE));
            return r;
        });
        run.setOvertimeMultiplier(ot); run.setHolidayMultiplier(hol);
        if (note != null) run.setNote(note.isBlank() ? null : trunc(note.trim(), 300));
        run = runs.save(run);
        recompute(run, null);
        return run;
    }

    @Transactional
    public PayrollAdjustment addAdjustment(Integer runId, Integer employeeId, String kind, BigDecimal amount, String note, String actor) {
        PayrollRun run = requireDraft(runId);
        if (!employees.existsById(employeeId == null ? -1 : employeeId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên.");
        String k = kind == null ? "" : kind.trim().toUpperCase();
        if (!PayrollAdjustment.ALLOWANCE.equals(k) && !PayrollAdjustment.DEDUCTION.equals(k)) throw bad("Loại khoản phải là ALLOWANCE (phụ cấp) hoặc DEDUCTION (khấu trừ).");
        if (amount == null || amount.signum() <= 0 || amount.compareTo(MAX_ADJ) > 0) throw bad("Số tiền phải lớn hơn 0.");
        if (note == null || note.isBlank()) throw bad("Phải nhập ghi chú cho khoản này.");
        PayrollAdjustment a = new PayrollAdjustment();
        a.setRunId(runId); a.setEmployeeId(employeeId); a.setKind(k); a.setAmount(amount); a.setNote(trunc(note.trim(), 300));
        a.setCreatedBy(actor); a.setCreatedAt(OffsetDateTime.now(ZONE));
        a = adjustments.save(a);
        recompute(run, employeeId);
        return a;
    }

    @Transactional
    public void deleteAdjustment(Integer runId, Integer adjustmentId) {
        PayrollRun run = requireDraft(runId);
        PayrollAdjustment a = adjustments.findById(adjustmentId).filter(x -> x.getRunId().equals(runId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản điều chỉnh trong kỳ này."));
        adjustments.delete(a);
        recompute(run, a.getEmployeeId());
    }

    /**
     * Chốt lương: tính lại từ dữ liệu mới nhất rồi mới chốt. Kỳ phải đã kết thúc; không được còn ngày chưa xác định.
     * Ngày thiếu giờ ra/vào hoặc lỗi phân ca làm lương thiếu => cần force=true (xác nhận có chủ đích).
     */
    @Transactional
    public PayrollRun finalizeRun(Integer runId, String actor, boolean force) {
        PayrollRun run = requireDraft(runId);
        YearMonth ym = parsePeriod(run.getPeriod());
        if (!ym.atEndOfMonth().isBefore(LocalDate.now(ZONE))) throw bad("Kỳ lương " + run.getPeriod() + " chưa kết thúc, chưa thể chốt.");
        recompute(run, null);
        List<PayrollItem> list = items.findByRunIdOrderByEmployeeCode(runId);
        if (list.isEmpty()) throw bad("Bảng lương chưa có nhân viên nào để chốt.");
        int pending = list.stream().mapToInt(PayrollItem::getPendingDays).sum();
        int incomplete = list.stream().mapToInt(PayrollItem::getIncompleteDays).sum();
        int problems = list.stream().mapToInt(PayrollItem::getShiftProblemDays).sum();
        if (pending > 0) throw bad("Còn " + pending + " ngày công chưa xác định, không thể chốt.");
        if ((incomplete > 0 || problems > 0) && !force)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Còn " + incomplete + " ngày thiếu giờ vào/ra và " + problems + " ngày lỗi phân ca sẽ bị tính thiếu lương. Hãy điều chỉnh công hoặc xác nhận chốt bằng force=true.");
        run.setStatus(PayrollRun.FINALIZED); run.setFinalizedBy(actor); run.setFinalizedAt(OffsetDateTime.now(ZONE));
        PayrollRun saved = runs.save(run);
        for (PayrollItem it : list)
            notifications.toEmployee(it.getEmployeeId(), "PAYROLL_FINALIZED", "Bảng lương " + ym.getMonthValue() + "/" + ym.getYear() + " đã chốt",
                    "Thực nhận của bạn: " + money(it.getNetPay()) + " đ. Xem chi tiết trong mục Phiếu lương.", "PAYROLL_RUN", saved.getId());
        return saved;
    }

    public List<PayrollRun> listRuns() { return runs.findAllByOrderByPeriodDescIdDesc(); }

    public Map<String, Object> detail(Integer runId) {
        PayrollRun run = runs.findById(runId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bảng lương."));
        List<PayrollItem> list = items.findByRunIdOrderByEmployeeCode(runId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("run", run); m.put("items", list); m.put("adjustments", adjustments.findByRunIdOrderByCreatedAtAsc(runId));
        m.put("totals", totals(list));
        return m;
    }

    /** Phiếu lương của một nhân viên: CHỈ các kỳ đã chốt. */
    public List<Map<String, Object>> payslips(Integer employeeId) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (PayrollItem it : items.findByEmployeeId(employeeId)) {
            PayrollRun run = runs.findById(it.getRunId()).orElse(null);
            if (run == null || !PayrollRun.FINALIZED.equals(run.getStatus())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("period", run.getPeriod()); m.put("runId", run.getId()); m.put("finalizedAt", run.getFinalizedAt());
            m.put("overtimeMultiplier", run.getOvertimeMultiplier()); m.put("holidayMultiplier", run.getHolidayMultiplier());
            m.put("item", it);
            m.put("adjustments", adjustments.findByRunIdAndEmployeeId(run.getId(), employeeId));
            out.add(m);
        }
        out.sort(Comparator.comparing((Map<String, Object> m) -> (String) m.get("period")).reversed());
        return out;
    }

    public static Map<String, Object> totals(List<PayrollItem> list) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("employees", list.size());
        t.put("grossPay", list.stream().map(PayrollItem::getGrossPay).reduce(BigDecimal.ZERO, BigDecimal::add));
        t.put("netPay", list.stream().map(PayrollItem::getNetPay).reduce(BigDecimal.ZERO, BigDecimal::add));
        t.put("workedMinutes", list.stream().mapToLong(i -> i.getRegularMinutes() + i.getOvertimeMinutes() + i.getHolidayWorkMinutes()).sum());
        return t;
    }

    // ---- tính toán ---------------------------------------------------------------------------
    /** Tính lại toàn bộ (onlyEmployeeId == null) hoặc một nhân viên; ghi đè dòng lương cũ tương ứng. */
    private void recompute(PayrollRun run, Integer onlyEmployeeId) {
        YearMonth ym = parsePeriod(run.getPeriod());
        LocalDate start = ym.atDay(1), end = ym.atEndOfMonth();
        PayrollCalculator.Params prm = params(run.getOvertimeMultiplier(), run.getHolidayMultiplier());

        List<PayrollItem> old = onlyEmployeeId == null ? items.findByRunIdOrderByEmployeeCode(run.getId()) : items.findByRunIdAndEmployeeId(run.getId(), onlyEmployeeId);
        items.deleteAll(old);

        Map<Integer, Employee> emps = employees.findAll().stream().collect(Collectors.toMap(Employee::getId, e -> e));
        Map<Integer, WorkShift> shiftById = shifts.findAll().stream().collect(Collectors.toMap(WorkShift::getId, s -> s));
        Map<LocalDate, Holiday> holidayByDate = holidays.findByHolidayDateBetweenOrderByHolidayDate(start, end).stream().collect(Collectors.toMap(Holiday::getHolidayDate, h -> h));
        Map<Integer, LeaveType> typeById = leaveTypes.findAll().stream().collect(Collectors.toMap(LeaveType::getId, t -> t));
        List<LeaveRequest> approved = leaves.findByStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual(List.of(LeaveRequest.APPROVED), start, end);
        Map<Integer, List<PayrollAdjustment>> adjByEmp = adjustments.findByRunIdOrderByCreatedAtAsc(run.getId()).stream().collect(Collectors.groupingBy(PayrollAdjustment::getEmployeeId));

        Map<Integer, List<Map<String, Object>>> rowsByEmp = new LinkedHashMap<>();
        for (Map<String, Object> row : summary.daily(start, end, onlyEmployeeId))
            rowsByEmp.computeIfAbsent((Integer) row.get("employeeId"), k -> new ArrayList<>()).add(row);

        Set<Integer> targets = new LinkedHashSet<>(rowsByEmp.keySet());
        for (Integer id : adjByEmp.keySet()) if (onlyEmployeeId == null || onlyEmployeeId.equals(id)) targets.add(id);   // có phụ cấp/khấu trừ nhưng không có ca
        List<PayrollItem> out = new ArrayList<>();
        for (Integer empId : targets) {
            Employee emp = emps.get(empId);
            if (emp == null) continue;
            List<DayInput> days = new ArrayList<>();
            for (Map<String, Object> row : rowsByEmp.getOrDefault(empId, List.of())) {
                LocalDate date = (LocalDate) row.get("workDate");
                Holiday h = holidayByDate.get(date);
                LeaveKind lk = LeaveKind.NONE;
                for (LeaveRequest r : approved)
                    if (r.getEmployeeId().equals(empId) && !date.isBefore(r.getStartDate()) && !date.isAfter(r.getEndDate())) {
                        LeaveType t = typeById.get(r.getLeaveTypeId());
                        lk = t != null && Boolean.TRUE.equals(t.getPaid()) ? LeaveKind.PAID : LeaveKind.UNPAID;
                        break;
                    }
                days.add(new DayInput(date, String.valueOf(row.get("status")), scheduledMinutes(row, shiftById),
                        ((Number) row.getOrDefault("workedMinutes", 0)).longValue(), h != null, h != null && Boolean.TRUE.equals(h.getPaid()), lk));
            }
            BigDecimal allow = BigDecimal.ZERO, deduct = BigDecimal.ZERO;
            for (PayrollAdjustment a : adjByEmp.getOrDefault(empId, List.of()))
                if (PayrollAdjustment.ALLOWANCE.equals(a.getKind())) allow = allow.add(a.getAmount()); else deduct = deduct.add(a.getAmount());
            PayrollCalculator.Result r = PayrollCalculator.calculate(emp.getHourlyRate(), days, prm, allow, deduct);
            if (r.scheduledDays() == 0 && r.allowanceTotal().signum() == 0 && r.deductionTotal().signum() == 0) continue;   // không liên quan lương kỳ này
            out.add(toItem(run.getId(), emp, r));
        }
        items.saveAll(out);
    }

    private static long scheduledMinutes(Map<String, Object> row, Map<Integer, WorkShift> shiftById) {
        if (!(row.get("scheduledStart") instanceof OffsetDateTime s) || !(row.get("scheduledEnd") instanceof OffsetDateTime e)) return 0;
        WorkShift shift = shiftById.get(row.get("shiftId"));
        long brk = shift == null || shift.getBreakMinutes() == null ? 0 : shift.getBreakMinutes();
        return Math.max(0, Duration.between(s, e).toMinutes() - brk);
    }

    private static PayrollItem toItem(Integer runId, Employee e, PayrollCalculator.Result r) {
        PayrollItem i = new PayrollItem();
        i.setRunId(runId); i.setEmployeeId(e.getId()); i.setEmployeeCode(e.getEmployeeCode()); i.setFullName(e.getFullName()); i.setDepartment(e.getDepartment());
        i.setHourlyRate(e.getHourlyRate());
        i.setScheduledDays(r.scheduledDays()); i.setWorkedDays(r.workedDays()); i.setAbsentDays(r.absentDays()); i.setIncompleteDays(r.incompleteDays());
        i.setShiftProblemDays(r.shiftProblemDays()); i.setPendingDays(r.pendingDays()); i.setLateDays(r.lateDays());
        i.setPaidLeaveDays(r.paidLeaveDays()); i.setUnpaidLeaveDays(r.unpaidLeaveDays()); i.setPaidHolidayDays(r.paidHolidayDays());
        i.setRegularMinutes(r.regularMinutes()); i.setOvertimeMinutes(r.overtimeMinutes()); i.setHolidayWorkMinutes(r.holidayWorkMinutes());
        i.setPaidLeaveMinutes(r.paidLeaveMinutes()); i.setPaidHolidayMinutes(r.paidHolidayMinutes());
        i.setRegularPay(r.regularPay()); i.setOvertimePay(r.overtimePay()); i.setHolidayWorkPay(r.holidayWorkPay()); i.setLeavePay(r.leavePay()); i.setHolidayPay(r.holidayPay());
        i.setAllowanceTotal(r.allowanceTotal()); i.setDeductionTotal(r.deductionTotal()); i.setGrossPay(r.grossPay()); i.setNetPay(r.netPay());
        i.setWarnings(r.warnings().isEmpty() ? null : trunc(String.join(" ", r.warnings()), 500));
        return i;
    }

    // ---- tiện ích ----------------------------------------------------------------------------
    private PayrollRun requireDraft(Integer id) {
        PayrollRun run = runs.findById(id == null ? -1 : id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bảng lương."));
        if (!PayrollRun.DRAFT.equals(run.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Bảng lương đã chốt, không thể thay đổi.");
        return run;
    }
    private static YearMonth parsePeriod(String p) {
        if (p == null || !p.matches("^[0-9]{4}-(0[1-9]|1[0-2])$")) throw bad("Kỳ lương phải có dạng yyyy-MM, ví dụ 2026-10.");
        return YearMonth.parse(p);
    }
    private static PayrollCalculator.Params params(BigDecimal ot, BigDecimal hol) {
        try { return new PayrollCalculator.Params(ot, hol); } catch (IllegalArgumentException e) { throw bad(e.getMessage()); }
    }
    private static String money(BigDecimal v) { return String.format("%,d", v.longValue()).replace(',', '.'); }
    private static String trunc(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
