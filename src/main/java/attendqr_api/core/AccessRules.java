package attendqr_api.core;

import java.util.List;
import java.util.Set;

/**
 * Bảng phân quyền theo (phương thức, đường dẫn). Quy tắc khớp đầu tiên thắng; không khớp => chỉ HR/ADMIN.
 * Đặt tập trung một chỗ để dễ đọc và kiểm thử, thay vì rải annotation khắp controller.
 * Mẫu đường dẫn: "*" = một đoạn, "**" = phần còn lại.
 */
public final class AccessRules {
    public enum Level { PUBLIC, AUTHENTICATED, MANAGER, ADMIN_ONLY }

    private record Rule(Set<String> methods, String pattern, Level level) {
        boolean matches(String method, String path) { return (methods.isEmpty() || methods.contains(method)) && pathMatches(pattern, path); }
    }

    private static Rule r(Level level, String pattern, String... methods) { return new Rule(Set.of(methods), pattern, level); }

    private final List<Rule> rules;

    /** @param protectLegacy true: các endpoint cũ (nhân viên, ca làm, báo cáo công...) cũng yêu cầu HR/ADMIN.
     *                       Kiosk (POST /api/attendance/face, POST /api/face/enroll) luôn công khai vì kiosk không đăng nhập. */
    public AccessRules(boolean protectLegacy) {
        Level legacy = protectLegacy ? Level.MANAGER : Level.PUBLIC;
        this.rules = List.of(
            // --- công khai
            r(Level.PUBLIC, "/api/auth/login", "POST"),
            r(Level.PUBLIC, "/api/attendance/face", "POST"),   // kiosk chấm công
            r(Level.PUBLIC, "/api/face/enroll", "POST"),       // kiosk đăng ký khuôn mặt (hành vi cũ)
            // --- chỉ ADMIN
            r(Level.ADMIN_ONLY, "/api/accounts/**"),
            r(Level.ADMIN_ONLY, "/api/payroll/runs/*/finalize", "POST"),
            // --- mọi người đã đăng nhập
            r(Level.AUTHENTICATED, "/api/auth/**"),
            r(Level.AUTHENTICATED, "/api/notifications/**"),
            r(Level.AUTHENTICATED, "/api/me/**"),
            r(Level.AUTHENTICATED, "/api/leave-types", "GET"),
            r(Level.AUTHENTICATED, "/api/holidays", "GET"),
            r(Level.AUTHENTICATED, "/api/leave-requests", "POST"),
            r(Level.AUTHENTICATED, "/api/leave-requests/mine", "GET"),
            r(Level.AUTHENTICATED, "/api/leave-requests/*/cancel", "POST"),
            // --- HR + ADMIN (mới)
            r(Level.MANAGER, "/api/dashboard/**"),
            r(Level.MANAGER, "/api/reports/**"),
            r(Level.MANAGER, "/api/payroll/**"),
            r(Level.MANAGER, "/api/schedule/**"),
            r(Level.MANAGER, "/api/leave-requests/**"),
            r(Level.MANAGER, "/api/leave-types/**"),
            r(Level.MANAGER, "/api/holidays/**"),
            // --- endpoint cũ
            r(legacy, "/api/employees/**"),
            r(legacy, "/api/work-shifts/**"),
            r(legacy, "/api/attendance/**"),
            r(legacy, "/api/face/**")
        );
    }

    public Level levelFor(String method, String path) {
        String m = method == null ? "" : method.toUpperCase();
        String p = path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        for (Rule rule : rules) if (rule.matches(m, p)) return rule.level;
        return p.startsWith("/api/") ? Level.MANAGER : Level.PUBLIC;
    }

    public static boolean allows(Level level, Role role) {
        return switch (level) {
            case PUBLIC, AUTHENTICATED -> true;
            case MANAGER -> role != null && role.isManager();
            case ADMIN_ONLY -> role == Role.ADMIN;
        };
    }

    static boolean pathMatches(String pattern, String path) {
        String[] pp = pattern.split("/"), xx = path.split("/");
        for (int i = 0; i < pp.length; i++) {
            if (pp[i].equals("**")) return true;
            if (i >= xx.length) return false;
            if (!pp[i].equals("*") && !pp[i].equals(xx[i])) return false;
        }
        return pp.length == xx.length;
    }
}
