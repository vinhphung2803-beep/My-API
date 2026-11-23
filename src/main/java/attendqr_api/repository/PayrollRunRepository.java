package attendqr_api.repository;

import attendqr_api.entity.PayrollRun;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PayrollRunRepository extends JpaRepository<PayrollRun, Integer> {
    Optional<PayrollRun> findByPeriodAndStatus(String period, String status);
    List<PayrollRun> findAllByOrderByPeriodDescIdDesc();
}
