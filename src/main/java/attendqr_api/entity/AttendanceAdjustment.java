package attendqr_api.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "attendance_adjustments", indexes = @Index(name = "idx_adjustment_employee_date", columnList = "employee_id,work_date,adjusted_at"))
public class AttendanceAdjustment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;
    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;
    @Column(name = "adjusted_check_in")
    private OffsetDateTime adjustedCheckIn;
    @Column(name = "adjusted_check_out")
    private OffsetDateTime adjustedCheckOut;
    @Column(nullable = false, length = 500)
    private String reason;
    @Column(name = "adjusted_by", nullable = false, length = 100)
    private String adjustedBy;
    @Column(name = "adjusted_at", nullable = false)
    private OffsetDateTime adjustedAt;

    public Integer getId() { return id; }
    public Integer getEmployeeId() { return employeeId; }
    public void setEmployeeId(Integer v) { employeeId = v; }
    public LocalDate getWorkDate() { return workDate; }
    public void setWorkDate(LocalDate v) { workDate = v; }
    public OffsetDateTime getAdjustedCheckIn() { return adjustedCheckIn; }
    public void setAdjustedCheckIn(OffsetDateTime v) { adjustedCheckIn = v; }
    public OffsetDateTime getAdjustedCheckOut() { return adjustedCheckOut; }
    public void setAdjustedCheckOut(OffsetDateTime v) { adjustedCheckOut = v; }
    public String getReason() { return reason; }
    public void setReason(String v) { reason = v; }
    public String getAdjustedBy() { return adjustedBy; }
    public void setAdjustedBy(String v) { adjustedBy = v; }
    public OffsetDateTime getAdjustedAt() { return adjustedAt; }
    public void setAdjustedAt(OffsetDateTime v) { adjustedAt = v; }
}
