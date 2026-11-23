package attendqr_api.controller;

import attendqr_api.entity.Employee;
import attendqr_api.repository.EmployeeRepository;
import attendqr_api.service.FaceServiceClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/face")
@CrossOrigin(origins = {
    "https://vinhphung2803-beep.github.io",
    "http://localhost:5500",
    "http://127.0.0.1:5500",
    "http://localhost:8080"
})
public class FaceController {

    private final FaceServiceClient faceClient;
    private final EmployeeRepository employeeRepository;

    public FaceController(FaceServiceClient faceClient, EmployeeRepository employeeRepository) {
        this.faceClient = faceClient;
        this.employeeRepository = employeeRepository;
    }

    /** Đăng ký khuôn mặt cho nhân viên đã có trong DB. Bắt buộc consent=true (người được chụp đồng ý). */
    @PostMapping(value = "/enroll", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> enroll(@RequestParam("employeeCode") String employeeCode,
                                      @RequestParam(value = "consent", defaultValue = "false") boolean consent,
                                      @RequestParam("file") MultipartFile file) {
        if (!consent) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cần có sự đồng ý của nhân viên trước khi đăng ký khuôn mặt.");
        }
        Employee employee = employeeRepository.findByEmployeeCodeIgnoreCase(employeeCode.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên."));
        return faceClient.enroll(employee.getEmployeeCode(), employee.getFullName(), file);
    }

    @DeleteMapping("/{employeeCode}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable String employeeCode) {
        faceClient.remove(employeeCode.trim());
    }

    @GetMapping("/gallery")
    public Map<String, Object> gallery() {
        return faceClient.gallery();
    }
}
