package attendqr_api.service;

import attendqr_api.controller.AttendanceSummaryController;
import attendqr_api.core.DayClassifier;
import attendqr_api.core.PayrollCalculator.LeaveKind;
import attendqr_api.entity.Holiday;
import attendqr_api.entity.LeaveRequest;
import attendqr_api.entity.LeaveType;
import attendqr_api.repository.HolidayRepository;
import attendqr_api.repository.LeaveRequestRepository;
import attendqr_api.repository.LeaveTypeRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Ngày công "để hiển thị": lấy dữ liệu từ logic chấm công hiện có (AttendanceSummaryController.daily) rồi bổ sung
 * displayStatus (ON_LEAVE/HOLIDAY), holidayName, leaveType. Không thay đổi hay ghi dữ liệu gì.
 */
@Service
public class AttendanceViewService {
    private final AttendanceSummaryController summary;
    private final HolidayRepository holidays;
    private final LeaveRequestRepository leaves;
    private final LeaveTypeRepository leaveTypes;

    public AttendanceViewService(AttendanceSummaryController summary, HolidayRepository holidays, LeaveRequestRepository leaves, LeaveTypeRepository leaveTypes) {
        this.summary = summary; this.holidays = holidays; this.leaves = leaves; this.leaveTypes = leaveTypes;
    }

    /** from..to tối đa 32 ngày (giới hạn của daily()). employeeId == null: mọi nhân viên đang làm việc. */
    public List<Map<String, Object>> daily(LocalDate from, LocalDate to, Integer employeeId) {
        Map<LocalDate, Holiday> hol = holidays.findByHolidayDateBetweenOrderByHolidayDate(from, to).stream().collect(Collectors.toMap(Holiday::getHolidayDate, h -> h));
        Map<Integer, LeaveType> types = leaveTypes.findAll().stream().collect(Collectors.toMap(LeaveType::getId, t -> t));
        List<LeaveRequest> approved = leaves.findByStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual(List.of(LeaveRequest.APPROVED), from, to);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : summary.daily(from, to, employeeId)) {
            Map<String, Object> r = new LinkedHashMap<>(row);
            LocalDate date = (LocalDate) row.get("workDate");
            Integer empId = (Integer) row.get("employeeId");
            Holiday h = hol.get(date);
            LeaveType lt = null;
            for (LeaveRequest l : approved)
                if (l.getEmployeeId().equals(empId) && !date.isBefore(l.getStartDate()) && !date.isAfter(l.getEndDate())) { lt = types.get(l.getLeaveTypeId()); break; }
            LeaveKind kind = lt == null ? LeaveKind.NONE : Boolean.TRUE.equals(lt.getPaid()) ? LeaveKind.PAID : LeaveKind.UNPAID;
            r.put("displayStatus", DayClassifier.displayStatus(String.valueOf(row.get("status")), h != null, h != null && Boolean.TRUE.equals(h.getPaid()), kind));
            r.put("holidayName", h == null ? null : h.getName());
            r.put("leaveType", lt == null ? null : lt.getName());
            out.add(r);
        }
        return out;
    }
}
