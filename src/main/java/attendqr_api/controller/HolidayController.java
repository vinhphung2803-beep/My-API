package attendqr_api.controller;

import attendqr_api.entity.Holiday;
import attendqr_api.repository.HolidayRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/holidays")
public class HolidayController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final HolidayRepository holidays;
    public HolidayController(HolidayRepository holidays) { this.holidays = holidays; }

    @GetMapping
    public List<Holiday> list(@RequestParam(required = false) Integer year, @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        if (from == null || to == null) {
            int y = year == null ? LocalDate.now(ZONE).getYear() : year;
            from = LocalDate.of(y, 1, 1); to = LocalDate.of(y, 12, 31);
        }
        return holidays.findByHolidayDateBetweenOrderByHolidayDate(from, to);
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Holiday create(@RequestBody Map<String, Object> b) {
        Holiday h = new Holiday();
        apply(h, b, true);
        if (holidays.findByHolidayDate(h.getHolidayDate()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Ngày này đã được khai báo là ngày lễ.");
        return holidays.save(h);
    }

    @PutMapping("/{id}")
    public Holiday update(@PathVariable Integer id, @RequestBody Map<String, Object> b) {
        Holiday h = holidays.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ngày lễ."));
        apply(h, b, false);
        holidays.findByHolidayDate(h.getHolidayDate()).filter(o -> !o.getId().equals(id)).ifPresent(o -> { throw new ResponseStatusException(HttpStatus.CONFLICT, "Ngày này đã được khai báo là ngày lễ."); });
        return holidays.save(h);
    }

    /** Chỉ xóa ngày lễ CHƯA tới: ngày lễ đã qua có thể đã ảnh hưởng đơn nghỉ/bảng lương. */
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Integer id) {
        Holiday h = holidays.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ngày lễ."));
        if (!h.getHolidayDate().isAfter(LocalDate.now(ZONE))) throw new ResponseStatusException(HttpStatus.CONFLICT, "Ngày lễ đã tới/đã qua nên không xóa được (có thể đã tính vào lương).");
        holidays.delete(h);
    }

    private void apply(Holiday h, Map<String, Object> b, boolean creating) {
        if (creating || b.containsKey("holidayDate")) {
            try { h.setHolidayDate(LocalDate.parse(String.valueOf(b.get("holidayDate")))); }
            catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "holidayDate phải có dạng yyyy-MM-dd."); }
        }
        if (creating || b.containsKey("name")) {
            String n = String.valueOf(b.getOrDefault("name", "")).trim();
            if (n.isEmpty() || n.length() > 150) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên ngày lễ không hợp lệ.");
            h.setName(n);
        }
        if (b.containsKey("paid")) h.setPaid(Boolean.parseBoolean(String.valueOf(b.get("paid"))));
        else if (creating) h.setPaid(true);
    }
}
