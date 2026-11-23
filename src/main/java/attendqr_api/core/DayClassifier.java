package attendqr_api.core;

import attendqr_api.core.PayrollCalculator.LeaveKind;
import java.util.Set;

/**
 * Trạng thái HIỂN THỊ của một ngày công: giữ nguyên trạng thái chấm công, trừ ngày KHÔNG có chấm công nào
 * (SCHEDULED/PENDING/ABSENT) mà rơi vào ngày lễ có lương => HOLIDAY, hoặc có đơn nghỉ đã duyệt => ON_LEAVE.
 * Cùng quy tắc ưu tiên với PayrollCalculator (lễ có lương ưu tiên hơn nghỉ phép; có chấm công thì giữ nguyên).
 */
public final class DayClassifier {
    private static final Set<String> NO_PUNCH = Set.of("SCHEDULED", "PENDING", "ABSENT");
    private DayClassifier() { }

    public static String displayStatus(String rawStatus, boolean holiday, boolean holidayPaid, LeaveKind leave) {
        if (rawStatus == null || !NO_PUNCH.contains(rawStatus)) return rawStatus;
        if (holiday && holidayPaid) return "HOLIDAY";
        if (leave != null && leave != LeaveKind.NONE) return "ON_LEAVE";
        return rawStatus;
    }

    /** Có tính là "đã có mặt" (đã chấm vào) khi thống kê. */
    public static boolean isPresent(String displayStatus) {
        return Set.of("ON_TIME", "LATE", "EARLY_LEAVE", "LATE_AND_EARLY", "IN_PROGRESS").contains(displayStatus);
    }
}
