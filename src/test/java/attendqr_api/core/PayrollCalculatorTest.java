package attendqr_api.core;

import attendqr_api.core.PayrollCalculator.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Số liệu kỳ vọng được TÍNH TAY (lương 50.000 đ/giờ, ca 8 giờ = 480 phút). */
class PayrollCalculatorTest {
    static final BigDecimal RATE = new BigDecimal("50000");
    static final Params P = new Params(new BigDecimal("1.5"), new BigDecimal("2.0"));
    static final LocalDate D = LocalDate.of(2026, 10, 1);

    static DayInput day(String status, long worked) { return new DayInput(D, status, 480, worked, false, false, LeaveKind.NONE); }
    static DayInput leave(String status, LeaveKind k) { return new DayInput(D, status, 480, 0, false, false, k); }
    static DayInput holiday(String status, long worked, boolean paid) { return new DayInput(D, status, 480, worked, true, paid, LeaveKind.NONE); }
    static Result calc(DayInput... days) { return PayrollCalculator.calculate(RATE, List.of(days), P, null, null); }
    static BigDecimal bd(long v) { return BigDecimal.valueOf(v); }

    @Test void fullOnTimeDayPaysEightHours() {
        Result r = calc(day("ON_TIME", 480));
        assertEquals(480, r.regularMinutes());
        assertEquals(bd(400000), r.regularPay());
        assertEquals(bd(400000), r.netPay());
        assertEquals(1, r.workedDays());
    }
    @Test void lateDayIsPaidForMinutesActuallyWorkedAndCounted() {
        Result r = calc(day("LATE", 450));
        assertEquals(bd(375000), r.regularPay());
        assertEquals(1, r.lateDays());
    }
    @Test void overtimeBeyondShiftUsesMultiplier() {
        Result r = calc(day("ON_TIME", 540));             // 9 giờ: 8 thường + 1 giờ tăng ca
        assertEquals(480, r.regularMinutes());
        assertEquals(60, r.overtimeMinutes());
        assertEquals(bd(400000), r.regularPay());
        assertEquals(bd(75000), r.overtimePay());         // 50.000 × 1h × 1.5
        assertEquals(bd(475000), r.netPay());
    }
    @Test void absentPendingIncompleteAreUnpaidButCounted() {
        Result r = calc(day("ABSENT", 0), day("INCOMPLETE", 0), day("PENDING", 0), day("SCHEDULED", 0), day("IN_PROGRESS", 0));
        assertEquals(bd(0), r.netPay());
        assertEquals(5, r.scheduledDays());
        assertEquals(1, r.absentDays());
        assertEquals(1, r.incompleteDays());
        assertEquals(3, r.pendingDays());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("thiếu giờ")));
    }
    @Test void daysWithoutAShiftAreIgnoredAndShiftProblemsWarn() {
        Result r = calc(day("NO_SHIFT", 0), day("SHIFT_CONFLICT", 0), day("SHIFT_NOT_FOUND", 0));
        assertEquals(0, r.scheduledDays());
        assertEquals(bd(0), r.netPay());
        assertTrue(r.warnings().get(0).startsWith("2 ngày"));   // NO_SHIFT là bình thường, chỉ 2 ngày lỗi phân ca
    }
    @Test void paidLeavePaysScheduledMinutesUnpaidLeavePaysNothing() {
        Result r = calc(leave("ABSENT", LeaveKind.PAID), leave("ABSENT", LeaveKind.UNPAID), leave("SCHEDULED", LeaveKind.PAID));
        assertEquals(2, r.paidLeaveDays());
        assertEquals(1, r.unpaidLeaveDays());
        assertEquals(0, r.absentDays());                  // nghỉ có phép KHÔNG bị tính là vắng
        assertEquals(bd(800000), r.leavePay());
        assertEquals(bd(800000), r.netPay());
    }
    @Test void punchedDayDuringLeaveCountsAsWorkedWithWarning() {
        Result r = calc(new DayInput(D, "ON_TIME", 480, 480, false, false, LeaveKind.PAID));
        assertEquals(bd(400000), r.regularPay());
        assertEquals(0, r.paidLeaveDays());               // không trả trùng
        assertEquals(bd(400000), r.netPay());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("đơn nghỉ")));
    }
    @Test void paidHolidayWorkedUsesHolidayMultiplier() {
        Result r = calc(holiday("ON_TIME", 480, true));
        assertEquals(480, r.holidayWorkMinutes());
        assertEquals(bd(800000), r.holidayWorkPay());     // 50.000 × 8h × 2.0
        assertEquals(0, r.regularMinutes());              // không trả trùng như ngày thường
    }
    @Test void paidHolidayNotWorkedPaysScheduledMinutesEvenIfOnLeave() {
        Result r = calc(holiday("ABSENT", 0, true), new DayInput(D, "ABSENT", 480, 0, true, true, LeaveKind.UNPAID));
        assertEquals(2, r.paidHolidayDays());
        assertEquals(bd(800000), r.holidayPay());
        assertEquals(0, r.absentDays());
        assertEquals(0, r.unpaidLeaveDays());             // lễ ưu tiên hơn nghỉ
    }
    @Test void unpaidHolidayBehavesLikeNormalDay() {
        Result worked = calc(holiday("ON_TIME", 480, false));
        assertEquals(bd(400000), worked.regularPay());
        assertEquals(0, worked.holidayWorkMinutes());
        assertEquals(1, calc(holiday("ABSENT", 0, false)).absentDays());
    }
    @Test void roundingHalfUpToWholeDongOnce() {
        Result r = PayrollCalculator.calculate(new BigDecimal("45500"), List.of(day("ON_TIME", 25)), P, null, null);
        assertEquals(bd(18958), r.regularPay());          // 45.500 × 25 / 60 = 18.958,33
        assertEquals(bd(833), PayrollCalculator.calculate(RATE, List.of(day("ON_TIME", 1)), P, null, null).regularPay());   // 833,33
        assertEquals(bd(1), PayrollCalculator.calculate(new BigDecimal("30"), List.of(day("ON_TIME", 1)), P, null, null).regularPay());   // đúng 0,5 làm tròn lên
    }
    @Test void allowancesAndDeductionsAdjustNet() {
        Result r = PayrollCalculator.calculate(RATE, List.of(day("ON_TIME", 480)), P, new BigDecimal("100000"), new BigDecimal("30000"));
        assertEquals(bd(500000), r.grossPay());
        assertEquals(bd(470000), r.netPay());
    }
    @Test void netNeverNegativeAndWarns() {
        Result r = PayrollCalculator.calculate(RATE, List.of(day("ON_TIME", 60)), P, null, new BigDecimal("100000"));   // gross 50.000
        assertEquals(bd(0), r.netPay());
        assertEquals(bd(50000), r.grossPay());
        assertTrue(r.warnings().get(0).contains("50000"));
    }
    @Test void suspiciousLongOvertimeWarns() {
        assertTrue(calc(day("ON_TIME", 480 + 300)).warnings().stream().anyMatch(w -> w.contains("quên chấm công ra")));
        assertFalse(calc(day("ON_TIME", 480 + 240)).warnings().stream().anyMatch(w -> w.contains("quên")));   // đúng ngưỡng: chưa cảnh báo
    }
    @Test void aFullMonthAddsUpExactly() {
        List<DayInput> days = new ArrayList<>();
        for (int i = 0; i < 20; i++) days.add(day("ON_TIME", 480));
        days.add(day("ON_TIME", 540)); days.add(leave("ABSENT", LeaveKind.PAID)); days.add(day("ABSENT", 0)); days.add(holiday("ABSENT", 0, true));
        Result r = PayrollCalculator.calculate(RATE, days, P, new BigDecimal("200000"), new BigDecimal("50000"));
        assertEquals(24, r.scheduledDays());
        assertEquals(21, r.workedDays());
        assertEquals(bd(21 * 400000 + 75000), r.regularPay().add(r.overtimePay()));
        assertEquals(bd(21 * 400000 + 75000 + 400000 + 400000 + 200000), r.grossPay());   // 9.475.000
        assertEquals(bd(9475000 - 50000), r.netPay());
        assertEquals(r.grossPay(), r.regularPay().add(r.overtimePay()).add(r.holidayWorkPay()).add(r.leavePay()).add(r.holidayPay()).add(r.allowanceTotal()));
    }
    @Test void invalidInputsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Params(new BigDecimal("0.9"), BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> new Params(BigDecimal.ONE, null));
        assertThrows(IllegalArgumentException.class, () -> PayrollCalculator.calculate(new BigDecimal("-1"), List.of(), P, null, null));
        assertThrows(IllegalArgumentException.class, () -> PayrollCalculator.calculate(RATE, List.of(), P, new BigDecimal("-5"), null));
    }
    @Test void zeroRateAndEmptyMonthGiveZero() {
        assertEquals(bd(0), PayrollCalculator.calculate(BigDecimal.ZERO, List.of(day("ON_TIME", 480)), P, null, null).netPay());
        assertEquals(bd(0), calc().netPay());
    }
}
