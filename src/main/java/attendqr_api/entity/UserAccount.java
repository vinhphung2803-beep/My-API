package attendqr_api.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "user_accounts")
public class UserAccount {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, length = 60)
    private String username;
    @Column(name = "password_hash", nullable = false, length = 200)
    private String passwordHash;
    @Column(nullable = false, length = 20)
    private String role;
    @Column(name = "employee_id")
    private Integer employeeId;
    @Column(nullable = false)
    private Boolean active = true;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "last_login_at")
    private OffsetDateTime lastLoginAt;

    public Integer getId() { return id; }
    public String getUsername() { return username; }
    public void setUsername(String v) { username = v; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String v) { passwordHash = v; }
    public String getRole() { return role; }
    public void setRole(String v) { role = v; }
    public Integer getEmployeeId() { return employeeId; }
    public void setEmployeeId(Integer v) { employeeId = v; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean v) { active = v; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime v) { createdAt = v; }
    public OffsetDateTime getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(OffsetDateTime v) { lastLoginAt = v; }
}
