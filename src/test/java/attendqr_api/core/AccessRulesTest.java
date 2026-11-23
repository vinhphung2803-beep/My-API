package attendqr_api.core;

import attendqr_api.core.AccessRules.Level;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AccessRulesTest {
    private final AccessRules strict = new AccessRules(true);
    private final AccessRules open = new AccessRules(false);

    @Test void kioskAndLoginArePublicEvenWhenLegacyProtected() {
        assertEquals(Level.PUBLIC, strict.levelFor("POST", "/api/auth/login"));
        assertEquals(Level.PUBLIC, strict.levelFor("POST", "/api/attendance/face"));
        assertEquals(Level.PUBLIC, strict.levelFor("POST", "/api/face/enroll"));
    }
    @Test void legacyEndpointsFollowProtectFlag() {
        for (String p : new String[]{"/api/employees", "/api/employees/5", "/api/work-shifts", "/api/work-shifts/assignments/3",
                "/api/attendance", "/api/attendance/daily", "/api/attendance/monthly", "/api/attendance/adjustments", "/api/face/gallery"}) {
            assertEquals(Level.MANAGER, strict.levelFor("GET", p), p);
            assertEquals(Level.PUBLIC, open.levelFor("GET", p), p);
        }
        assertEquals(Level.MANAGER, strict.levelFor("DELETE", "/api/face/NV001"));       // chỉ POST enroll là công khai
        assertEquals(Level.MANAGER, strict.levelFor("GET", "/api/attendance/face"));     // GET không phải của kiosk
    }
    @Test void newEndpointsAlwaysProtectedRegardlessOfFlag() {
        for (AccessRules r : new AccessRules[]{strict, open}) {
            assertEquals(Level.MANAGER, r.levelFor("GET", "/api/dashboard/summary"));
            assertEquals(Level.MANAGER, r.levelFor("GET", "/api/payroll/runs"));
            assertEquals(Level.MANAGER, r.levelFor("GET", "/api/reports/payroll.xlsx"));
            assertEquals(Level.ADMIN_ONLY, r.levelFor("GET", "/api/accounts"));
            assertEquals(Level.ADMIN_ONLY, r.levelFor("POST", "/api/payroll/runs/12/finalize"));
        }
    }
    @Test void selfServiceEndpointsNeedOnlyLogin() {
        for (String[] mp : new String[][]{{"GET", "/api/me/attendance"}, {"GET", "/api/me/payslips"}, {"GET", "/api/notifications"},
                {"POST", "/api/notifications/3/read"}, {"GET", "/api/leave-types"}, {"GET", "/api/holidays"},
                {"POST", "/api/leave-requests"}, {"GET", "/api/leave-requests/mine"}, {"POST", "/api/leave-requests/9/cancel"},
                {"GET", "/api/auth/me"}, {"POST", "/api/auth/change-password"}})
            assertEquals(Level.AUTHENTICATED, strict.levelFor(mp[0], mp[1]), mp[0] + " " + mp[1]);
    }
    @Test void approvingOrListingAllLeaveIsManagerOnly() {
        assertEquals(Level.MANAGER, strict.levelFor("GET", "/api/leave-requests"));
        assertEquals(Level.MANAGER, strict.levelFor("POST", "/api/leave-requests/9/approve"));
        assertEquals(Level.MANAGER, strict.levelFor("POST", "/api/leave-requests/9/reject"));
        assertEquals(Level.MANAGER, strict.levelFor("POST", "/api/holidays"));
        assertEquals(Level.MANAGER, strict.levelFor("PUT", "/api/leave-types/2"));
    }
    @Test void trailingSlashAndCaseOfMethodHandled() {
        assertEquals(Level.ADMIN_ONLY, strict.levelFor("get", "/api/accounts/"));
    }
    @Test void unknownApiPathDefaultsToManagerNonApiIsPublic() {
        assertEquals(Level.MANAGER, strict.levelFor("GET", "/api/chua-co-endpoint-nay"));
        assertEquals(Level.PUBLIC, strict.levelFor("GET", "/error"));
    }
    @Test void roleMatrix() {
        assertTrue(AccessRules.allows(Level.ADMIN_ONLY, Role.ADMIN));
        assertFalse(AccessRules.allows(Level.ADMIN_ONLY, Role.HR));
        assertTrue(AccessRules.allows(Level.MANAGER, Role.HR));
        assertTrue(AccessRules.allows(Level.MANAGER, Role.ADMIN));
        assertFalse(AccessRules.allows(Level.MANAGER, Role.EMPLOYEE));
        assertTrue(AccessRules.allows(Level.AUTHENTICATED, Role.EMPLOYEE));
        assertFalse(AccessRules.allows(Level.MANAGER, null));
    }
    @Test void patternMatching() {
        assertTrue(AccessRules.pathMatches("/api/a/*/b", "/api/a/1/b"));
        assertFalse(AccessRules.pathMatches("/api/a/*/b", "/api/a/1/2/b"));
        assertFalse(AccessRules.pathMatches("/api/a/*", "/api/a"));
        assertTrue(AccessRules.pathMatches("/api/a/**", "/api/a"));
        assertTrue(AccessRules.pathMatches("/api/a/**", "/api/a/x/y/z"));
    }
}
