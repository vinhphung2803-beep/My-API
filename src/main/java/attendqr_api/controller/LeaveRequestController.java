package attendqr_api.controller;

import attendqr_api.entity.LeaveRequest;
import attendqr_api.repository.LeaveRequestRepository;
import attendqr_api.security.AuthPrincipal;
import attendqr_api.security.CurrentUser;
import attendqr_api.service.LeaveService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/leave-requests")
public class LeaveRequestController {
    private final LeaveService service;
    private final LeaveRequestRepository requests;

    public LeaveRequestController(LeaveService service, LeaveRequestRepository requests) { this.service = service; this.requests = requests; }

    /** Nhân viên: tạo đơn cho CHÍNH MÌNH (employeeId trong body bị bỏ qua). HR/ADMIN: có thể tạo thay nhân viên bằng employeeId. */
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(HttpServletRequest http, @RequestBody Map<String, Object> body) {
        AuthPrincipal me = CurrentUser.get(http);
        Integer employeeId = me.role().isManager() && body.get("employeeId") != null ? intOf(body.get("employeeId"), "employeeId") : CurrentUser.requireEmployeeId(http);
        try {
            LeaveRequest r = service.submit(me, employeeId, intOf(body.get("leaveTypeId"), "leaveTypeId"),
                    date(body.get("startDate"), "startDate"), date(body.get("endDate"), "endDate"), str(body.get("reason")));
            return service.views(List.of(r)).get(0);
        } catch (DataIntegrityViolationException e) {   // ràng buộc loại trừ ở DB bắt được đơn trùng do đua request
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Đã có đơn nghỉ trùng ngày.", e);
        }
    }

    @GetMapping("/mine")
    public List<Map<String, Object>> mine(HttpServletRequest http) {
        return service.views(requests.findByEmployeeIdOrderByStartDateDesc(CurrentUser.requireEmployeeId(http)));
    }

    /** HR/ADMIN: danh sách đơn, lọc theo trạng thái / nhân viên / khoảng ngày. */
    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String status, @RequestParam(required = false) Integer employeeId,
                                          @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        List<LeaveRequest> all = new ArrayList<>(status != null && !status.isBlank() ? requests.findByStatusOrderByRequestedAtAsc(status.trim().toUpperCase()) : requests.findAll());
        all.removeIf(r -> (employeeId != null && !employeeId.equals(r.getEmployeeId()))
                || (from != null && r.getEndDate().isBefore(from)) || (to != null && r.getStartDate().isAfter(to)));
        all.sort(Comparator.comparing(LeaveRequest::getRequestedAt).reversed());
        return service.views(all);
    }

    @PostMapping("/{id}/approve")
    public Map<String, Object> approve(HttpServletRequest http, @PathVariable Integer id, @RequestBody(required = false) Map<String, String> body) {
        return service.views(List.of(service.decide(CurrentUser.get(http), id, true, body == null ? null : body.get("note")))).get(0);
    }

    @PostMapping("/{id}/reject")
    public Map<String, Object> reject(HttpServletRequest http, @PathVariable Integer id, @RequestBody(required = false) Map<String, String> body) {
        return service.views(List.of(service.decide(CurrentUser.get(http), id, false, body == null ? null : body.get("note")))).get(0);
    }

    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(HttpServletRequest http, @PathVariable Integer id) {
        return service.views(List.of(service.cancel(CurrentUser.get(http), id))).get(0);
    }

    @GetMapping("/balance")
    public List<Map<String, Object>> balance(@RequestParam Integer employeeId, @RequestParam(required = false) Integer year) {
        return service.balance(employeeId, year == null ? LocalDate.now().getYear() : year);
    }

    private static String str(Object v) { return v == null ? "" : String.valueOf(v); }
    private static Integer intOf(Object v, String f) {
        try { return Integer.valueOf(String.valueOf(v)); } catch (NumberFormatException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, f + " không hợp lệ."); }
    }
    private static LocalDate date(Object v, String f) {
        try { return LocalDate.parse(String.valueOf(v)); } catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, f + " phải có dạng yyyy-MM-dd."); }
    }
}
