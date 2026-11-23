package attendqr_api.core;

import java.time.LocalDate;
import java.util.*;

/** Suy ra ca làm theo ngày từ các dòng phân ca. Cùng quy ước với chấm công hiện có: 2 phân ca trùng ngày = xung đột. */
public final class ScheduleResolver {
    public static final int CONFLICT = -1;
    private ScheduleResolver() { }

    /** Map ngày -> shiftId (hoặc CONFLICT). Ngày không có ca thì không có trong map. */
    public static Map<LocalDate, Integer> shiftByDate(Collection<Assignment> assignments, LocalDate from, LocalDate to) {
        Map<LocalDate, Integer> out = new TreeMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            Integer found = null;
            boolean conflict = false;
            for (Assignment a : assignments) {
                if (!a.covers(d)) continue;
                if (found != null) conflict = true;
                found = a.shiftId();
            }
            if (found != null) out.put(d, conflict ? CONFLICT : found);
        }
        return out;
    }

    /** Các ngày có đúng 1 ca (không tính xung đột). */
    public static Set<LocalDate> scheduledDates(Collection<Assignment> assignments, LocalDate from, LocalDate to) {
        Set<LocalDate> s = new TreeSet<>();
        shiftByDate(assignments, from, to).forEach((d, id) -> { if (id != CONFLICT) s.add(d); });
        return s;
    }
}
