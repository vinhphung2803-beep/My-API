package attendqr_api.service;

import attendqr_api.core.Assignment;
import attendqr_api.core.LeaveRules;
import attendqr_api.core.ScheduleResolver;
import attendqr_api.entity.*;
import attendqr_api.repository.*;
import attendqr_api.security.AuthPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/** Nghiệp vụ đơn nghỉ phép. Một instance backend: khóa trong tiến trình + ràng buộc loại trừ ở DB chống trùng đơn. */
@Service
public class LeaveService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Object LOCK = new Object();
    private static final List<String> OPEN = List.of(LeaveRequest.PENDING, LeaveRequest.APPROVED);

    private final LeaveRequestRepository requests;
    private final LeaveTypeRepository types;
    private final EmployeeRepository employees;
    private final EmployeeShiftRepository assignments;
    private final HolidayRepository holidays;
    private final NotificationService notifications;

    public LeaveService(LeaveRequestRepository requests, LeaveTypeRepository types, EmployeeRepository employees,
                        EmployeeShiftRepository assignments, HolidayRepository holidays, NotificationService notifications) {
        this.requests = requests; this.types = types; this.employees = employees;
        this.assignments = assignments; this.holidays = holidays; this.notifications = notifications;
    }

    public LeaveRequest submit(AuthPrincipal actor, Integer employeeId, Integer leaveTypeId, LocalDate start, LocalDate end, String reason) {
        boolean byManager = actor.role().isManager();
        Employee emp = employees.findById(employeeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên."));
        if (!"Đang làm việc".equals(emp.getStatus())) throw bad("Chỉ tạo đơn nghỉ cho nhân viên đang làm việc.");
        LeaveType type = types.findById(leaveTypeId == null ? -1 : leaveTypeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy loại nghỉ."));
        if (!Boolean.TRUE.equals(type.getActive())) throw bad("Loại nghỉ này đã ngừng sử dụng.");
        String why = reason == null ? "" : reason.trim();
        if (why.isEmpty() || why.length() > 500) throw bad("Lý do nghỉ là bắt buộc (tối đa 500 ký tự).");
        try { LeaveRules.validateRange(start, end); } catch (IllegalArgumentException e) { throw bad(e.getMessage()); }
        if (!byManager && start.isBefore(LocalDate.now(ZONE))) throw bad("Nhân viên không thể xin nghỉ cho ngày đã qua. Hãy liên hệ HR.");

        BigDecimal days = LeaveRules.countLeaveDays(start, end, scheduledDates(employeeId, start, end), holidayDates(start, end));
        if (days.signum() == 0) throw bad("Trong khoảng này bạn không có ca làm nào cần nghỉ (ngày không có ca hoặc ngày lễ không tính phép).");
        BigDecimal quota = type.getAnnualQuotaDays();
        if (quota != null && start.getYear() != end.getYear()) throw bad("Loại nghỉ có hạn mức năm: hãy tách thành 2 đơn theo từng năm.");

        synchronized (LOCK) {
            for (LeaveRequest o : requests.findByEmployeeIdAndStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual(employeeId, OPEN, start, end))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Đã có đơn nghỉ " + (LeaveRequest.PENDING.equals(o.getStatus()) ? "đang chờ duyệt" : "đã duyệt")
                        + " trùng ngày (" + o.getStartDate() + " → " + o.getEndDate() + ").");
            if (quota != null) {
                BigDecimal used = usedDays(employeeId, type.getId(), start.getYear(), null);
                if (!LeaveRules.withinQuota(quota, used, days))
                    throw bad("Vượt hạn mức " + type.getName() + " năm " + start.getYear() + ": còn " + LeaveRules.remaining(quota, used).stripTrailingZeros().toPlainString() + " ngày, đơn này cần " + days.toPlainString() + " ngày.");
            }
            LeaveRequest r = new LeaveRequest();
            r.setEmployeeId(employeeId); r.setLeaveTypeId(type.getId()); r.setStartDate(start); r.setEndDate(end);
            r.setDays(days); r.setReason(why); r.setStatus(LeaveRequest.PENDING); r.setRequestedAt(OffsetDateTime.now(ZONE));
            LeaveRequest saved = requests.save(r);
            notifications.toManagers(actor.accountId(), "LEAVE_SUBMITTED", "Đơn nghỉ phép mới chờ duyệt",
                    emp.getFullName() + " xin nghỉ " + type.getName().toLowerCase() + " " + start + " → " + end + " (" + days.toPlainString() + " ngày).", "LEAVE_REQUEST", saved.getId());
            if (byManager && !employeeId.equals(actor.employeeId()))
                notifications.toEmployee(employeeId, "LEAVE_SUBMITTED", "HR đã tạo đơn nghỉ cho bạn", "Đơn nghỉ " + start + " → " + end + " đang chờ duyệt.", "LEAVE_REQUEST", saved.getId());
            return saved;
        }
    }

    public LeaveRequest decide(AuthPrincipal actor, Integer id, boolean approve, String note) {
        synchronized (LOCK) {
            LeaveRequest r = find(id);
            if (!LeaveRequest.PENDING.equals(r.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Đơn đã được xử lý (" + r.getStatus() + ").");
            if (actor.employeeId() != null && actor.employeeId().equals(r.getEmployeeId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không được tự duyệt/từ chối đơn của chính mình.");
            String why = note == null ? "" : note.trim();
            if (!approve && why.isEmpty()) throw bad("Phải nhập lý do khi từ chối.");
            LeaveType type = types.findById(r.getLeaveTypeId()).orElseThrow();
            if (approve && type.getAnnualQuotaDays() != null) {
                BigDecimal used = usedDays(r.getEmployeeId(), type.getId(), r.getStartDate().getYear(), r.getId());
                if (!LeaveRules.withinQuota(type.getAnnualQuotaDays(), used, r.getDays())) throw bad("Không thể duyệt: vượt hạn mức " + type.getName() + " của năm " + r.getStartDate().getYear() + ".");
            }
            r.setStatus(approve ? LeaveRequest.APPROVED : LeaveRequest.REJECTED);
            r.setDecidedBy(actor.actor()); r.setDecidedAt(OffsetDateTime.now(ZONE)); r.setDecisionNote(why.isEmpty() ? null : why);
            LeaveRequest saved = requests.save(r);
            notifications.toEmployee(r.getEmployeeId(), approve ? "LEAVE_APPROVED" : "LEAVE_REJECTED",
                    approve ? "Đơn nghỉ phép đã được duyệt" : "Đơn nghỉ phép bị từ chối",
                    "Đơn nghỉ " + r.getStartDate() + " → " + r.getEndDate() + (approve ? " đã được duyệt." : " bị từ chối. Lý do: " + why), "LEAVE_REQUEST", saved.getId());
            return saved;
        }
    }

    public LeaveRequest cancel(AuthPrincipal actor, Integer id) {
        synchronized (LOCK) {
            LeaveRequest r = find(id);
            boolean owner = actor.employeeId() != null && actor.employeeId().equals(r.getEmployeeId());
            if (!owner && !actor.role().isManager()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền hủy đơn này.");
            LocalDate today = LocalDate.now(ZONE);
            if (LeaveRequest.PENDING.equals(r.getStatus())) { /* chủ đơn hoặc HR được hủy */ }
            else if (LeaveRequest.APPROVED.equals(r.getStatus())) {
                if (!r.getStartDate().isAfter(today) && !actor.role().isManager()) throw bad("Đơn đã duyệt và đã bắt đầu: chỉ HR mới được hủy.");
            } else throw new ResponseStatusException(HttpStatus.CONFLICT, "Đơn ở trạng thái " + r.getStatus() + " không thể hủy.");
            r.setStatus(LeaveRequest.CANCELLED); r.setDecidedBy(actor.actor()); r.setDecidedAt(OffsetDateTime.now(ZONE));
            LeaveRequest saved = requests.save(r);
            if (!owner) notifications.toEmployee(r.getEmployeeId(), "LEAVE_CANCELLED", "Đơn nghỉ phép đã bị hủy", "HR đã hủy đơn nghỉ " + r.getStartDate() + " → " + r.getEndDate() + ".", "LEAVE_REQUEST", saved.getId());
            return saved;
        }
    }

    /** Số dư phép theo từng loại nghỉ đang dùng của một năm: đã duyệt, chờ duyệt, còn lại. */
    public List<Map<String, Object>> balance(Integer employeeId, int year) {
        List<LeaveRequest> mine = requests.findByEmployeeIdAndStartDateBetween(employeeId, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
        List<Map<String, Object>> out = new ArrayList<>();
        for (LeaveType t : types.findByActiveTrueOrderByName()) {
            BigDecimal approved = sum(mine, t.getId(), LeaveRequest.APPROVED, null), pending = sum(mine, t.getId(), LeaveRequest.PENDING, null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("leaveTypeId", t.getId()); m.put("code", t.getCode()); m.put("name", t.getName()); m.put("paid", t.getPaid());
            m.put("quotaDays", t.getAnnualQuotaDays()); m.put("approvedDays", approved); m.put("pendingDays", pending);
            m.put("remainingDays", LeaveRules.remaining(t.getAnnualQuotaDays(), approved.add(pending)));
            out.add(m);
        }
        return out;
    }

    public List<Map<String, Object>> views(Collection<LeaveRequest> list) {
        Map<Integer, Employee> emps = employees.findAllById(list.stream().map(LeaveRequest::getEmployeeId).collect(Collectors.toSet())).stream().collect(Collectors.toMap(Employee::getId, e -> e));
        Map<Integer, LeaveType> tps = types.findAll().stream().collect(Collectors.toMap(LeaveType::getId, t -> t));
        List<Map<String, Object>> out = new ArrayList<>();
        for (LeaveRequest r : list) {
            Employee e = emps.get(r.getEmployeeId());
            LeaveType t = tps.get(r.getLeaveTypeId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId()); m.put("employeeId", r.getEmployeeId());
            m.put("employeeCode", e == null ? null : e.getEmployeeCode()); m.put("fullName", e == null ? null : e.getFullName());
            m.put("leaveTypeId", r.getLeaveTypeId()); m.put("leaveTypeCode", t == null ? null : t.getCode());
            m.put("leaveTypeName", t == null ? null : t.getName()); m.put("paid", t == null ? null : t.getPaid());
            m.put("startDate", r.getStartDate()); m.put("endDate", r.getEndDate()); m.put("days", r.getDays());
            m.put("reason", r.getReason()); m.put("status", r.getStatus()); m.put("requestedAt", r.getRequestedAt());
            m.put("decidedBy", r.getDecidedBy()); m.put("decidedAt", r.getDecidedAt()); m.put("decisionNote", r.getDecisionNote());
            out.add(m);
        }
        return out;
    }

    // ---- nội bộ ------------------------------------------------------------------------------
    private BigDecimal usedDays(Integer employeeId, Integer typeId, int year, Integer excludeId) {
        return sum(requests.findByEmployeeIdAndStartDateBetween(employeeId, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31)), typeId, null, excludeId);
    }
    /** status == null: tính cả PENDING và APPROVED. */
    private static BigDecimal sum(List<LeaveRequest> list, Integer typeId, String status, Integer excludeId) {
        BigDecimal s = BigDecimal.ZERO;
        for (LeaveRequest r : list) {
            if (!r.getLeaveTypeId().equals(typeId) || r.getId().equals(excludeId)) continue;
            if (status == null ? !OPEN.contains(r.getStatus()) : !status.equals(r.getStatus())) continue;
            s = s.add(r.getDays());
        }
        return s;
    }
    private Set<LocalDate> scheduledDates(Integer employeeId, LocalDate from, LocalDate to) {
        List<Assignment> a = assignments.findByEmployeeIdOrderByEffectiveFromDesc(employeeId).stream()
                .map(x -> new Assignment(x.getShiftId(), x.getEffectiveFrom(), x.getEffectiveTo())).toList();
        return ScheduleResolver.scheduledDates(a, from, to);
    }
    private Set<LocalDate> holidayDates(LocalDate from, LocalDate to) {
        return holidays.findByHolidayDateBetweenOrderByHolidayDate(from, to).stream().map(Holiday::getHolidayDate).collect(Collectors.toSet());
    }
    private LeaveRequest find(Integer id) { return requests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn nghỉ.")); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
