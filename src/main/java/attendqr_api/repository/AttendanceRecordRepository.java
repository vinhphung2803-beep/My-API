package attendqr_api.repository;

import attendqr_api.entity.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Integer> {
    Optional<AttendanceRecord> findFirstByEmployeeIdAndCheckTimeGreaterThanEqualOrderByCheckTimeDesc(Integer employeeId, OffsetDateTime from);
    Optional<AttendanceRecord> findFirstByEmployeeIdOrderByCheckTimeDesc(Integer employeeId);
    List<AttendanceRecord> findTop100ByOrderByCheckTimeDesc();
    List<AttendanceRecord> findByEmployeeIdAndCheckTimeBetweenOrderByCheckTimeAsc(Integer employeeId, OffsetDateTime from, OffsetDateTime to);
}
