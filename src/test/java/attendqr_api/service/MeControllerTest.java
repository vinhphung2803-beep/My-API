package attendqr_api.service;

import attendqr_api.controller.MeController;
import attendqr_api.security.AuthInterceptor;
import attendqr_api.security.AuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Proxy;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Cổng nhân viên: chỉ thấy dữ liệu của CHÍNH MÌNH, danh tính lấy từ principal (token), không từ tham số client. */
class MeControllerTest {
    final Scenario s = new Scenario();
    final MeController me = new MeController(Fakes.proxy(attendqr_api.repository.EmployeeRepository.class, s.empRows), s.view, s.schedule, s.leaveService, s.payroll, s.reports);

    static HttpServletRequest requestOf(AuthPrincipal p) {
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(), new Class<?>[]{HttpServletRequest.class},
                (proxy, m, a) -> m.getName().equals("getAttribute") && AuthInterceptor.PRINCIPAL.equals(a[0]) ? p : null);
    }
    HttpServletRequest alice() { return requestOf(s.aliceP); }
    @SuppressWarnings("unchecked") static List<Map<String, Object>> l(Object o) { return (List<Map<String, Object>>) o; }

    @Test void attendanceContainsOnlyMyRowsWithMyStatuses() {
        Map<String, Object> out = me.attendance(alice(), Scenario.d(1), Scenario.d(10));
        List<Map<String, Object>> days = l(out.get("days"));
        assertEquals(10, days.size());
        assertTrue(days.stream().allMatch(r -> s.alice.getId().equals(r.get("employeeId"))));          // không lẫn Carol/Bob
        Map<String, Long> counts = (Map<String, Long>) out.get("countsByStatus");
        assertEquals(1L, counts.get("LATE"));
        assertEquals(2L, counts.get("ON_LEAVE"));
        assertEquals(1L, counts.get("HOLIDAY"));                                                         // chỉ d7; d8 có chấm công nên giữ ON_TIME
        assertEquals(4L, counts.get("ON_TIME"));                                                         // d1, d3, d8 và d10 (HR điều chỉnh)
        assertEquals(1L, counts.get("INCOMPLETE"));
        assertEquals(480L + 460L + 600L + 480L + 480L, ((Number) out.get("workedMinutes")).longValue());   // d1,d2,d3,d8,d10
    }
    @Test void profileHasNoHourlyRateAndMatchesAccount() {
        Map<String, Object> p = me.profile(alice());
        assertEquals("A001", p.get("employeeCode"));
        assertEquals("alice", p.get("username"));
        assertFalse(p.containsKey("hourlyRate"));
    }
    @Test void adminWithoutEmployeeLinkGetsClearErrorNotSomeoneElsesData() {
        HttpServletRequest admin = requestOf(s.adminP);
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> me.attendance(admin, Scenario.d(1), Scenario.d(3))).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> me.payslips(admin)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> me.leaveBalance(admin, 2026)).getStatusCode().value());
    }
    @Test void unauthenticatedRequestIsRejected() {
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> me.profile(requestOf(null))).getStatusCode().value());
    }
    @Test void invalidDateRangesRejected() {
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> me.attendance(alice(), Scenario.d(10), Scenario.d(1))).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> me.attendance(alice(), Scenario.d(1), java.time.LocalDate.of(2026, 12, 1))).getStatusCode().value());
    }
    @Test void scheduleShowsMyShiftsLeaveAndHolidays() {
        List<Map<String, Object>> cal = me.mySchedule(alice(), Scenario.d(5), Scenario.d(9));
        assertEquals(5, cal.size());
        assertTrue(cal.stream().allMatch(r -> s.alice.getId().equals(r.get("employeeId"))));
        assertEquals("WORK", cal.get(0).get("dayType"));       // d5
        assertEquals("LEAVE", cal.get(1).get("dayType"));      // d6 nghỉ phép đã duyệt
        assertEquals("HOLIDAY", cal.get(2).get("dayType"));    // d7
        assertEquals("HOLIDAY", cal.get(3).get("dayType"));    // d8
        assertEquals("LEAVE", cal.get(4).get("dayType"));      // d9 nghỉ không lương đã duyệt
    }
    @Test void payslipsEmptyUntilFinalizedThenOnlyMine() {
        assertTrue(l(me.payslips(alice())).isEmpty());
        var run = s.payroll.generate("2026-09", null, null, null, "hr1");
        assertTrue(l(me.payslips(alice())).isEmpty());          // nháp chưa hiện
        s.payroll.finalizeRun(run.getId(), "admin", true);
        List<Map<String, Object>> slips = l(me.payslips(alice()));
        assertEquals(1, slips.size());
        assertEquals("2026-09", slips.get(0).get("period"));
        assertEquals(s.alice.getId(), ((attendqr_api.entity.PayrollItem) slips.get(0).get("item")).getEmployeeId());
    }
}
