package attendqr_api.controller;

import attendqr_api.entity.LeaveType;
import attendqr_api.repository.LeaveTypeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Loại nghỉ (cấu hình). Không có API xóa: ngừng dùng bằng active=false để đơn cũ vẫn tra cứu được. */
@RestController
@RequestMapping("/api/leave-types")
public class LeaveTypeController {
    private final LeaveTypeRepository types;
    public LeaveTypeController(LeaveTypeRepository types) { this.types = types; }

    @GetMapping
    public List<LeaveType> list(@RequestParam(defaultValue = "false") boolean all) {
        return all ? types.findAll() : types.findByActiveTrueOrderByName();
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public LeaveType create(@RequestBody Map<String, Object> b) {
        LeaveType t = new LeaveType();
        apply(t, b, true);
        if (types.findByCodeIgnoreCase(t.getCode()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã loại nghỉ đã tồn tại.");
        return types.save(t);
    }

    @PutMapping("/{id}")
    public LeaveType update(@PathVariable Integer id, @RequestBody Map<String, Object> b) {
        LeaveType t = types.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy loại nghỉ."));
        apply(t, b, false);
        types.findByCodeIgnoreCase(t.getCode()).filter(o -> !o.getId().equals(id)).ifPresent(o -> { throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã loại nghỉ đã tồn tại."); });
        return types.save(t);
    }

    private void apply(LeaveType t, Map<String, Object> b, boolean creating) {
        if (creating || b.containsKey("code")) {
            String code = String.valueOf(b.getOrDefault("code", "")).trim().toUpperCase();
            if (!code.matches("^[A-Z0-9_]{2,30}$")) throw bad("Mã loại nghỉ gồm 2-30 ký tự A-Z, 0-9, _.");
            t.setCode(code);
        }
        if (creating || b.containsKey("name")) {
            String name = String.valueOf(b.getOrDefault("name", "")).trim();
            if (name.isEmpty() || name.length() > 100) throw bad("Tên loại nghỉ không hợp lệ.");
            t.setName(name);
        }
        if (creating || b.containsKey("paid")) {
            if (!b.containsKey("paid")) throw bad("Phải chọn nghỉ có lương hay không (paid).");
            t.setPaid(Boolean.parseBoolean(String.valueOf(b.get("paid"))));
        }
        if (b.containsKey("annualQuotaDays")) {
            Object q = b.get("annualQuotaDays");
            if (q == null || String.valueOf(q).isBlank()) t.setAnnualQuotaDays(null);
            else {
                try { BigDecimal v = new BigDecimal(String.valueOf(q)); if (v.signum() < 0) throw new NumberFormatException(); t.setAnnualQuotaDays(v); }
                catch (NumberFormatException e) { throw bad("Hạn mức năm phải là số không âm."); }
            }
        }
        if (b.containsKey("active")) t.setActive(Boolean.parseBoolean(String.valueOf(b.get("active"))));
        else if (creating) t.setActive(true);
    }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
