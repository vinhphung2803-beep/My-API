package attendqr_api.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "attendance_records")
public class AttendanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;

    @Column(name = "attendance_type", nullable = false)
    private String attendanceType;

    @Column(name = "check_time", nullable = false)
    private OffsetDateTime checkTime;

    @Column(name = "source", nullable = false)
    private String source;

    @Column(name = "similarity")
    private Double similarity;

    @Column(name = "liveness_status")
    private String livenessStatus;

    @Column(name = "model_version")
    private String modelVersion;

    public AttendanceRecord() {
    }

    public Integer getId() { return id; }
    public Integer getEmployeeId() { return employeeId; }
    public void setEmployeeId(Integer employeeId) { this.employeeId = employeeId; }
    public String getAttendanceType() { return attendanceType; }
    public void setAttendanceType(String attendanceType) { this.attendanceType = attendanceType; }
    public OffsetDateTime getCheckTime() { return checkTime; }
    public void setCheckTime(OffsetDateTime checkTime) { this.checkTime = checkTime; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Double getSimilarity() { return similarity; }
    public void setSimilarity(Double similarity) { this.similarity = similarity; }
    public String getLivenessStatus() { return livenessStatus; }
    public void setLivenessStatus(String livenessStatus) { this.livenessStatus = livenessStatus; }
    public String getModelVersion() { return modelVersion; }
    public void setModelVersion(String modelVersion) { this.modelVersion = modelVersion; }
}
