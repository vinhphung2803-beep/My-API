package attendqr_api.controller;

import attendqr_api.core.PasswordHasher;
import attendqr_api.entity.UserAccount;
import attendqr_api.repository.EmployeeRepository;
import attendqr_api.repository.UserAccountRepository;
import attendqr_api.security.AuthPrincipal;
import attendqr_api.security.CurrentUser;
import attendqr_api.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final UserAccountRepository accounts;
    private final EmployeeRepository employees;

    public AuthController(AuthService auth, UserAccountRepository accounts, EmployeeRepository employees) {
        this.auth = auth; this.accounts = accounts; this.employees = employees;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body) {
        AuthService.LoginResult r = auth.login(body.get("username"), body.get("password"))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai tên đăng nhập hoặc mật khẩu."));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", r.token());
        out.put("tokenType", "Bearer");
        out.put("expiresInSeconds", r.expiresInSeconds());
        out.put("user", describe(r.user()));
        return out;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) { return describe(CurrentUser.get(request)); }

    @PostMapping("/change-password")
    public Map<String, Object> changePassword(HttpServletRequest request, @RequestBody Map<String, String> body) {
        AuthPrincipal me = CurrentUser.get(request);
        UserAccount acc = accounts.findById(me.accountId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại."));
        String current = body.getOrDefault("currentPassword", ""), next = body.getOrDefault("newPassword", "");
        if (!PasswordHasher.verify(current, acc.getPasswordHash())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng.");
        if (next.length() < 8) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải có ít nhất 8 ký tự.");
        acc.setPasswordHash(PasswordHasher.hash(next));
        accounts.save(acc);
        return Map.of("changed", true);
    }

    private Map<String, Object> describe(AuthPrincipal p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("accountId", p.accountId());
        m.put("username", p.username());
        m.put("role", p.role().name());
        m.put("employeeId", p.employeeId());
        if (p.employeeId() != null) employees.findById(p.employeeId()).ifPresent(e -> {
            m.put("employeeCode", e.getEmployeeCode());
            m.put("fullName", e.getFullName());
            m.put("department", e.getDepartment());
        });
        return m;
    }
}
