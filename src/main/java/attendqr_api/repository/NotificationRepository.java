package attendqr_api.repository;

import attendqr_api.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Integer> {
    List<Notification> findTop100ByRecipientAccountIdOrderByCreatedAtDesc(Integer accountId);
    List<Notification> findTop100ByRecipientAccountIdAndReadAtIsNullOrderByCreatedAtDesc(Integer accountId);
    List<Notification> findByRecipientAccountIdAndReadAtIsNull(Integer accountId);
    long countByRecipientAccountIdAndReadAtIsNull(Integer accountId);
}
