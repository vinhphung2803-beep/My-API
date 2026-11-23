package attendqr_api.controller;

import attendqr_api.entity.Employee;
import attendqr_api.repository.EmployeeRepository;
import attendqr_api.service.ScheduleService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Lịch làm việc tổng hợp cho HR/ADMIN (ca + ngày lễ + nghỉ phép). Cổng nhân viên dùng /api/me/schedule. */
@RestController
@RequestMapping("/api/schedule")
public class ScheduleController {
    private final ScheduleService schedule;
    private final EmployeeRepository employees;
    public ScheduleController(ScheduleService schedule, EmployeeRepository employees) { this.schedule = schedule; this.employees = employees; }

    @GetMapping
    public List<Map<String, Object>> calendar(@RequestParam LocalDate from, @RequestParam LocalDate to,
                                              @RequestParam(required = false) Integer employeeId, @RequestParam(required = false) String department) {
        List<Employee> emps = employeeId != null ? List.of(schedule.requireEmployee(employeeId))
                : employees.findAll().stream().filter(e -> "Đang làm việc".equals(e.getStatus()))
                    .filter(e -> department == null || department.isBlank() || department.equals(e.getDepartment())).toList();
        return schedule.calendar(emps, from, to);
    }
}
