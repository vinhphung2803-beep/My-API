package attendqr_api.controller;

import attendqr_api.core.PasswordHasher;
import attendqr_api.core.Role;
import attendqr_api.entity.Employee;
import attendqr_api.entity.UserAccount;
import attendqr_api.repository.EmployeeRepository;
import attendqr_api.repository.UserAccountRepository;
import attendqr_api.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;

/** Quản lý tài khoản (chỉ ADMIN). Không có API xóa: khóa tài khoản bằng active=false để giữ lịch sử. */
@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final UserAccountRepository accounts;
    private final EmployeeRepository employees;

    public AccountController(UserAccountRepository accounts, EmployeeRepository employees) { this.accounts = accounts; this.employees = employees; }

    @GetMapping
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (UserAccount a : accounts.findAll()) out.add(view(a));
        out.sort(Comparator.comparing(m -> String.valueOf(m.get("username")).toLowerCase()));
        return out;
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username")).trim();
        String password = str(body.get("password"));
        Role role = parseRole(body.get("role"));
        Integer employeeId = intOrNull(body.get("employeeId"));
        validateUsername(username);
        if (password.length() < 8) throw bad("Mật khẩu phải có ít nhất 8 ký tự.");
        if (accounts.existsByUsernameIgnoreCase(username)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên đăng nhập đã tồn tại.");
        checkEmployeeLink(role, employeeId, null);
        UserAccount a = new UserAccount();
        a.setUsername(username); a.setPasswordHash(PasswordHasher.hash(password)); a.setRole(role.name());
        a.setEmployeeId(employeeId); a.setActive(true); a.setCreatedAt(OffsetDateTime.now(ZONE));
        return view(accounts.save(a));
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(HttpServletRequest request, @PathVariable Integer id, @RequestBody Map<String, Object> body) {
        UserAccount a = accounts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản."));
        Role role = body.containsKey("role") ? parseRole(body.get("role")) : Role.parse(a.getRole());
        Integer employeeId = body.containsKey("employeeId") ? intOrNull(body.get("employeeId")) : a.getEmployeeId();
        boolean active = body.containsKey("active") ? Boolean.parseBoolean(String.valueOf(body.get("active"))) : Boolean.TRUE.equals(a.getActive());
        checkEmployeeLink(role, employeeId, id);
        boolean wasActiveAdmin = Role.ADMIN.name().equals(a.getRole()) && Boolean.TRUE.equals(a.getActive());
        if (wasActiveAdmin && (role != Role.ADMIN || !active) && accounts.countByRoleAndActiveTrue(Role.ADMIN.name()) <= 1)
            throw bad("Không thể hạ quyền hoặc khóa ADMIN đang hoạt động cuối cùng.");
        if (!active && CurrentUser.get(request).accountId().equals(id)) throw bad("Không thể tự khóa tài khoản của chính mình.");
        a.setRole(role.name()); a.setEmployeeId(employeeId); a.setActive(active);
        return view(accounts.save(a));
    }

    @PostMapping("/{id}/reset-password")
    public Map<String, Object> resetPassword(@PathVariable Integer id, @RequestBody Map<String, String> body) {
        UserAccount a = accounts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản."));
        String pwd = body.getOrDefault("newPassword", "");
        if (pwd.length() < 8) throw bad("Mật khẩu mới phải có ít nhất 8 ký tự.");
        a.setPasswordHash(PasswordHasher.hash(pwd));
        accounts.save(a);
        return Map.of("reset", true);
    }

    private void checkEmployeeLink(Role role, Integer employeeId, Integer selfId) {
        if (role == Role.EMPLOYEE && employeeId == null) throw bad("Tài khoản EMPLOYEE phải gắn với một nhân viên (employeeId).");
        if (employeeId == null) return;
        if (!employees.existsById(employeeId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên.");
        accounts.findByEmployeeId(employeeId).filter(o -> !o.getId().equals(selfId))
                .ifPresent(o -> { throw new ResponseStatusException(HttpStatus.CONFLICT, "Nhân viên này đã có tài khoản '" + o.getUsername() + "'."); });
    }

    private Map<String, Object> view(UserAccount a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId()); m.put("username", a.getUsername()); m.put("role", a.getRole()); m.put("active", a.getActive());
        m.put("employeeId", a.getEmployeeId());
        if (a.getEmployeeId() != null) {
            Employee e = employees.findById(a.getEmployeeId()).orElse(null);
            if (e != null) { m.put("employeeCode", e.getEmployeeCode()); m.put("fullName", e.getFullName()); }
        }
        m.put("createdAt", a.getCreatedAt()); m.put("lastLoginAt", a.getLastLoginAt());
        return m;   // KHÔNG bao giờ trả password_hash
    }

    private static void validateUsername(String u) {
        if (!u.matches("^[A-Za-z0-9._@-]{3,60}$")) throw bad("Tên đăng nhập 3-60 ký tự gồm chữ, số và . _ @ -");
    }
    private static Role parseRole(Object v) {
        try { return Role.parse(str(v)); } catch (IllegalArgumentException e) { throw bad(e.getMessage()); }
    }
    private static Integer intOrNull(Object v) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        try { return Integer.valueOf(String.valueOf(v)); } catch (NumberFormatException e) { throw bad("employeeId không hợp lệ."); }
    }
    private static String str(Object v) { return v == null ? "" : String.valueOf(v); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
