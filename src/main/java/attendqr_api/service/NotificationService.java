package attendqr_api.service;

import attendqr_api.core.Role;
import attendqr_api.entity.Notification;
import attendqr_api.entity.UserAccount;
import attendqr_api.repository.NotificationRepository;
import attendqr_api.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Tạo thông báo trong ứng dụng (mỗi người nhận một dòng). MỌI phương thức công khai đều KHÔNG ném lỗi:
 * thông báo hỏng không bao giờ được làm hỏng nghiệp vụ chính (vd chấm công).
 */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final NotificationRepository repo;
    private final UserAccountRepository accounts;

    public NotificationService(NotificationRepository repo, UserAccountRepository accounts) { this.repo = repo; this.accounts = accounts; }

    public void toEmployee(Integer employeeId, String type, String title, String body, String refType, Integer refId) {
        try {
            if (employeeId == null) return;
            accounts.findByEmployeeId(employeeId).filter(a -> Boolean.TRUE.equals(a.getActive()))
                    .ifPresent(a -> save(a.getId(), type, title, body, refType, refId));
        } catch (RuntimeException e) { log.warn("Không tạo được thông báo ({}): {}", type, e.toString()); }
    }

    /** Gửi tới mọi HR/ADMIN đang hoạt động, trừ tài khoản excludeAccountId (người vừa thực hiện thao tác). */
    public void toManagers(Integer excludeAccountId, String type, String title, String body, String refType, Integer refId) {
        try {
            for (UserAccount a : accounts.findByRoleInAndActiveTrue(List.of(Role.HR.name(), Role.ADMIN.name())))
                if (!a.getId().equals(excludeAccountId)) save(a.getId(), type, title, body, refType, refId);
        } catch (RuntimeException e) { log.warn("Không tạo được thông báo quản lý ({}): {}", type, e.toString()); }
    }

    // ---- sự kiện nghiệp vụ -------------------------------------------------------------------
    public void attendanceRecorded(Integer employeeId, String attendanceType, OffsetDateTime time) {
        String what = "CHECK_IN".equals(attendanceType) ? "vào ca" : "ra ca";
        toEmployee(employeeId, "ATTENDANCE_RECORDED", "Đã ghi nhận chấm công " + what,
                "Hệ thống ghi nhận bạn chấm công " + what + " lúc " + time.atZoneSameInstant(ZONE).format(HM) + ".", "ATTENDANCE", null);
    }

    public void scheduleChanged(Integer employeeId, String shiftName, LocalDate from, LocalDate to) {
        toEmployee(employeeId, "SCHEDULE_CHANGED", "Lịch làm việc có thay đổi",
                "Bạn được phân ca \"" + shiftName + "\" từ " + from.format(DMY) + (to == null ? " (không giới hạn)." : " đến " + to.format(DMY) + "."), "SCHEDULE", null);
    }

    // ---- tiện ích ---------------------------------------------------------------------------
    private void save(Integer accountId, String type, String title, String body, String refType, Integer refId) {
        Notification n = new Notification();
        n.setRecipientAccountId(accountId); n.setType(type);
        n.setTitle(trunc(title, 200)); n.setBody(trunc(body, 1000));
        n.setRefType(refType); n.setRefId(refId); n.setCreatedAt(OffsetDateTime.now(ZONE));
        repo.save(n);
    }
    private static String trunc(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }
}
