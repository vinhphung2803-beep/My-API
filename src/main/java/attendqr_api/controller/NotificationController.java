package attendqr_api.controller;

import attendqr_api.entity.Notification;
import attendqr_api.repository.NotificationRepository;
import attendqr_api.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Thông báo của CHÍNH tài khoản đang đăng nhập; không có API xem thông báo của người khác. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final NotificationRepository repo;
    public NotificationController(NotificationRepository repo) { this.repo = repo; }

    @GetMapping
    public List<Notification> list(HttpServletRequest http, @RequestParam(defaultValue = "false") boolean unreadOnly) {
        Integer me = CurrentUser.get(http).accountId();
        return unreadOnly ? repo.findTop100ByRecipientAccountIdAndReadAtIsNullOrderByCreatedAtDesc(me) : repo.findTop100ByRecipientAccountIdOrderByCreatedAtDesc(me);
    }

    @GetMapping("/unread-count")
    public Map<String, Object> unread(HttpServletRequest http) {
        return Map.of("unread", repo.countByRecipientAccountIdAndReadAtIsNull(CurrentUser.get(http).accountId()));
    }

    @PostMapping("/{id}/read")
    public Notification read(HttpServletRequest http, @PathVariable Integer id) {
        Notification n = repo.findById(id).filter(x -> x.getRecipientAccountId().equals(CurrentUser.get(http).accountId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy thông báo."));
        if (n.getReadAt() == null) { n.setReadAt(OffsetDateTime.now(ZONE)); repo.save(n); }
        return n;
    }

    @PostMapping("/read-all")
    public Map<String, Object> readAll(HttpServletRequest http) {
        List<Notification> unread = repo.findByRecipientAccountIdAndReadAtIsNull(CurrentUser.get(http).accountId());
        OffsetDateTime now = OffsetDateTime.now(ZONE);
        unread.forEach(n -> n.setReadAt(now));
        repo.saveAll(unread);
        return Map.of("marked", unread.size());
    }
}
