package attendqr_api.service;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Dashboard trên dữ liệu thật của kịch bản (logic chấm công thật). Số kỳ vọng tính tay từ mô tả trong Scenario. */
class DashboardServiceTest {
    final Scenario s = new Scenario();

    @SuppressWarnings("unchecked") static Map<String, Object> m(Object o) { return (Map<String, Object>) o; }
    @SuppressWarnings("unchecked") static List<Map<String, Object>> l(Object o) { return (List<Map<String, Object>>) o; }

    @Test void onTimeDayCountsPresentAndAbsentCarol() {
        Map<String, Object> t = m(s.dashboard.summary(Scenario.d(3)).get("today"));
        assertEquals(2L, t.get("scheduled"));
        assertEquals(1L, t.get("present"));
        assertEquals(1L, t.get("absent"));
        assertEquals(0L, t.get("late"));
    }
    @Test void lateDayIsCountedAsPresentAndLate() {
        Map<String, Object> t = m(s.dashboard.summary(Scenario.d(2)).get("today"));
        assertEquals(1L, t.get("present"));
        assertEquals(1L, t.get("late"));
    }
    @Test void leaveDayIsNotCountedAsAbsent() {
        Map<String, Object> d = s.dashboard.summary(Scenario.d(6));
        Map<String, Object> t = m(d.get("today"));
        assertEquals(1L, t.get("onLeave"));
        assertEquals(1L, t.get("absent"));                     // chỉ Carol
        assertEquals(0L, t.get("present"));
        List<Map<String, Object>> on = l(m(d.get("leave")).get("onLeaveToday"));
        assertEquals(1, on.size());
        assertEquals("Alice", on.get(0).get("fullName"));
    }
    @Test void paidHolidayIsHolidayNotAbsent() {
        Map<String, Object> t = m(s.dashboard.summary(Scenario.d(7)).get("today"));
        assertEquals(2L, t.get("holiday"));
        assertEquals(0L, t.get("absent"));
    }
    @Test void incompleteDayIsNotPresentNorAbsent() {
        Map<String, Object> t = m(s.dashboard.summary(Scenario.d(5)).get("today"));
        assertEquals(1L, t.get("incomplete"));
        assertEquals(0L, t.get("present"));
        assertEquals(1L, t.get("absent"));                     // Carol
    }
    @Test void adjustedDayByHrCountsAsWorked() {
        assertEquals(1L, m(s.dashboard.summary(Scenario.d(10)).get("today")).get("present"));
    }
    @Test void departmentBreakdown() {
        List<Map<String, Object>> dep = l(s.dashboard.summary(Scenario.d(3)).get("departments"));
        Map<String, Object> it = dep.stream().filter(x -> "IT".equals(x.get("department"))).findFirst().orElseThrow();
        Map<String, Object> kt = dep.stream().filter(x -> "Kế toán".equals(x.get("department"))).findFirst().orElseThrow();
        assertEquals(1L, it.get("present"));
        assertEquals(0L, it.get("absent"));
        assertEquals(0L, kt.get("present"));
        assertEquals(1L, kt.get("absent"));
    }
    @Test void headcountComesFromRealEmployees() {
        Map<String, Object> hc = m(s.dashboard.summary(Scenario.d(3)).get("headcount"));
        assertEquals(3, hc.get("active"));
        Map<String, Long> byDept = (Map<String, Long>) hc.get("byDepartment");
        assertEquals(2L, byDept.get("IT"));
        assertEquals(1L, byDept.get("Kế toán"));
    }
    @Test void sevenDayTrendMatchesDailyFacts() {
        List<Map<String, Object>> tr = l(s.dashboard.summary(Scenario.d(7)).get("trend7Days"));
        assertEquals(7, tr.size());
        assertEquals(Scenario.d(1), tr.get(0).get("date"));
        assertEquals(1L, tr.get(0).get("present"));            // d1: Alice
        assertEquals(1L, tr.get(1).get("late"));               // d2
        assertEquals(2L, tr.get(3).get("absent"));             // d4: cả hai vắng
        assertEquals(0L, tr.get(6).get("absent"));             // d7: lễ
        assertEquals(2L, tr.get(6).get("scheduled"));
    }
    @Test void monthToDateTotals() {
        Map<String, Object> mtd = m(s.dashboard.summary(Scenario.d(10)).get("monthToDate"));
        assertEquals(20L, mtd.get("scheduledDays"));
        assertEquals(5L, mtd.get("workedDays"));               // Alice: d1,d2,d3,d8,d10
        assertEquals(1L, mtd.get("lateDays"));
        assertEquals(9L, mtd.get("absentDays"));               // Alice d4 + Carol 8 ngày (trừ 2 ngày lễ)
        assertEquals(2L, mtd.get("onLeaveDays"));
    }
    @Test void recentCheckInsAreRealPunchesNewestFirst() {
        List<Map<String, Object>> rc = l(s.dashboard.summary(Scenario.d(3)).get("recentCheckIns"));
        assertEquals(1, rc.size());
        assertEquals("Alice", rc.get(0).get("fullName"));
    }
    @Test void pendingLeaveAppearsAndPayrollFollowsLatestRun() {
        Map<String, Object> lv = m(s.dashboard.summary(Scenario.d(3)).get("leave"));
        assertEquals(1L, lv.get("pendingCount"));
        assertEquals("Carol", l(lv.get("pending")).get(0).get("fullName"));
        assertTrue(m(s.dashboard.summary(Scenario.d(3)).get("payroll")).isEmpty());          // chưa có bảng lương nào
        s.payroll.generate("2026-09", null, null, null, "hr1");
        Map<String, Object> pr = m(s.dashboard.summary(Scenario.d(3)).get("payroll"));
        assertEquals("2026-09", pr.get("period"));
        assertEquals("DRAFT", pr.get("status"));
        assertEquals(2, m(pr.get("totals")).get("employees"));
    }
}
