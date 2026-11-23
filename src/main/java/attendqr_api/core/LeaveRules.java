package attendqr_api.core;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/** Quy tắc nghỉ phép thuần (không phụ thuộc DB/Spring) để kiểm thử độc lập. */
public final class LeaveRules {
    public static final int MAX_RANGE_DAYS = 120;
    private LeaveRules() { }

    /** Số ngày nghỉ = số ngày trong [start,end] mà nhân viên CÓ CA và KHÔNG phải ngày lễ. Ngày không có ca không tính vào phép. */
    public static BigDecimal countLeaveDays(LocalDate start, LocalDate end, Set<LocalDate> scheduled, Set<LocalDate> holidays) {
        validateRange(start, end);
        int n = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) if (scheduled.contains(d) && !holidays.contains(d)) n++;
        return BigDecimal.valueOf(n);
    }

    public static void validateRange(LocalDate start, LocalDate end) {
        if (start == null || end == null) throw new IllegalArgumentException("Phải nhập ngày bắt đầu và ngày kết thúc.");
        if (end.isBefore(start)) throw new IllegalArgumentException("Ngày kết thúc phải từ ngày bắt đầu trở đi.");
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_RANGE_DAYS) throw new IllegalArgumentException("Một đơn nghỉ tối đa " + MAX_RANGE_DAYS + " ngày.");
    }

    public static boolean overlaps(LocalDate s1, LocalDate e1, LocalDate s2, LocalDate e2) {
        return !s1.isAfter(e2) && !s2.isAfter(e1);
    }

    /** quota == null: không giới hạn. Trả true nếu used + requested vẫn trong hạn mức. */
    public static boolean withinQuota(BigDecimal quota, BigDecimal used, BigDecimal requested) {
        return quota == null || used.add(requested).compareTo(quota) <= 0;
    }

    /** Hạn mức còn lại; null nếu không giới hạn. Không âm. */
    public static BigDecimal remaining(BigDecimal quota, BigDecimal used) {
        return quota == null ? null : quota.subtract(used).max(BigDecimal.ZERO);
    }
}
