package attendqr_api.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "leave_types")
public class LeaveType {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, unique = true, length = 30)
    private String code;
    @Column(nullable = false, length = 100)
    private String name;
    @Column(nullable = false)
    private Boolean paid;
    @Column(name = "annual_quota_days", precision = 5, scale = 1)
    private BigDecimal annualQuotaDays;
    @Column(nullable = false)
    private Boolean active = true;

    public Integer getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String v) { code = v; }
    public String getName() { return name; }
    public void setName(String v) { name = v; }
    public Boolean getPaid() { return paid; }
    public void setPaid(Boolean v) { paid = v; }
    public BigDecimal getAnnualQuotaDays() { return annualQuotaDays; }
    public void setAnnualQuotaDays(BigDecimal v) { annualQuotaDays = v; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean v) { active = v; }
}
