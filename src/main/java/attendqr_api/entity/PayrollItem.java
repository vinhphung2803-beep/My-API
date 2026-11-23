package attendqr_api.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "payroll_items")
public class PayrollItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "run_id", nullable = false)
    private Integer runId;
    @Column(name = "employee_id", nullable = false)
    private Integer employeeId;
    @Column(name = "employee_code", nullable = false, length = 50)
    private String employeeCode;
    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;
    @Column(name = "department", length = 100)
    private String department;
    @Column(name = "hourly_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal hourlyRate;
    @Column(name = "scheduled_days", nullable = false)
    private Integer scheduledDays;
    @Column(name = "worked_days", nullable = false)
    private Integer workedDays;
    @Column(name = "absent_days", nullable = false)
    private Integer absentDays;
    @Column(name = "incomplete_days", nullable = false)
    private Integer incompleteDays;
    @Column(name = "shift_problem_days", nullable = false)
    private Integer shiftProblemDays;
    @Column(name = "pending_days", nullable = false)
    private Integer pendingDays;
    @Column(name = "late_days", nullable = false)
    private Integer lateDays;
    @Column(name = "paid_leave_days", nullable = false)
    private Integer paidLeaveDays;
    @Column(name = "unpaid_leave_days", nullable = false)
    private Integer unpaidLeaveDays;
    @Column(name = "paid_holiday_days", nullable = false)
    private Integer paidHolidayDays;
    @Column(name = "regular_minutes", nullable = false)
    private Long regularMinutes;
    @Column(name = "overtime_minutes", nullable = false)
    private Long overtimeMinutes;
    @Column(name = "holiday_work_minutes", nullable = false)
    private Long holidayWorkMinutes;
    @Column(name = "paid_leave_minutes", nullable = false)
    private Long paidLeaveMinutes;
    @Column(name = "paid_holiday_minutes", nullable = false)
    private Long paidHolidayMinutes;
    @Column(name = "regular_pay", nullable = false, precision = 14, scale = 2)
    private BigDecimal regularPay;
    @Column(name = "overtime_pay", nullable = false, precision = 14, scale = 2)
    private BigDecimal overtimePay;
    @Column(name = "holiday_work_pay", nullable = false, precision = 14, scale = 2)
    private BigDecimal holidayWorkPay;
    @Column(name = "leave_pay", nullable = false, precision = 14, scale = 2)
    private BigDecimal leavePay;
    @Column(name = "holiday_pay", nullable = false, precision = 14, scale = 2)
    private BigDecimal holidayPay;
    @Column(name = "allowance_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal allowanceTotal;
    @Column(name = "deduction_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal deductionTotal;
    @Column(name = "gross_pay", nullable = false, precision = 14, scale = 2)
    private BigDecimal grossPay;
    @Column(name = "net_pay", nullable = false, precision = 14, scale = 2)
    private BigDecimal netPay;
    @Column(name = "warnings", length = 500)
    private String warnings;

    public Integer getId() { return id; }
    public Integer getRunId() { return runId; }
    public void setRunId(Integer v) { runId = v; }
    public Integer getEmployeeId() { return employeeId; }
    public void setEmployeeId(Integer v) { employeeId = v; }
    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String v) { employeeCode = v; }
    public String getFullName() { return fullName; }
    public void setFullName(String v) { fullName = v; }
    public String getDepartment() { return department; }
    public void setDepartment(String v) { department = v; }
    public BigDecimal getHourlyRate() { return hourlyRate; }
    public void setHourlyRate(BigDecimal v) { hourlyRate = v; }
    public Integer getScheduledDays() { return scheduledDays; }
    public void setScheduledDays(Integer v) { scheduledDays = v; }
    public Integer getWorkedDays() { return workedDays; }
    public void setWorkedDays(Integer v) { workedDays = v; }
    public Integer getAbsentDays() { return absentDays; }
    public void setAbsentDays(Integer v) { absentDays = v; }
    public Integer getIncompleteDays() { return incompleteDays; }
    public void setIncompleteDays(Integer v) { incompleteDays = v; }
    public Integer getShiftProblemDays() { return shiftProblemDays; }
    public void setShiftProblemDays(Integer v) { shiftProblemDays = v; }
    public Integer getPendingDays() { return pendingDays; }
    public void setPendingDays(Integer v) { pendingDays = v; }
    public Integer getLateDays() { return lateDays; }
    public void setLateDays(Integer v) { lateDays = v; }
    public Integer getPaidLeaveDays() { return paidLeaveDays; }
    public void setPaidLeaveDays(Integer v) { paidLeaveDays = v; }
    public Integer getUnpaidLeaveDays() { return unpaidLeaveDays; }
    public void setUnpaidLeaveDays(Integer v) { unpaidLeaveDays = v; }
    public Integer getPaidHolidayDays() { return paidHolidayDays; }
    public void setPaidHolidayDays(Integer v) { paidHolidayDays = v; }
    public Long getRegularMinutes() { return regularMinutes; }
    public void setRegularMinutes(Long v) { regularMinutes = v; }
    public Long getOvertimeMinutes() { return overtimeMinutes; }
    public void setOvertimeMinutes(Long v) { overtimeMinutes = v; }
    public Long getHolidayWorkMinutes() { return holidayWorkMinutes; }
    public void setHolidayWorkMinutes(Long v) { holidayWorkMinutes = v; }
    public Long getPaidLeaveMinutes() { return paidLeaveMinutes; }
    public void setPaidLeaveMinutes(Long v) { paidLeaveMinutes = v; }
    public Long getPaidHolidayMinutes() { return paidHolidayMinutes; }
    public void setPaidHolidayMinutes(Long v) { paidHolidayMinutes = v; }
    public BigDecimal getRegularPay() { return regularPay; }
    public void setRegularPay(BigDecimal v) { regularPay = v; }
    public BigDecimal getOvertimePay() { return overtimePay; }
    public void setOvertimePay(BigDecimal v) { overtimePay = v; }
    public BigDecimal getHolidayWorkPay() { return holidayWorkPay; }
    public void setHolidayWorkPay(BigDecimal v) { holidayWorkPay = v; }
    public BigDecimal getLeavePay() { return leavePay; }
    public void setLeavePay(BigDecimal v) { leavePay = v; }
    public BigDecimal getHolidayPay() { return holidayPay; }
    public void setHolidayPay(BigDecimal v) { holidayPay = v; }
    public BigDecimal getAllowanceTotal() { return allowanceTotal; }
    public void setAllowanceTotal(BigDecimal v) { allowanceTotal = v; }
    public BigDecimal getDeductionTotal() { return deductionTotal; }
    public void setDeductionTotal(BigDecimal v) { deductionTotal = v; }
    public BigDecimal getGrossPay() { return grossPay; }
    public void setGrossPay(BigDecimal v) { grossPay = v; }
    public BigDecimal getNetPay() { return netPay; }
    public void setNetPay(BigDecimal v) { netPay = v; }
    public String getWarnings() { return warnings; }
    public void setWarnings(String v) { warnings = v; }
}
