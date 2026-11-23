package attendqr_api.core;

import attendqr_api.core.PayrollCalculator.LeaveKind;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DayClassifierTest {
    @Test void absentOnApprovedLeaveIsOnLeave() {
        assertEquals("ON_LEAVE", DayClassifier.displayStatus("ABSENT", false, false, LeaveKind.PAID));
        assertEquals("ON_LEAVE", DayClassifier.displayStatus("ABSENT", false, false, LeaveKind.UNPAID));
        assertEquals("ON_LEAVE", DayClassifier.displayStatus("SCHEDULED", false, false, LeaveKind.PAID));
    }
    @Test void paidHolidayBeatsLeave() {
        assertEquals("HOLIDAY", DayClassifier.displayStatus("ABSENT", true, true, LeaveKind.PAID));
        assertEquals("ON_LEAVE", DayClassifier.displayStatus("ABSENT", true, false, LeaveKind.PAID));   // lễ không lương không đè nghỉ phép
        assertEquals("ABSENT", DayClassifier.displayStatus("ABSENT", true, false, LeaveKind.NONE));
    }
    @Test void daysWithPunchesKeepRawStatus() {
        for (String s : new String[]{"ON_TIME", "LATE", "EARLY_LEAVE", "LATE_AND_EARLY", "INCOMPLETE", "IN_PROGRESS"})
            assertEquals(s, DayClassifier.displayStatus(s, true, true, LeaveKind.PAID), s);
        assertEquals("NO_SHIFT", DayClassifier.displayStatus("NO_SHIFT", true, true, LeaveKind.PAID));
        assertNull(DayClassifier.displayStatus(null, false, false, LeaveKind.NONE));
    }
    @Test void plainAbsentStaysAbsent() { assertEquals("ABSENT", DayClassifier.displayStatus("ABSENT", false, false, LeaveKind.NONE)); }
    @Test void presence() {
        assertTrue(DayClassifier.isPresent("LATE"));
        assertTrue(DayClassifier.isPresent("IN_PROGRESS"));
        assertFalse(DayClassifier.isPresent("ABSENT"));
        assertFalse(DayClassifier.isPresent("ON_LEAVE"));
        assertFalse(DayClassifier.isPresent("INCOMPLETE"));
    }
}
