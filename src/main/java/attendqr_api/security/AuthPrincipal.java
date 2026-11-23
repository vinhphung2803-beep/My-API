package attendqr_api.security;

import attendqr_api.core.Role;

/** Người dùng đã xác thực của request hiện tại (đọc lại từ DB mỗi request nên đổi vai trò/khóa tài khoản có hiệu lực ngay). */
public record AuthPrincipal(Integer accountId, String username, Role role, Integer employeeId) {
    public String actor() { return username; }
}
