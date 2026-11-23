package attendqr_api.security;

import attendqr_api.core.AccessRules;
import attendqr_api.core.Role;
import attendqr_api.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** Kiểm tra Bearer token và vai trò theo AccessRules cho mọi /api/**. */
@Component
public class AuthInterceptor implements HandlerInterceptor {
    public static final String PRINCIPAL = "attendqr.principal";
    private final AccessRules rules;
    private final AuthService auth;

    public AuthInterceptor(AccessRules rules, AuthService auth) { this.rules = rules; this.auth = auth; }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;   // CORS preflight
        AccessRules.Level level = rules.levelFor(request.getMethod(), request.getRequestURI());
        Optional<AuthPrincipal> principal = auth.authenticate(bearer(request));
        principal.ifPresent(p -> request.setAttribute(PRINCIPAL, p));       // gắn cả ở endpoint công khai nếu có token hợp lệ
        if (level == AccessRules.Level.PUBLIC) return true;
        if (principal.isEmpty()) return deny(response, 401, "UNAUTHORIZED", "Cần đăng nhập (header Authorization: Bearer <token>).");
        Role role = principal.get().role();
        if (!AccessRules.allows(level, role)) return deny(response, 403, "FORBIDDEN", "Vai trò " + role + " không có quyền thực hiện thao tác này.");
        return true;
    }

    private static String bearer(HttpServletRequest request) {
        String h = request.getHeader("Authorization");
        return h != null && h.regionMatches(true, 0, "Bearer ", 0, 7) ? h.substring(7).trim() : null;
    }

    private static boolean deny(HttpServletResponse response, int status, String error, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        String json = "{\"status\":" + status + ",\"error\":\"" + error + "\",\"message\":\"" + message.replace("\"", "'") + "\"}";
        response.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
        return false;
    }
}
