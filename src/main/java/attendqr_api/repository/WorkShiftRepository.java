package attendqr_api.repository;
import attendqr_api.entity.WorkShift;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface WorkShiftRepository extends JpaRepository<WorkShift, Integer> {
    Optional<WorkShift> findByShiftCodeIgnoreCase(String shiftCode);
    boolean existsByShiftCodeIgnoreCase(String shiftCode);
}
