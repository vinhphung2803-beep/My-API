package attendqr_api.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "payroll_runs")
public class PayrollRun {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "period", nullable = false, length = 7)
    private String period;
    @Column(name = "status", nullable = false, length = 20)
    private String status;
    @Column(name = "overtime_multiplier", nullable = false, precision = 4, scale = 2)
    private BigDecimal overtimeMultiplier;
    @Column(name = "holiday_multiplier", nullable = false, precision = 4, scale = 2)
    private BigDecimal holidayMultiplier;
    @Column(name = "note", length = 300)
    private String note;
    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "finalized_by", length = 100)
    private String finalizedBy;
    @Column(name = "finalized_at")
    private OffsetDateTime finalizedAt;
    public static final String DRAFT = "DRAFT", FINALIZED = "FINALIZED";

    public Integer getId() { return id; }
    public String getPeriod() { return period; }
    public void setPeriod(String v) { period = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public BigDecimal getOvertimeMultiplier() { return overtimeMultiplier; }
    public void setOvertimeMultiplier(BigDecimal v) { overtimeMultiplier = v; }
    public BigDecimal getHolidayMultiplier() { return holidayMultiplier; }
    public void setHolidayMultiplier(BigDecimal v) { holidayMultiplier = v; }
    public String getNote() { return note; }
    public void setNote(String v) { note = v; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String v) { createdBy = v; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime v) { createdAt = v; }
    public String getFinalizedBy() { return finalizedBy; }
    public void setFinalizedBy(String v) { finalizedBy = v; }
    public OffsetDateTime getFinalizedAt() { return finalizedAt; }
    public void setFinalizedAt(OffsetDateTime v) { finalizedAt = v; }
}
