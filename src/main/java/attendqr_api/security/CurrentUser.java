package attendqr_api.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class CurrentUser {
    private CurrentUser() { }

    public static AuthPrincipal get(HttpServletRequest request) {
        Object p = request.getAttribute(AuthInterceptor.PRINCIPAL);
        if (p instanceof AuthPrincipal principal) return principal;
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Chưa đăng nhập.");
    }

    /** Nhân viên đang đăng nhập; báo lỗi rõ nếu tài khoản (vd ADMIN thuần) không gắn với hồ sơ nhân viên. */
    public static Integer requireEmployeeId(HttpServletRequest request) {
        Integer id = get(request).employeeId();
        if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tài khoản này không gắn với hồ sơ nhân viên.");
        return id;
    }
}
