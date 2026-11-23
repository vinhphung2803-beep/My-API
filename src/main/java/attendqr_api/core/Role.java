package attendqr_api.core;

/** Vai trò hệ thống. ADMIN quản lý tài khoản và chốt lương; HR quản lý nhân sự/chấm công; EMPLOYEE chỉ xem dữ liệu của mình. */
public enum Role {
    ADMIN, HR, EMPLOYEE;

    public boolean isManager() { return this == ADMIN || this == HR; }

    public static Role parse(String v) {
        try { return valueOf(v == null ? "" : v.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Vai trò phải là ADMIN, HR hoặc EMPLOYEE."); }
    }
}
