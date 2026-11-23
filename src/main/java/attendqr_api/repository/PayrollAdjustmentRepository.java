package attendqr_api.repository;

import attendqr_api.entity.PayrollAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PayrollAdjustmentRepository extends JpaRepository<PayrollAdjustment, Integer> {
    List<PayrollAdjustment> findByRunIdOrderByCreatedAtAsc(Integer runId);
    List<PayrollAdjustment> findByRunIdAndEmployeeId(Integer runId, Integer employeeId);
}
