package attendqr_api.core;

import java.time.LocalDate;

/** Một dòng phân ca (employee_shifts): ca shiftId có hiệu lực từ from đến to (to == null: không giới hạn). */
public record Assignment(int shiftId, LocalDate from, LocalDate to) {
    public boolean covers(LocalDate d) { return !d.isBefore(from) && (to == null || !d.isAfter(to)); }
}
