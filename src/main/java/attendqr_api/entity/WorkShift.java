package attendqr_api.entity;

import jakarta.persistence.*;
import java.time.LocalTime;

@Entity
@Table(name = "work_shifts")
public class WorkShift {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "shift_code", nullable = false, unique = true, length = 30)
    private String shiftCode;
    @Column(name = "shift_name", nullable = false, length = 100)
    private String shiftName;
    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;
    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;
    @Column(name = "break_minutes", nullable = false)
    private Integer breakMinutes = 0;
    @Column(name = "late_grace_minutes", nullable = false)
    private Integer lateGraceMinutes = 0;
    @Column(name = "early_leave_grace_minutes", nullable = false)
    private Integer earlyLeaveGraceMinutes = 0;
    @Column(nullable = false)
    private Boolean active = true;

    public Integer getId() { return id; }
    public String getShiftCode() { return shiftCode; }
    public void setShiftCode(String v) { shiftCode = v; }
    public String getShiftName() { return shiftName; }
    public void setShiftName(String v) { shiftName = v; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime v) { startTime = v; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime v) { endTime = v; }
    public Integer getBreakMinutes() { return breakMinutes; }
    public void setBreakMinutes(Integer v) { breakMinutes = v; }
    public Integer getLateGraceMinutes() { return lateGraceMinutes; }
    public void setLateGraceMinutes(Integer v) { lateGraceMinutes = v; }
    public Integer getEarlyLeaveGraceMinutes() { return earlyLeaveGraceMinutes; }
    public void setEarlyLeaveGraceMinutes(Integer v) { earlyLeaveGraceMinutes = v; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean v) { active = v; }
}
