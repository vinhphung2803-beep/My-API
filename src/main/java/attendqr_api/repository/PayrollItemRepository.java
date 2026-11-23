package attendqr_api.repository;

import attendqr_api.entity.PayrollItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PayrollItemRepository extends JpaRepository<PayrollItem, Integer> {
    List<PayrollItem> findByRunIdOrderByEmployeeCode(Integer runId);
    List<PayrollItem> findByRunIdAndEmployeeId(Integer runId, Integer employeeId);
    List<PayrollItem> findByEmployeeId(Integer employeeId);
}
