package attendqr_api.repository;

import attendqr_api.entity.LeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Integer> {
    List<LeaveRequest> findByEmployeeIdOrderByStartDateDesc(Integer employeeId);
    List<LeaveRequest> findByStatusOrderByRequestedAtAsc(String status);
    List<LeaveRequest> findByEmployeeIdAndStartDateBetween(Integer employeeId, LocalDate from, LocalDate to);
    /** Các đơn giao với khoảng [from,to] (mọi nhân viên) theo trạng thái. */
    List<LeaveRequest> findByStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual(Collection<String> statuses, LocalDate from, LocalDate to);
    List<LeaveRequest> findByEmployeeIdAndStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual(
            Integer employeeId, Collection<String> statuses, LocalDate from, LocalDate to);
    long countByStatus(String status);
}
