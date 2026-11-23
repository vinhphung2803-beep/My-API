package attendqr_api.service;

import attendqr_api.core.StatusLabels;
import attendqr_api.core.report.*;
import attendqr_api.core.report.ReportTable.Kind;
import attendqr_api.entity.*;
import attendqr_api.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/** Dựng báo cáo từ dữ liệu thật rồi xuất Excel/PDF. Chỉ ĐỌC dữ liệu, không ghi gì. */
@Service
public class ReportService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm"), DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy"), STAMP = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Set<String> NO_SHIFT = Set.of("NO_SHIFT", "SHIFT_CONFLICT", "SHIFT_NOT_FOUND");
    private static TtfFont font;

    private final AttendanceViewService view;
    private final EmployeeRepository employees;
    private final LeaveRequestRepository leaves;
    private final LeaveTypeRepository leaveTypes;
    private final PayrollRunRepository runs;
    private final PayrollItemRepository items;
    private final PayrollAdjustmentRepository adjustments;

    public ReportService(AttendanceViewService view, EmployeeRepository employees, LeaveRequestRepository leaves, LeaveTypeRepository leaveTypes,
                         PayrollRunRepository runs, PayrollItemRepository items, PayrollAdjustmentRepository adjustments) {
        this.view = view; this.employees = employees; this.leaves = leaves; this.leaveTypes = leaveTypes; this.runs = runs; this.items = items; this.adjustments = adjustments;
    }

    // ---- bảng báo cáo -----------------------------------------------------------------------
    public ReportTable attendanceMonthly(YearMonth ym, String department) {
        ReportTable t = new ReportTable("Chấm công tháng " + String.format("%02d/%d", ym.getMonthValue(), ym.getYear()),
                "Từ " + ym.atDay(1).format(DMY) + " đến " + ym.atEndOfMonth().format(DMY) + (blank(department) ? "" : " · Phòng ban: " + department));
        t.column("Mã NV", 1, Kind.TEXT).column("Họ và tên", 2.4, Kind.TEXT).column("Phòng ban", 1.6, Kind.TEXT).column("Ngày có ca", 1, Kind.INT).column("Đi làm", 1, Kind.INT)
         .column("Đi muộn", 1, Kind.INT).column("Về sớm", 1, Kind.INT).column("Vắng", 1, Kind.INT).column("Nghỉ phép", 1, Kind.INT).column("Ngày lễ", 1, Kind.INT)
         .column("Thiếu giờ vào/ra", 1.2, Kind.INT).column("Chưa xác định", 1.2, Kind.INT).column("Giờ làm", 1.1, Kind.DECIMAL);
        Map<Integer, Employee> emps = employees.findAll().stream().collect(Collectors.toMap(Employee::getId, e -> e));
        Map<Integer, List<Map<String, Object>>> byEmp = new TreeMap<>();
        for (Map<String, Object> r : view.daily(ym.atDay(1), ym.atEndOfMonth(), null)) byEmp.computeIfAbsent((Integer) r.get("employeeId"), k -> new ArrayList<>()).add(r);
        long[] tot = new long[10]; long totMinutes = 0;
        List<Object[]> rows = new ArrayList<>();
        for (var en : byEmp.entrySet()) {
            Employee e = emps.get(en.getKey());
            if (e == null || (!blank(department) && !department.equals(e.getDepartment()))) continue;
            long[] c = new long[10]; long minutes = 0;
            for (Map<String, Object> r : en.getValue()) {
                String s = String.valueOf(r.get("displayStatus"));
                if (NO_SHIFT.contains(s)) continue;
                c[0]++;
                if (Set.of("ON_TIME", "LATE", "EARLY_LEAVE", "LATE_AND_EARLY").contains(s)) c[1]++;
                if (s.equals("LATE") || s.equals("LATE_AND_EARLY")) c[2]++;
                if (s.equals("EARLY_LEAVE") || s.equals("LATE_AND_EARLY")) c[3]++;
                if (s.equals("ABSENT")) c[4]++;
                if (s.equals("ON_LEAVE")) c[5]++;
                if (s.equals("HOLIDAY")) c[6]++;
                if (s.equals("INCOMPLETE")) c[7]++;
                if (Set.of("PENDING", "SCHEDULED", "IN_PROGRESS").contains(s)) c[8]++;
                minutes += r.get("workedMinutes") instanceof Number n ? n.longValue() : 0;
            }
            if (c[0] == 0) continue;
            for (int i = 0; i < 9; i++) tot[i] += c[i];
            totMinutes += minutes;
            rows.add(new Object[]{e.getEmployeeCode(), e.getFullName(), e.getDepartment(), c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8], hours(minutes)});
        }
        rows.sort(Comparator.comparing(a -> String.valueOf(a[0])));
        rows.forEach(t::row);
        if (!rows.isEmpty()) t.totals("", "TỔNG CỘNG", "", tot[0], tot[1], tot[2], tot[3], tot[4], tot[5], tot[6], tot[7], tot[8], hours(totMinutes));
        t.note("Ngày nghỉ phép đã duyệt và ngày lễ có lương không tính là vắng. Giờ làm = thời gian thực tế đã trừ giờ nghỉ của ca, theo dữ liệu chấm công và điều chỉnh của HR.");
        t.note("Chỉ gồm nhân viên đang làm việc.");
        return t;
    }

    public ReportTable attendanceDetail(LocalDate from, LocalDate to, Integer employeeId) {
        if (from == null || to == null || to.isBefore(from) || from.plusDays(31).isBefore(to)) throw bad("Khoảng ngày không hợp lệ (tối đa 32 ngày).");
        ReportTable t = new ReportTable("Chi tiết chấm công", from.format(DMY) + " – " + to.format(DMY));
        t.column("Ngày", 1.1, Kind.CENTER).column("Mã NV", 1, Kind.TEXT).column("Họ và tên", 2.2, Kind.TEXT).column("Ca", 1.2, Kind.TEXT).column("Giờ vào", 0.9, Kind.CENTER)
         .column("Giờ ra", 0.9, Kind.CENTER).column("Trạng thái", 1.5, Kind.TEXT).column("Phút làm", 0.9, Kind.INT).column("Ghi chú", 2.6, Kind.TEXT);
        List<Map<String, Object>> rows = view.daily(from, to, employeeId).stream().filter(r -> !NO_SHIFT.contains(String.valueOf(r.get("displayStatus")))).toList();
        for (Map<String, Object> r : rows) {
            List<String> notes = new ArrayList<>();
            if (r.get("holidayName") != null) notes.add("Lễ: " + r.get("holidayName"));
            if (r.get("leaveType") != null) notes.add("Nghỉ: " + r.get("leaveType"));
            if (Boolean.TRUE.equals(r.get("adjusted"))) notes.add("HR điều chỉnh" + (r.get("adjustmentReason") == null ? "" : ": " + r.get("adjustmentReason")));
            t.row(((LocalDate) r.get("workDate")).format(DMY), r.get("employeeCode"), r.get("fullName"), r.get("shiftName"), time(r.get("checkIn")), time(r.get("checkOut")),
                    StatusLabels.day(String.valueOf(r.get("displayStatus"))), r.get("workedMinutes") instanceof Number n ? n.longValue() : 0L, String.join("; ", notes));
        }
        t.note("Nếu có điều chỉnh của HR, giờ vào/ra hiển thị là giờ sau điều chỉnh.");
        return t;
    }

    public ReportTable payroll(Integer runId) {
        PayrollRun run = runs.findById(runId == null ? -1 : runId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bảng lương."));
        YearMonth ym = YearMonth.parse(run.getPeriod());
        ReportTable t = new ReportTable("Bảng lương tháng " + String.format("%02d/%d", ym.getMonthValue(), ym.getYear()),
                StatusLabels.payroll(run.getStatus()) + " · Hệ số tăng ca " + run.getOvertimeMultiplier().stripTrailingZeros().toPlainString() + " · Hệ số ngày lễ " + run.getHolidayMultiplier().stripTrailingZeros().toPlainString());
        t.column("Mã NV", 0.9, Kind.TEXT).column("Họ và tên", 2, Kind.TEXT).column("Phòng ban", 1.3, Kind.TEXT).column("Lương giờ", 1, Kind.MONEY).column("Ngày đi làm", 0.8, Kind.INT)
         .column("Giờ làm", 0.9, Kind.DECIMAL).column("Lương thường", 1.2, Kind.MONEY).column("Tăng ca", 1, Kind.MONEY).column("Làm ngày lễ", 1.1, Kind.MONEY).column("Nghỉ phép", 1.1, Kind.MONEY)
         .column("Lễ không làm", 1.1, Kind.MONEY).column("Phụ cấp", 1, Kind.MONEY).column("Khấu trừ", 1, Kind.MONEY).column("Thực nhận", 1.3, Kind.MONEY).column("Cảnh báo", 2.6, Kind.TEXT);
        List<PayrollItem> list = items.findByRunIdOrderByEmployeeCode(runId);
        BigDecimal[] sum = new BigDecimal[8]; Arrays.fill(sum, BigDecimal.ZERO); long worked = 0, minutes = 0;
        for (PayrollItem i : list) {
            long m = i.getRegularMinutes() + i.getOvertimeMinutes() + i.getHolidayWorkMinutes();
            t.row(i.getEmployeeCode(), i.getFullName(), i.getDepartment(), i.getHourlyRate(), i.getWorkedDays(), hours(m), i.getRegularPay(), i.getOvertimePay(), i.getHolidayWorkPay(),
                    i.getLeavePay(), i.getHolidayPay(), i.getAllowanceTotal(), i.getDeductionTotal(), i.getNetPay(), i.getWarnings() == null ? "" : i.getWarnings());
            BigDecimal[] v = {i.getRegularPay(), i.getOvertimePay(), i.getHolidayWorkPay(), i.getLeavePay(), i.getHolidayPay(), i.getAllowanceTotal(), i.getDeductionTotal(), i.getNetPay()};
            for (int k = 0; k < 8; k++) sum[k] = sum[k].add(v[k]);
            worked += i.getWorkedDays(); minutes += m;
        }
        if (!list.isEmpty()) t.totals("", "TỔNG CỘNG", "", null, worked, hours(minutes), sum[0], sum[1], sum[2], sum[3], sum[4], sum[5], sum[6], sum[7], "");
        t.note("Số tiền tính bằng đồng (VND), đã làm tròn từng khoản. Thực nhận = tổng các khoản thu nhập + phụ cấp − khấu trừ (không âm).");
        if (PayrollRun.DRAFT.equals(run.getStatus())) t.note("BẢN NHÁP: chưa chốt, số liệu có thể thay đổi khi dữ liệu chấm công hoặc điều chỉnh thay đổi.");
        return t;
    }

    public ReportTable leave(LocalDate from, LocalDate to, String status) {
        if (from == null || to == null || to.isBefore(from)) throw bad("Khoảng ngày không hợp lệ.");
        ReportTable t = new ReportTable("Báo cáo nghỉ phép", from.format(DMY) + " – " + to.format(DMY) + (blank(status) ? "" : " · " + StatusLabels.leave(status.toUpperCase())));
        t.column("Mã NV", 0.9, Kind.TEXT).column("Họ và tên", 2, Kind.TEXT).column("Loại nghỉ", 1.4, Kind.TEXT).column("Từ ngày", 1, Kind.CENTER).column("Đến ngày", 1, Kind.CENTER)
         .column("Số ngày", 0.8, Kind.DECIMAL).column("Lý do", 2.4, Kind.TEXT).column("Trạng thái", 1.1, Kind.TEXT).column("Người xử lý", 1.1, Kind.TEXT).column("Ghi chú xử lý", 2, Kind.TEXT);
        Map<Integer, Employee> emps = employees.findAll().stream().collect(Collectors.toMap(Employee::getId, e -> e));
        Map<Integer, LeaveType> types = leaveTypes.findAll().stream().collect(Collectors.toMap(LeaveType::getId, x -> x));
        List<String> statuses = blank(status) ? List.of("PENDING", "APPROVED", "REJECTED", "CANCELLED") : List.of(status.trim().toUpperCase());
        List<LeaveRequest> list = new ArrayList<>(leaves.findByStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual(statuses, from, to));
        list.sort(Comparator.comparing(LeaveRequest::getStartDate).thenComparing(LeaveRequest::getId));
        BigDecimal approvedDays = BigDecimal.ZERO;
        for (LeaveRequest r : list) {
            Employee e = emps.get(r.getEmployeeId());
            LeaveType lt = types.get(r.getLeaveTypeId());
            t.row(e == null ? "" : e.getEmployeeCode(), e == null ? "" : e.getFullName(), lt == null ? "" : lt.getName(), r.getStartDate().format(DMY), r.getEndDate().format(DMY),
                    r.getDays(), r.getReason(), StatusLabels.leave(r.getStatus()), r.getDecidedBy() == null ? "" : r.getDecidedBy(), r.getDecisionNote() == null ? "" : r.getDecisionNote());
            if (LeaveRequest.APPROVED.equals(r.getStatus())) approvedDays = approvedDays.add(r.getDays());
        }
        if (!list.isEmpty()) t.totals("", "Tổng ngày đã duyệt", "", "", "", approvedDays, "", "", "", "");
        t.note("Gồm các đơn có khoảng nghỉ giao với kỳ báo cáo. Số ngày chỉ tính ngày có ca làm, không tính ngày lễ.");
        return t;
    }

    // ---- phiếu lương (PDF một nhân viên) ----------------------------------------------------
    /** Phiếu lương. requireFinalized=true (nhân viên tự xem): chỉ kỳ ĐÃ CHỐT. HR/ADMIN xem được cả bản nháp (có chú thích). */
    public byte[] payslipPdf(Integer runId, Integer employeeId, boolean requireFinalized) {
        PayrollRun run = runs.findById(runId == null ? -1 : runId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bảng lương."));
        if (requireFinalized && !PayrollRun.FINALIZED.equals(run.getStatus())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiếu lương.");
        PayrollItem it = items.findByRunIdAndEmployeeId(runId, employeeId).stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiếu lương."));
        YearMonth ym = YearMonth.parse(run.getPeriod());
        PdfDocument d = new PdfDocument(font(), false).footer("AttendQR · Phiếu lương · Xuất lúc " + OffsetDateTime.now(ZONE).format(STAMP));
        d.heading("PHIẾU LƯƠNG THÁNG " + String.format("%02d/%d", ym.getMonthValue(), ym.getYear()), 16);
        if (PayrollRun.DRAFT.equals(run.getStatus())) d.paragraph("BẢN NHÁP – chưa chốt, chưa có giá trị chi trả.", 10, 0.2f);
        d.spacer(4).keyValues(List.of(new String[]{"Họ và tên", it.getFullName()}, new String[]{"Mã nhân viên", it.getEmployeeCode()},
                new String[]{"Phòng ban", it.getDepartment() == null ? "" : it.getDepartment()}, new String[]{"Lương theo giờ", ReportTable.format(it.getHourlyRate(), Kind.MONEY) + " đ"},
                new String[]{"Hệ số tăng ca / ngày lễ", run.getOvertimeMultiplier().stripTrailingZeros().toPlainString() + " / " + run.getHolidayMultiplier().stripTrailingZeros().toPlainString()}), 10).spacer(8);
        ReportTable st = new ReportTable("", null).column("Khoản mục", 3, Kind.TEXT).column("Số lượng", 1.4, Kind.TEXT).column("Thành tiền (đ)", 1.6, Kind.MONEY);
        st.row("Lương giờ làm trong ca", mins(it.getRegularMinutes()), it.getRegularPay());
        st.row("Tăng ca (vượt giờ ca)", mins(it.getOvertimeMinutes()), it.getOvertimePay());
        st.row("Làm việc ngày lễ", mins(it.getHolidayWorkMinutes()), it.getHolidayWorkPay());
        st.row("Nghỉ phép có lương", it.getPaidLeaveDays() + " ngày", it.getLeavePay());
        st.row("Ngày lễ có lương (không đi làm)", it.getPaidHolidayDays() + " ngày", it.getHolidayPay());
        st.row("Phụ cấp", "", it.getAllowanceTotal());
        st.row("Tổng thu nhập", "", it.getGrossPay());
        st.row("Khấu trừ", "", it.getDeductionTotal());
        st.totals("THỰC NHẬN", "", it.getNetPay());
        d.heading("Chi tiết thu nhập", 11).table(st, 9).spacer(8);
        d.heading("Thống kê công", 11).keyValues(List.of(new String[]{"Số ngày có ca", String.valueOf(it.getScheduledDays())}, new String[]{"Số ngày đi làm", String.valueOf(it.getWorkedDays())},
                new String[]{"Đi muộn", it.getLateDays() + " ngày"}, new String[]{"Vắng", it.getAbsentDays() + " ngày"}, new String[]{"Nghỉ không lương", it.getUnpaidLeaveDays() + " ngày"},
                new String[]{"Thiếu giờ vào/ra", it.getIncompleteDays() + " ngày"}), 9).spacer(6);
        List<PayrollAdjustment> adj = adjustments.findByRunIdAndEmployeeId(runId, employeeId);
        if (!adj.isEmpty()) {
            ReportTable at = new ReportTable("", null).column("Loại", 1.2, Kind.TEXT).column("Nội dung", 4, Kind.TEXT).column("Số tiền (đ)", 1.4, Kind.MONEY);
            adj.forEach(a -> at.row(PayrollAdjustment.ALLOWANCE.equals(a.getKind()) ? "Phụ cấp" : "Khấu trừ", a.getNote(), a.getAmount()));
            d.heading("Phụ cấp / khấu trừ", 11).table(at, 9).spacer(6);
        }
        if (it.getWarnings() != null) d.paragraph("Lưu ý: " + it.getWarnings(), 9, 0.3f);
        return d.toBytes();
    }

    // ---- xuất file --------------------------------------------------------------------------
    public byte[] render(ReportTable t, String format) {
        if ("xlsx".equals(format)) return new XlsxWriter().add(t).toBytes();
        if ("pdf".equals(format)) {
            PdfDocument d = new PdfDocument(font(), t.landscape).footer("AttendQR · " + t.title + " · Xuất lúc " + OffsetDateTime.now(ZONE).format(STAMP));
            d.heading(t.title, 16);
            if (t.subtitle != null) d.paragraph(t.subtitle, 9, 0.35f);
            return d.spacer(6).table(t, 8).toBytes();
        }
        throw bad("Định dạng phải là xlsx hoặc pdf.");
    }
    public static String contentType(String format) { return "xlsx".equals(format) ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" : "application/pdf"; }

    private static synchronized TtfFont font() { if (font == null) font = TtfFont.load("/core-fonts/DejaVuSans.ttf"); return font; }
    private static BigDecimal hours(long minutes) { return BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP); }
    private static String mins(long m) { return m / 60 + " giờ " + m % 60 + " phút"; }
    private static String time(Object o) { return o instanceof OffsetDateTime t ? t.atZoneSameInstant(ZONE).format(HM) : ""; }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
