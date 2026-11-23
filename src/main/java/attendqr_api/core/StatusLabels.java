package attendqr_api.core;

import java.util.Map;

/** Nhãn tiếng Việt cho trạng thái ngày công / đơn nghỉ / bảng lương, dùng trong báo cáo. */
public final class StatusLabels {
    private static final Map<String, String> DAY = Map.ofEntries(
            Map.entry("ON_TIME", "Đúng giờ"), Map.entry("LATE", "Đi muộn"), Map.entry("EARLY_LEAVE", "Về sớm"), Map.entry("LATE_AND_EARLY", "Muộn và về sớm"),
            Map.entry("ABSENT", "Vắng"), Map.entry("INCOMPLETE", "Thiếu giờ vào/ra"), Map.entry("ON_LEAVE", "Nghỉ phép"), Map.entry("HOLIDAY", "Ngày lễ"),
            Map.entry("PENDING", "Chưa tới giờ"), Map.entry("SCHEDULED", "Chưa tới ngày"), Map.entry("IN_PROGRESS", "Đang làm"),
            Map.entry("NO_SHIFT", "Không có ca"), Map.entry("SHIFT_CONFLICT", "Lỗi: trùng ca"), Map.entry("SHIFT_NOT_FOUND", "Lỗi: không thấy ca"));
    private static final Map<String, String> LEAVE = Map.of("PENDING", "Chờ duyệt", "APPROVED", "Đã duyệt", "REJECTED", "Từ chối", "CANCELLED", "Đã hủy");
    private static final Map<String, String> PAYROLL = Map.of("DRAFT", "BẢN NHÁP", "FINALIZED", "ĐÃ CHỐT");
    private StatusLabels() { }

    public static String day(String s) { return DAY.getOrDefault(s, s == null ? "" : s); }
    public static String leave(String s) { return LEAVE.getOrDefault(s, s == null ? "" : s); }
    public static String payroll(String s) { return PAYROLL.getOrDefault(s, s == null ? "" : s); }
}
