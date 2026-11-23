package attendqr_api.controller;

import attendqr_api.service.DashboardService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final DashboardService dashboard;
    public DashboardController(DashboardService dashboard) { this.dashboard = dashboard; }

    @GetMapping("/summary")
    public Map<String, Object> summary(@RequestParam(required = false) LocalDate date) {
        return dashboard.summary(date == null ? LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) : date);
    }
}
