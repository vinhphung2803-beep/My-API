package attendqr_api.service;

import attendqr_api.core.report.ReportTable;
import attendqr_api.entity.PayrollRun;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Báo cáo dựng từ dữ liệu kịch bản thật (xem Scenario). Số kỳ vọng tính tay. */
class ReportServiceTest {
    final Scenario s = new Scenario();
    static BigDecimal bd(String v) { return new BigDecimal(v); }
    static ResponseStatusException fails(org.junit.jupiter.api.function.Executable ex) { return assertThrows(ResponseStatusException.class, ex); }
    static List<Object> rowOf(ReportTable t, String code) { return t.rows.stream().filter(r -> code.equals(r.get(0))).findFirst().orElseThrow(); }

    @Test void monthlyAttendanceCountsPerEmployeeAndTotals() {
        ReportTable t = s.reports.attendanceMonthly(YearMonth.of(2026, 9), null);
        assertEquals(2, t.rows.size());                                   // Bob không có ca => không có dòng
        assertEquals("A001", t.rows.get(0).get(0));                       // sắp theo mã
        List<Object> a = rowOf(t, "A001");
        // [3]=ngày có ca [4]=đi làm [5]=muộn [6]=về sớm [7]=vắng [8]=nghỉ phép [9]=lễ [10]=thiếu giờ [11]=chưa xác định [12]=giờ làm
        assertEquals(List.of(10L, 5L, 1L, 0L, 1L, 2L, 1L, 1L, 0L), a.subList(3, 12));
        assertEquals(bd("41.67"), a.get(12));                             // 2.500 phút
        List<Object> c = rowOf(t, "C003");
        assertEquals(List.of(10L, 0L, 0L, 0L, 8L, 0L, 2L, 0L, 0L), c.subList(3, 12));
        assertEquals(bd("0.00"), c.get(12));
        assertEquals(List.of(20L, 5L, 1L, 0L, 9L, 2L, 3L, 1L, 0L), t.totals.subList(3, 12));
    }
    @Test void monthlyAttendanceDepartmentFilterAndEmptyMonth() {
        ReportTable kt = s.reports.attendanceMonthly(YearMonth.of(2026, 9), "Kế toán");
        assertEquals(1, kt.rows.size());
        assertEquals("C003", kt.rows.get(0).get(0));
        assertTrue(s.reports.attendanceMonthly(YearMonth.of(2025, 1), null).rows.isEmpty());      // không có ca tháng đó
        assertNull(s.reports.attendanceMonthly(YearMonth.of(2025, 1), null).totals);
    }
    @Test void detailRowsShowRealTimesStatusesAndNotes() {
        ReportTable t = s.reports.attendanceDetail(Scenario.d(1), Scenario.d(10), s.alice.getId());
        assertEquals(10, t.rows.size());
        List<Object> d2 = t.rows.get(1);          // [0]=ngày [1]=mã [2]=tên [3]=ca [4]=vào [5]=ra [6]=trạng thái [7]=phút [8]=ghi chú
        assertEquals("02/09/2026", d2.get(0));
        assertEquals("08:20", d2.get(4));
        assertEquals("17:00", d2.get(5));
        assertEquals("Đi muộn", d2.get(6));
        assertEquals(460L, d2.get(7));
        assertEquals("Thiếu giờ vào/ra", t.rows.get(4).get(6));
        assertEquals("", t.rows.get(4).get(5));                             // thiếu giờ ra => ô trống, không bịa
        assertEquals("Nghỉ phép", t.rows.get(5).get(6));
        assertTrue(String.valueOf(t.rows.get(5).get(8)).contains("Phép năm"));
        assertEquals("Ngày lễ", t.rows.get(6).get(6));
        assertTrue(String.valueOf(t.rows.get(6).get(8)).contains("Lễ 7"));
        assertEquals("08:00", t.rows.get(9).get(4));                         // ngày 10: giờ do HR điều chỉnh
        assertTrue(String.valueOf(t.rows.get(9).get(8)).contains("HR điều chỉnh: Quên chấm"));
    }
    @Test void detailSkipsNoShiftDaysAndValidatesRange() {
        assertEquals(10, s.reports.attendanceDetail(Scenario.d(1), Scenario.d(30), s.alice.getId()).rows.size());   // 20 ngày còn lại không có ca
        assertEquals(400, fails(() -> s.reports.attendanceDetail(Scenario.d(10), Scenario.d(1), null)).getStatusCode().value());
        assertEquals(400, fails(() -> s.reports.attendanceDetail(Scenario.d(1), Scenario.d(1).plusDays(40), null)).getStatusCode().value());
        assertEquals(400, fails(() -> s.reports.attendanceDetail(null, Scenario.d(1), null)).getStatusCode().value());
    }
    @Test void payrollTableMatchesPayrollItemsAndFlagsDraft() {
        PayrollRun run = s.payroll.generate("2026-09", null, null, null, "hr1");
        ReportTable t = s.reports.payroll(run.getId());
        assertEquals(2, t.rows.size());
        List<Object> a = rowOf(t, "A001");           // [13]=thực nhận
        assertEquals(bd("3333333"), a.get(13));
        assertEquals(bd("1583333"), a.get(6));
        assertEquals(bd("150000"), a.get(7));
        assertEquals(bd("800000"), a.get(8));
        assertEquals(bd("400000"), a.get(9));
        assertEquals(bd("400000"), a.get(10));
        assertEquals(bd("800000"), rowOf(t, "C003").get(13));                   // Carol: 2 ngày lễ có lương không đi, các ngày khác vắng
        assertEquals(bd("4133333"), t.totals.get(13));
        assertTrue(t.subtitle.startsWith("BẢN NHÁP"));
        assertTrue(t.notes.stream().anyMatch(n -> n.startsWith("BẢN NHÁP")));
        s.payroll.finalizeRun(run.getId(), "admin", true);
        ReportTable fin = s.reports.payroll(run.getId());
        assertTrue(fin.subtitle.startsWith("ĐÃ CHỐT"));
        assertTrue(fin.notes.stream().noneMatch(n -> n.startsWith("BẢN NHÁP")));
        assertEquals(404, fails(() -> s.reports.payroll(999)).getStatusCode().value());
    }
    @Test void leaveReportFiltersByStatusAndSumsApprovedDays() {
        ReportTable all = s.reports.leave(Scenario.d(1), Scenario.d(30), null);
        assertEquals(3, all.rows.size());
        assertEquals("06/09/2026", all.rows.get(0).get(3));                     // sắp theo ngày bắt đầu
        assertEquals(bd("2"), all.totals.get(5));                                // 2 đơn đã duyệt × 1 ngày
        assertEquals(1, s.reports.leave(Scenario.d(1), Scenario.d(30), "pending").rows.size());
        assertEquals("Chờ duyệt", s.reports.leave(Scenario.d(1), Scenario.d(30), "PENDING").rows.get(0).get(7));
        assertEquals(0, s.reports.leave(Scenario.d(20), Scenario.d(30), null).rows.size());
        assertEquals(400, fails(() -> s.reports.leave(Scenario.d(5), Scenario.d(1), null)).getStatusCode().value());
    }
    @Test void renderProducesRealXlsxAndPdfAndRejectsOtherFormats() {
        ReportTable t = s.reports.attendanceMonthly(YearMonth.of(2026, 9), null);
        byte[] x = s.reports.render(t, "xlsx"), p = s.reports.render(t, "pdf");
        assertEquals("PK", new String(x, 0, 2, StandardCharsets.ISO_8859_1));
        assertEquals("%PDF-", new String(p, 0, 5, StandardCharsets.ISO_8859_1));
        assertEquals(400, fails(() -> s.reports.render(t, "docx")).getStatusCode().value());
        assertEquals("application/pdf", ReportService.contentType("pdf"));
    }
    @Test void payslipRulesDraftHiddenFromEmployeeAndOnlyOwnItem() {
        PayrollRun run = s.payroll.generate("2026-09", null, null, null, "hr1");
        assertEquals(404, fails(() -> s.reports.payslipPdf(run.getId(), s.alice.getId(), true)).getStatusCode().value());   // nhân viên không xem được bản nháp
        assertEquals("%PDF-", new String(s.reports.payslipPdf(run.getId(), s.alice.getId(), false), 0, 5, StandardCharsets.ISO_8859_1));   // HR xem được
        s.payroll.finalizeRun(run.getId(), "admin", true);
        assertEquals("%PDF-", new String(s.reports.payslipPdf(run.getId(), s.alice.getId(), true), 0, 5, StandardCharsets.ISO_8859_1));
        assertEquals(404, fails(() -> s.reports.payslipPdf(run.getId(), s.bob.getId(), true)).getStatusCode().value());     // Bob không có phiếu trong kỳ
        assertEquals(404, fails(() -> s.reports.payslipPdf(999, s.alice.getId(), true)).getStatusCode().value());
    }
}
