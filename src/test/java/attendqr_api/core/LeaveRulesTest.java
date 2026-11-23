package attendqr_api.core;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class LeaveRulesTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }

    @Test void countsOnlyScheduledNonHolidayDays() {
        // Thứ Hai 2026-11-16 .. Chủ Nhật 22: có ca T2-T6 (16..20), ngày 18 là lễ
        List<Assignment> asg = List.of(new Assignment(1, d("2026-11-16"), d("2026-11-20")));
        Set<LocalDate> sched = ScheduleResolver.scheduledDates(asg, d("2026-11-16"), d("2026-11-22"));
        assertEquals(5, sched.size());
        assertEquals(new BigDecimal(4), LeaveRules.countLeaveDays(d("2026-11-16"), d("2026-11-22"), sched, Set.of(d("2026-11-18"))));
        assertEquals(new BigDecimal(5), LeaveRules.countLeaveDays(d("2026-11-16"), d("2026-11-22"), sched, Set.of()));
    }
    @Test void rangeWithNoScheduledDaysCountsZero() {
        assertEquals(new BigDecimal(0), LeaveRules.countLeaveDays(d("2026-11-21"), d("2026-11-22"), Set.of(), Set.of()));
    }
    @Test void invalidRangesRejected() {
        assertThrows(IllegalArgumentException.class, () -> LeaveRules.validateRange(d("2026-11-10"), d("2026-11-09")));
        assertThrows(IllegalArgumentException.class, () -> LeaveRules.validateRange(null, d("2026-11-09")));
        assertThrows(IllegalArgumentException.class, () -> LeaveRules.validateRange(d("2026-01-01"), d("2026-12-31")));
        LeaveRules.validateRange(d("2026-11-10"), d("2026-11-10"));   // 1 ngày hợp lệ
    }
    @Test void overlapBoundaries() {
        assertTrue(LeaveRules.overlaps(d("2026-11-01"), d("2026-11-05"), d("2026-11-05"), d("2026-11-09")));   // chạm 1 ngày
        assertFalse(LeaveRules.overlaps(d("2026-11-01"), d("2026-11-05"), d("2026-11-06"), d("2026-11-09")));  // liền kề
        assertTrue(LeaveRules.overlaps(d("2026-11-01"), d("2026-11-30"), d("2026-11-10"), d("2026-11-11")));   // chứa
        assertFalse(LeaveRules.overlaps(d("2026-12-01"), d("2026-12-02"), d("2026-11-01"), d("2026-11-30")));
    }
    @Test void quota() {
        BigDecimal q = new BigDecimal("12");
        assertTrue(LeaveRules.withinQuota(q, new BigDecimal("10"), new BigDecimal("2")));     // vừa đủ
        assertFalse(LeaveRules.withinQuota(q, new BigDecimal("10"), new BigDecimal("3")));
        assertTrue(LeaveRules.withinQuota(null, new BigDecimal("999"), new BigDecimal("999"))); // không giới hạn
        assertEquals(new BigDecimal("2"), LeaveRules.remaining(q, new BigDecimal("10")));
        assertEquals(new BigDecimal("0"), LeaveRules.remaining(q, new BigDecimal("15")));       // không âm
        assertNull(LeaveRules.remaining(null, new BigDecimal("3")));
    }
    @Test void assignmentBoundariesAndOpenEnded() {
        Assignment a = new Assignment(3, d("2026-11-01"), null);
        assertTrue(a.covers(d("2026-11-01")));
        assertFalse(a.covers(d("2026-10-31")));
        assertTrue(a.covers(d("2099-01-01")));
        assertFalse(new Assignment(3, d("2026-11-01"), d("2026-11-05")).covers(d("2026-11-06")));
    }
    @Test void conflictingAssignmentsAreMarkedAndExcludedFromScheduled() {
        List<Assignment> asg = List.of(new Assignment(1, d("2026-11-01"), d("2026-11-10")), new Assignment(2, d("2026-11-05"), d("2026-11-15")));
        Map<LocalDate, Integer> m = ScheduleResolver.shiftByDate(asg, d("2026-11-04"), d("2026-11-06"));
        assertEquals(1, m.get(d("2026-11-04")));
        assertEquals(ScheduleResolver.CONFLICT, m.get(d("2026-11-05")));
        assertFalse(ScheduleResolver.scheduledDates(asg, d("2026-11-04"), d("2026-11-06")).contains(d("2026-11-05")));
    }
}
