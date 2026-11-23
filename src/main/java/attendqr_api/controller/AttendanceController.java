package attendqr_api.controller;

import attendqr_api.entity.AttendanceRecord;
import attendqr_api.entity.Employee;
import attendqr_api.repository.AttendanceRecordRepository;
import attendqr_api.repository.EmployeeRepository;
import attendqr_api.repository.EmployeeShiftRepository;
import attendqr_api.repository.WorkShiftRepository;
import attendqr_api.entity.EmployeeShift;
import attendqr_api.entity.WorkShift;
import attendqr_api.service.FaceServiceClient;
import attendqr_api.service.NotificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/attendance")
@CrossOrigin(origins = {
    "https://vinhphung2803-beep.github.io",
    "http://localhost:5500",
    "http://127.0.0.1:5500",
    "http://localhost:8080"
})
public class AttendanceController {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String ACTIVE_STATUS = "Đang làm việc";
    private static final Object LOCK = new Object(); // một instance backend: đủ để chống ghi trùng

    private final FaceServiceClient faceClient;
    private final EmployeeRepository employeeRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final EmployeeShiftRepository employeeShiftRepository;
    private final WorkShiftRepository workShiftRepository;
    private final boolean allowWithoutLiveness;
    private final long cooldownSeconds;
    private final NotificationService notifications;

    public AttendanceController(FaceServiceClient faceClient,
                                EmployeeRepository employeeRepository,
                                AttendanceRecordRepository attendanceRepository,
                                EmployeeShiftRepository employeeShiftRepository,
                                WorkShiftRepository workShiftRepository,
                                @Value("${attendance.allow-without-liveness:true}") boolean allowWithoutLiveness,
                                @Value("${attendance.cooldown-seconds:30}") long cooldownSeconds,
                                NotificationService notifications) {
        this.faceClient = faceClient;
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.employeeShiftRepository = employeeShiftRepository;
        this.workShiftRepository = workShiftRepository;
        this.allowWithoutLiveness = allowWithoutLiveness;
        this.cooldownSeconds = cooldownSeconds;
        this.notifications = notifications;
    }

    @GetMapping
    public List<AttendanceRecord> latest() {
        return attendanceRepository.findTop100ByOrderByCheckTimeDesc();
    }

    /** Kiosk gửi ảnh + loại chấm công (CHECK_IN/CHECK_OUT do người dùng chọn, không tự luân phiên). */
    @PostMapping(value = "/face", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> checkByFace(@RequestParam("file") MultipartFile file,
                                           @RequestParam("type") String type) {
        String attendanceType = type == null ? "" : type.trim().toUpperCase();
        if (!attendanceType.equals("CHECK_IN") && !attendanceType.equals("CHECK_OUT")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Loại chấm công phải là CHECK_IN hoặc CHECK_OUT.");
        }

        Map<String, Object> face = faceClient.recognize(file);
        String status = text(face.get("status"));

        if (!"MATCHED".equals(status)) {
            return reject(status, messageFor(status, face), face, null);
        }

        String liveness = text(face.get("livenessStatus"));
        if ("FAILED".equals(liveness)) {
            return reject("LIVENESS_FAILED", messageFor("LIVENESS_FAILED", face), face, null);
        }
        if (!"PASSED".equals(liveness) && !allowWithoutLiveness) {
            return reject("LIVENESS_REQUIRED",
                    "Hệ thống yêu cầu kiểm tra người thật nhưng chưa được cấu hình.", face, null);
        }

        Employee employee = employeeRepository.findByEmployeeCodeIgnoreCase(text(face.get("employeeCode"))).orElse(null);
        if (employee == null) {
            return reject("EMPLOYEE_NOT_FOUND", "Khuôn mặt khớp nhưng mã nhân viên không còn trong hệ thống.", face, null);
        }
        if (!ACTIVE_STATUS.equals(employee.getStatus())) {
            return reject("EMPLOYEE_INACTIVE", "Nhân viên không ở trạng thái đang làm việc.", face, employee);
        }

        synchronized (LOCK) {
            OffsetDateTime now = OffsetDateTime.now(ZONE);
            AttendanceRecord last = attendanceRepository.findFirstByEmployeeIdOrderByCheckTimeDesc(employee.getId()).orElse(null);
            LocalDate assignmentDate = now.toLocalDate();
            if (attendanceType.equals("CHECK_OUT") && last != null && "CHECK_IN".equals(last.getAttendanceType())) {
                assignmentDate = last.getCheckTime().atZoneSameInstant(ZONE).toLocalDate();
            }
            List<EmployeeShift> assigned = employeeShiftRepository.findAssignmentsForDate(employee.getId(), assignmentDate);
            if (assigned.isEmpty() && attendanceType.equals("CHECK_OUT") && assignmentDate.equals(now.toLocalDate())) {
                assignmentDate = assignmentDate.minusDays(1);
                assigned = employeeShiftRepository.findAssignmentsForDate(employee.getId(), assignmentDate);
            }
            if (assigned.isEmpty()) {
                return reject("NO_SHIFT", "Bạn chưa được phân ca làm việc cho ngày này.", face, employee);
            }
            if (assigned.size() > 1) {
                return reject("SHIFT_CONFLICT", "Lịch phân ca bị trùng. Vui lòng liên hệ HR.", face, employee);
            }
            WorkShift shift = workShiftRepository.findById(assigned.get(0).getShiftId()).orElse(null);
            if (shift == null || !Boolean.TRUE.equals(shift.getActive())) {
                return reject("SHIFT_UNAVAILABLE", "Ca làm việc không tồn tại hoặc đã ngừng hoạt động.", face, employee);
            }
            if (assignmentDate.isBefore(now.toLocalDate())) {
                OffsetDateTime shiftEnd = assignmentDate.atTime(shift.getEndTime()).atZone(ZONE).toOffsetDateTime();
                if (!shift.getEndTime().isAfter(shift.getStartTime())) shiftEnd = shiftEnd.plusDays(1);
                if (!attendanceType.equals("CHECK_OUT") || now.isAfter(shiftEnd.plusHours(6))) {
                    return reject("SHIFT_EXPIRED", "Ca làm việc đã kết thúc, không thể chấm công cho ca cũ.", face, employee);
                }
            }

            boolean stalePreviousCheckIn = last != null && "CHECK_IN".equals(last.getAttendanceType())
                    && last.getCheckTime().isBefore(now.minusHours(18));
            if (last == null && attendanceType.equals("CHECK_OUT")) {
                return reject("INVALID_SEQUENCE", "Hôm nay chưa có chấm công vào.", face, employee);
            }
            if (stalePreviousCheckIn && attendanceType.equals("CHECK_OUT")) {
                return reject("INCOMPLETE_PREVIOUS_SHIFT", "Ca trước chưa có giờ ra. Vui lòng liên hệ HR để điều chỉnh.", face, employee);
            }
            if (last != null && last.getCheckTime().isAfter(now.minusSeconds(cooldownSeconds))) {
                return reject("DUPLICATE", "Bạn vừa chấm công xong, vui lòng đợi giây lát.", face, employee);
            }
            if (last != null && !stalePreviousCheckIn && last.getAttendanceType().equals(attendanceType)) {
                String msg = attendanceType.equals("CHECK_IN")
                        ? "Bạn đã chấm công vào nhưng chưa chấm công ra."
                        : "Bạn đã chấm công ra rồi.";
                return reject("INVALID_SEQUENCE", msg, face, employee);
            }
            AttendanceRecord record = new AttendanceRecord();
            record.setEmployeeId(employee.getId());
            record.setAttendanceType(attendanceType);
            record.setCheckTime(now);
            record.setSource("FACE");
            record.setSimilarity(face.get("similarity") instanceof Number n ? n.doubleValue() : null);
            record.setLivenessStatus(liveness);
            record.setModelVersion(text(face.get("modelVersion")));
            attendanceRepository.save(record);
            notifications.attendanceRecorded(employee.getId(), attendanceType, now);   // không bao giờ ném lỗi

            Map<String, Object> result = base(true, "RECORDED",
                    attendanceType.equals("CHECK_IN") ? "Chấm công vào thành công." : "Chấm công ra thành công.",
                    face, employee);
            result.put("type", attendanceType);
            result.put("checkTime", now);
            result.put("shiftCode", shift.getShiftCode());
            return result;
        }
    }

    private Map<String, Object> reject(String status, String message, Map<String, Object> face, Employee employee) {
        return base(false, status, message, face, employee);
    }

    private Map<String, Object> base(boolean recorded, String status, String message,
                                     Map<String, Object> face, Employee employee) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("recorded", recorded);
        result.put("status", status);
        result.put("message", message);
        if (employee != null) {
            result.put("employeeCode", employee.getEmployeeCode());
            result.put("fullName", employee.getFullName());
        }
        result.put("similarity", face.get("similarity"));
        result.put("livenessStatus", face.get("livenessStatus"));
        return result;
    }

    private String messageFor(String status, Map<String, Object> face) {
        return switch (status) {
            case "NO_FACE" -> "Không thấy khuôn mặt. Hãy đứng trước camera.";
            case "MULTIPLE_FACES" -> "Có nhiều khuôn mặt trong khung hình. Chỉ một người đứng trước camera.";
            case "LOW_QUALITY" -> "Ảnh chưa đạt chất lượng: " + text(face.get("detail"));
            case "UNKNOWN" -> "Không nhận ra khuôn mặt. Hãy đăng ký khuôn mặt hoặc thử lại.";
            case "AMBIGUOUS" -> "Kết quả chưa chắc chắn, vui lòng thử lại.";
            case "LIVENESS_FAILED" -> "Không xác nhận được người thật trước camera.";
            default -> "Không nhận diện được, vui lòng thử lại.";
        };
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
