package attendqr_api.repository;
import attendqr_api.entity.EmployeeShift;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
public interface EmployeeShiftRepository extends JpaRepository<EmployeeShift, Integer> {
    @Query("select es from EmployeeShift es where es.employeeId=:employeeId and es.effectiveFrom<=:date and (es.effectiveTo is null or es.effectiveTo>=:date) order by es.effectiveFrom desc")
    List<EmployeeShift> findAssignmentsForDate(@Param("employeeId") Integer employeeId, @Param("date") LocalDate date);
    List<EmployeeShift> findByEmployeeIdOrderByEffectiveFromDesc(Integer employeeId);
}
