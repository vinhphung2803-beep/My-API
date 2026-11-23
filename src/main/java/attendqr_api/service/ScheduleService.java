package attendqr_api.service;

import attendqr_api.core.Assignment;
import attendqr_api.core.ScheduleResolver;
import attendqr_api.entity.*;
import attendqr_api.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/** Lịch làm việc theo ngày = phân ca (có sẵn) + ngày lễ + đơn nghỉ. Chỉ ĐỌC dữ liệu thật, không lưu gì. */
@Service
public class ScheduleService {
    public static final int MAX_DAYS = 62;
    private final EmployeeRepository employees;
    private final EmployeeShiftRepository assignments;
    private final WorkShiftRepository shifts;
    private final HolidayRepository holidays;
    private final LeaveRequestRepository leaves;
    private final LeaveTypeRepository leaveTypes;

    public ScheduleService(EmployeeRepository employees, EmployeeShiftRepository assignments, WorkShiftRepository shifts,
                           HolidayRepository holidays, LeaveRequestRepository leaves, LeaveTypeRepository leaveTypes) {
        this.employees = employees; this.assignments = assignments; this.shifts = shifts; this.holidays = holidays;
        this.leaves = leaves; this.leaveTypes = leaveTypes;
    }

    public List<Map<String, Object>> calendar(List<Employee> emps, LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng ngày không hợp lệ.");
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ xem tối đa " + MAX_DAYS + " ngày mỗi lần.");
        Map<Integer, WorkShift> shiftById = shifts.findAll().stream().collect(Collectors.toMap(WorkShift::getId, s -> s));
        Map<LocalDate, Holiday> holidayByDate = holidays.findByHolidayDateBetweenOrderByHolidayDate(from, to).stream().collect(Collectors.toMap(Holiday::getHolidayDate, h -> h));
        Map<Integer, LeaveType> typeById = leaveTypes.findAll().stream().collect(Collectors.toMap(LeaveType::getId, t -> t));
        List<LeaveRequest> allLeaves = leaves.findByStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual(
                List.of(LeaveRequest.PENDING, LeaveRequest.APPROVED), from, to);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Employee e : emps) {
            List<Assignment> asg = assignments.findByEmployeeIdOrderByEffectiveFromDesc(e.getId()).stream()
                    .map(x -> new Assignment(x.getShiftId(), x.getEffectiveFrom(), x.getEffectiveTo())).toList();
            Map<LocalDate, Integer> shiftByDate = ScheduleResolver.shiftByDate(asg, from, to);
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                Integer sid = shiftByDate.get(d);
                Holiday h = holidayByDate.get(d);
                LeaveRequest lv = null;
                for (LeaveRequest r : allLeaves)
                    if (r.getEmployeeId().equals(e.getId()) && !d.isBefore(r.getStartDate()) && !d.isAfter(r.getEndDate())) {
                        if (lv == null || LeaveRequest.APPROVED.equals(r.getStatus())) lv = r;
                    }
                String dayType;
                if (sid != null && sid == ScheduleResolver.CONFLICT) dayType = "SHIFT_CONFLICT";
                else if (h != null) dayType = "HOLIDAY";
                else if (lv != null && sid != null) dayType = LeaveRequest.APPROVED.equals(lv.getStatus()) ? "LEAVE" : "LEAVE_PENDING";
                else if (sid != null) dayType = "WORK";
                else dayType = "OFF";
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("employeeId", e.getId()); m.put("employeeCode", e.getEmployeeCode()); m.put("fullName", e.getFullName());
                m.put("department", e.getDepartment()); m.put("date", d); m.put("dayType", dayType);
                WorkShift s = sid == null || sid == ScheduleResolver.CONFLICT ? null : shiftById.get(sid);
                m.put("shiftCode", s == null ? null : s.getShiftCode()); m.put("shiftName", s == null ? null : s.getShiftName());
                m.put("startTime", s == null ? null : s.getStartTime()); m.put("endTime", s == null ? null : s.getEndTime());
                m.put("holidayName", h == null ? null : h.getName());
                m.put("leaveStatus", lv == null ? null : lv.getStatus());
                m.put("leaveType", lv == null ? null : typeById.get(lv.getLeaveTypeId()).getName());
                rows.add(m);
            }
        }
        return rows;
    }

    public Employee requireEmployee(Integer id) {
        return employees.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên."));
    }
}
