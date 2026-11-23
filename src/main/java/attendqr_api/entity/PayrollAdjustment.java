package attendqr_api.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "payroll_adjustments")
public class PayrollAdjustment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "run_id", nullable = false)
    private Integer runId;
    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;
    @Column(name = "kind", nullable = false, length = 20)
    private String kind;
    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;
    @Column(name = "note", nullable = false, length = 300)
    private String note;
    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    public static final String ALLOWANCE = "ALLOWANCE", DEDUCTION = "DEDUCTION";

    public Integer getId() { return id; }
    public Integer getRunId() { return runId; }
    public void setRunId(Integer v) { runId = v; }
    public Integer getEmployeeId() { return employeeId; }
    public void setEmployeeId(Integer v) { employeeId = v; }
    public String getKind() { return kind; }
    public void setKind(String v) { kind = v; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal v) { amount = v; }
    public String getNote() { return note; }
    public void setNote(String v) { note = v; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String v) { createdBy = v; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime v) { createdAt = v; }
}
