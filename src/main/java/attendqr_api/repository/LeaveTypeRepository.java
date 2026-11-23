package attendqr_api.repository;

import attendqr_api.entity.LeaveType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LeaveTypeRepository extends JpaRepository<LeaveType, Integer> {
    Optional<LeaveType> findByCodeIgnoreCase(String code);
    List<LeaveType> findByActiveTrueOrderByName();
}
