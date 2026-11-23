package attendqr_api.controller;

import attendqr_api.entity.Employee;
import attendqr_api.entity.EmployeeShift;
import attendqr_api.entity.WorkShift;
import attendqr_api.service.NotificationService;
import attendqr_api.repository.EmployeeRepository;
import attendqr_api.repository.EmployeeShiftRepository;
import attendqr_api.repository.WorkShiftRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/work-shifts")
@CrossOrigin(origins = {"https://vinhphung2803-beep.github.io", "http://localhost:5500", "http://127.0.0.1:5500", "http://localhost:8080"})
public class WorkShiftController {
    private final WorkShiftRepository shifts;
    private final EmployeeShiftRepository assignments;
    private final EmployeeRepository employees;
    private final NotificationService notifications;
    public WorkShiftController(WorkShiftRepository shifts, EmployeeShiftRepository assignments, EmployeeRepository employees, NotificationService notifications) {
        this.shifts = shifts; this.assignments = assignments; this.employees = employees; this.notifications = notifications;
    }

    @GetMapping public List<WorkShift> list() { return shifts.findAll(); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public WorkShift create(@RequestBody WorkShift shift) {
        validate(shift);
        if (shifts.existsByShiftCodeIgnoreCase(shift.getShiftCode().trim())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã ca đã tồn tại.");
        shift.setShiftCode(shift.getShiftCode().trim().toUpperCase());
        if (shift.getActive() == null) shift.setActive(true);
        return shifts.save(shift);
    }

    @PutMapping("/{id}")
    public WorkShift update(@PathVariable Integer id, @RequestBody WorkShift input) {
        validate(input);
        WorkShift old = shifts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca làm."));
        shifts.findByShiftCodeIgnoreCase(input.getShiftCode().trim()).filter(s -> !s.getId().equals(id)).ifPresent(s -> { throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã ca đã tồn tại."); });
        old.setShiftCode(input.getShiftCode().trim().toUpperCase()); old.setShiftName(input.getShiftName().trim());
        old.setStartTime(input.getStartTime()); old.setEndTime(input.getEndTime());
        old.setBreakMinutes(input.getBreakMinutes()); old.setLateGraceMinutes(input.getLateGraceMinutes());
        old.setEarlyLeaveGraceMinutes(input.getEarlyLeaveGraceMinutes()); old.setActive(input.getActive() == null || input.getActive());
        return shifts.save(old);
    }

    @PostMapping("/assignments") @ResponseStatus(HttpStatus.CREATED)
    public EmployeeShift assign(@RequestBody EmployeeShift input) {
        if (input == null || input.getEmployeeId() == null || input.getShiftId() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu employeeId hoặc shiftId.");
        Employee employee = employees.findById(input.getEmployeeId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên."));
        WorkShift shift = shifts.findById(input.getShiftId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca làm."));
        if (!Boolean.TRUE.equals(shift.getActive())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ca làm đã ngừng hoạt động.");
        if (input.getEffectiveFrom() == null || (input.getEffectiveTo() != null && input.getEffectiveTo().isBefore(input.getEffectiveFrom()))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng ngày phân ca không hợp lệ.");
        if (!"Đang làm việc".equals(employee.getStatus())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ phân ca cho nhân viên đang làm việc.");
        for (EmployeeShift old : assignments.findByEmployeeIdOrderByEffectiveFromDesc(employee.getId())) {
            LocalDate oldEnd = old.getEffectiveTo() == null ? LocalDate.MAX : old.getEffectiveTo();
            LocalDate newEnd = input.getEffectiveTo() == null ? LocalDate.MAX : input.getEffectiveTo();
            if (!input.getEffectiveFrom().isAfter(oldEnd) && !old.getEffectiveFrom().isAfter(newEnd)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Nhân viên đã có lịch phân ca trùng khoảng thời gian.");
        }
        EmployeeShift saved = assignments.save(input);
        notifications.scheduleChanged(employee.getId(), shift.getShiftName(), saved.getEffectiveFrom(), saved.getEffectiveTo());   // không bao giờ ném lỗi
        return saved;
    }

    @PutMapping("/assignments/{id}")
    public EmployeeShift updateAssignment(@PathVariable Integer id, @RequestBody EmployeeShift input) {
        EmployeeShift current = assignments.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch phân ca."));
        if (input.getShiftId() != null) {
            WorkShift shift = shifts.findById(input.getShiftId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca làm."));
            if (!Boolean.TRUE.equals(shift.getActive())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ca làm đã ngừng hoạt động.");
            current.setShiftId(input.getShiftId());
        }
        if (input.getEffectiveFrom() != null) current.setEffectiveFrom(input.getEffectiveFrom());
        current.setEffectiveTo(input.getEffectiveTo());
        if (current.getEffectiveTo() != null && current.getEffectiveTo().isBefore(current.getEffectiveFrom())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng ngày phân ca không hợp lệ.");
        LocalDate newEnd = current.getEffectiveTo() == null ? LocalDate.MAX : current.getEffectiveTo();
        for (EmployeeShift old : assignments.findByEmployeeIdOrderByEffectiveFromDesc(current.getEmployeeId())) {
            if (old.getId().equals(id)) continue;
            LocalDate oldEnd = old.getEffectiveTo() == null ? LocalDate.MAX : old.getEffectiveTo();
            if (!current.getEffectiveFrom().isAfter(oldEnd) && !old.getEffectiveFrom().isAfter(newEnd)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Lịch phân ca bị trùng với một lịch khác.");
        }
        EmployeeShift saved = assignments.save(current);
        shifts.findById(saved.getShiftId()).ifPresent(sh -> notifications.scheduleChanged(saved.getEmployeeId(), sh.getShiftName(), saved.getEffectiveFrom(), saved.getEffectiveTo()));
        return saved;
    }

    @GetMapping("/assignments/{employeeId}")
    public List<EmployeeShift> assignments(@PathVariable Integer employeeId) {
        if (!employees.existsById(employeeId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên.");
        return assignments.findByEmployeeIdOrderByEffectiveFromDesc(employeeId);
    }

    private void validate(WorkShift s) {
        if (s == null || s.getShiftCode() == null || s.getShiftCode().isBlank() || s.getShiftName() == null || s.getShiftName().isBlank() || s.getStartTime() == null || s.getEndTime() == null || s.getBreakMinutes() == null || s.getBreakMinutes() < 0 || s.getLateGraceMinutes() == null || s.getLateGraceMinutes() < 0 || s.getEarlyLeaveGraceMinutes() == null || s.getEarlyLeaveGraceMinutes() < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thông tin ca làm không hợp lệ.");
        if (s.getStartTime().equals(s.getEndTime())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giờ bắt đầu và kết thúc không được trùng nhau.");
    }
}
