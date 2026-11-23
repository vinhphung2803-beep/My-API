package attendqr_api.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Tính lương theo giờ từ dữ liệu chấm công đã có (trạng thái ngày công của AttendanceSummaryController), nghỉ phép và ngày lễ.
 *
 * QUY TẮC (giả định nghiệp vụ, đã ghi trong tài liệu; chưa có chính sách lương thật để đối chiếu):
 *  - Lương giờ = hourly_rate. Mỗi khoản được làm tròn HALF_UP về đồng, tổng cộng từ các khoản đã làm tròn (phiếu lương cộng khớp từng dòng).
 *  - Ngày làm bình thường: phần trong ca (tối đa số phút ca) tính lương thường; phần vượt ca tính tăng ca × hệ số tăng ca.
 *  - Ngày nghỉ phép đã duyệt và không có chấm công: nghỉ có lương => trả đủ số phút ca; không lương => 0.
 *    Nếu vẫn có chấm công trong ngày nghỉ => tính như ngày đi làm và cảnh báo.
 *  - Ngày lễ có lương: đi làm => toàn bộ số phút làm × hệ số ngày lễ; không đi làm (có ca, không chấm công) => trả đủ số phút ca. Lễ không lương = ngày thường.
 *  - Không tự trừ tiền đi muộn/về sớm (chưa có chính sách phạt): chỉ đếm số ngày. Muộn = trả theo số phút thực làm.
 *  - Ngày chưa xác định (SCHEDULED/PENDING/IN_PROGRESS) KHÔNG tính tiền và được đếm là pendingDays. INCOMPLETE (thiếu giờ ra/vào) chưa tính tiền cho tới khi HR điều chỉnh.
 *  - Phụ cấp/khấu trừ nhập tay cộng/trừ vào cuối. Thực nhận không âm: nếu khấu trừ vượt tổng thu nhập thì đặt 0 và cảnh báo.
 */
public final class PayrollCalculator {
    private PayrollCalculator() { }

    public enum LeaveKind { NONE, PAID, UNPAID }

    /** Một ngày của một nhân viên. status là trạng thái do logic chấm công hiện có trả về. */
    public record DayInput(LocalDate date, String status, long scheduledMinutes, long workedMinutes,
                           boolean holiday, boolean holidayPaid, LeaveKind leave) { }

    public record Params(BigDecimal overtimeMultiplier, BigDecimal holidayMultiplier) {
        public Params {
            if (overtimeMultiplier == null || overtimeMultiplier.compareTo(BigDecimal.ONE) < 0) throw new IllegalArgumentException("Hệ số tăng ca phải >= 1.");
            if (holidayMultiplier == null || holidayMultiplier.compareTo(BigDecimal.ONE) < 0) throw new IllegalArgumentException("Hệ số ngày lễ phải >= 1.");
        }
    }

    public record Result(int scheduledDays, int workedDays, int absentDays, int incompleteDays, int shiftProblemDays, int pendingDays, int lateDays,
                         int paidLeaveDays, int unpaidLeaveDays, int paidHolidayDays,
                         long regularMinutes, long overtimeMinutes, long holidayWorkMinutes, long paidLeaveMinutes, long paidHolidayMinutes,
                         BigDecimal regularPay, BigDecimal overtimePay, BigDecimal holidayWorkPay, BigDecimal leavePay, BigDecimal holidayPay,
                         BigDecimal allowanceTotal, BigDecimal deductionTotal, BigDecimal grossPay, BigDecimal netPay, List<String> warnings) { }

    static final Set<String> NO_SHIFT = Set.of("NO_SHIFT", "SHIFT_CONFLICT", "SHIFT_NOT_FOUND");
    static final Set<String> PENDING = Set.of("SCHEDULED", "PENDING", "IN_PROGRESS");
    static final Set<String> WORKED = Set.of("ON_TIME", "LATE", "EARLY_LEAVE", "LATE_AND_EARLY");
    static final Set<String> NO_PUNCH = Set.of("SCHEDULED", "PENDING", "ABSENT");   // chưa/không có chấm công nào
    private static final long SUSPICIOUS_OVERTIME_MIN = 240;

    public static Result calculate(BigDecimal hourlyRate, List<DayInput> days, Params p, BigDecimal allowances, BigDecimal deductions) {
        if (hourlyRate == null || hourlyRate.signum() < 0) throw new IllegalArgumentException("Lương giờ không hợp lệ.");
        BigDecimal allow = allowances == null ? BigDecimal.ZERO : allowances, deduct = deductions == null ? BigDecimal.ZERO : deductions;
        if (allow.signum() < 0 || deduct.signum() < 0) throw new IllegalArgumentException("Phụ cấp/khấu trừ không được âm.");

        int scheduled = 0, worked = 0, absent = 0, incomplete = 0, pending = 0, late = 0, paidLeave = 0, unpaidLeave = 0, paidHoliday = 0, shiftProblems = 0, suspicious = 0, leaveConflicts = 0;
        long regular = 0, overtime = 0, holidayWork = 0, leaveMin = 0, holidayMin = 0;

        for (DayInput d : days) {
            String st = d.status();
            if (NO_SHIFT.contains(st)) { if (!"NO_SHIFT".equals(st)) shiftProblems++; continue; }
            scheduled++;
            boolean noPunch = NO_PUNCH.contains(st);

            if (d.holiday() && d.holidayPaid()) {                       // lễ có lương: ưu tiên hơn nghỉ phép
                if (WORKED.contains(st)) { worked++; holidayWork += d.workedMinutes(); if (late(st)) late++; continue; }
                if (noPunch) { paidHoliday++; holidayMin += d.scheduledMinutes(); continue; }
            } else if (d.leave() != LeaveKind.NONE) {
                if (noPunch) {
                    if (d.leave() == LeaveKind.PAID) { paidLeave++; leaveMin += d.scheduledMinutes(); } else unpaidLeave++;
                    continue;
                }
                leaveConflicts++;                                       // có chấm công trong ngày nghỉ: tính như ngày đi làm
            }

            if (WORKED.contains(st)) {
                worked++; if (late(st)) late++;
                long inShift = Math.min(d.workedMinutes(), d.scheduledMinutes());
                long over = Math.max(0, d.workedMinutes() - d.scheduledMinutes());
                regular += inShift; overtime += over;
                if (over > SUSPICIOUS_OVERTIME_MIN) suspicious++;
            } else if ("ABSENT".equals(st)) absent++;
            else if ("INCOMPLETE".equals(st)) incomplete++;
            else if (PENDING.contains(st)) pending++;
        }

        BigDecimal regularPay = pay(hourlyRate, regular, BigDecimal.ONE), overtimePay = pay(hourlyRate, overtime, p.overtimeMultiplier()),
                holidayWorkPay = pay(hourlyRate, holidayWork, p.holidayMultiplier()), leavePay = pay(hourlyRate, leaveMin, BigDecimal.ONE),
                holidayPay = pay(hourlyRate, holidayMin, BigDecimal.ONE);
        BigDecimal allowTotal = allow.setScale(0, RoundingMode.HALF_UP), deductTotal = deduct.setScale(0, RoundingMode.HALF_UP);
        BigDecimal gross = regularPay.add(overtimePay).add(holidayWorkPay).add(leavePay).add(holidayPay).add(allowTotal);
        BigDecimal net = gross.subtract(deductTotal);

        List<String> warnings = new ArrayList<>();
        if (net.signum() < 0) { warnings.add("Khấu trừ vượt tổng thu nhập " + net.negate().toPlainString() + " đ: thực nhận đặt về 0."); net = BigDecimal.ZERO; }
        if (incomplete > 0) warnings.add(incomplete + " ngày thiếu giờ vào/ra chưa được tính lương, cần HR điều chỉnh.");
        if (pending > 0) warnings.add(pending + " ngày chưa kết thúc/chưa xác định, chưa tính lương.");
        if (shiftProblems > 0) warnings.add(shiftProblems + " ngày lỗi phân ca (trùng/không tìm thấy ca) chưa tính lương.");
        if (suspicious > 0) warnings.add(suspicious + " ngày làm vượt ca trên 4 giờ, kiểm tra có quên chấm công ra không.");
        if (leaveConflicts > 0) warnings.add(leaveConflicts + " ngày có đơn nghỉ nhưng vẫn có chấm công, đã tính như ngày đi làm.");
        return new Result(scheduled, worked, absent, incomplete, shiftProblems, pending, late, paidLeave, unpaidLeave, paidHoliday,
                regular, overtime, holidayWork, leaveMin, holidayMin, regularPay, overtimePay, holidayWorkPay, leavePay, holidayPay,
                allowTotal, deductTotal, gross, net, warnings);
    }

    private static boolean late(String st) { return "LATE".equals(st) || "LATE_AND_EARLY".equals(st); }

    /** rate × phút / 60 × hệ số, làm tròn HALF_UP về đồng (một lần ở cuối để không cộng dồn sai số). */
    static BigDecimal pay(BigDecimal rate, long minutes, BigDecimal multiplier) {
        if (minutes <= 0) return BigDecimal.ZERO;
        return rate.multiply(BigDecimal.valueOf(minutes)).multiply(multiplier).divide(BigDecimal.valueOf(60), 0, RoundingMode.HALF_UP);
    }
}
