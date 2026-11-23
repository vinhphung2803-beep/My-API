package attendqr_api.repository;

import attendqr_api.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Integer> {
    Optional<UserAccount> findByUsernameIgnoreCase(String username);
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByUsernameIgnoreCaseAndIdNot(String username, Integer id);
    Optional<UserAccount> findByEmployeeId(Integer employeeId);
    List<UserAccount> findByRoleInAndActiveTrue(Collection<String> roles);
    long countByRoleAndActiveTrue(String role);
}
