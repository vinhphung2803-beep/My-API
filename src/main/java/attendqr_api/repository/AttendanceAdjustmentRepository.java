package attendqr_api.repository;
import attendqr_api.entity.AttendanceAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.Optional;
public interface AttendanceAdjustmentRepository extends JpaRepository<AttendanceAdjustment, Integer> {
    Optional<AttendanceAdjustment> findFirstByEmployeeIdAndWorkDateOrderByAdjustedAtDesc(Integer employeeId, LocalDate workDate);
}
