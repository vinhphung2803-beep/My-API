package attendqr_api.core.report;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Mô hình bảng báo cáo dùng chung cho Excel và PDF. Giá trị ô: String, Number (Integer/Long/BigDecimal/Double) hoặc null. */
public final class ReportTable {
    public enum Kind { TEXT, CENTER, INT, MONEY, DECIMAL }
    public record Column(String header, double weight, Kind kind) { }

    public final String title, subtitle;
    public final List<Column> columns = new ArrayList<>();
    public final List<List<Object>> rows = new ArrayList<>();
    public List<Object> totals;                       // dòng tổng cuối bảng (tùy chọn)
    public final List<String> notes = new ArrayList<>();
    public boolean landscape = true;

    public ReportTable(String title, String subtitle) { this.title = title; this.subtitle = subtitle; }

    public ReportTable column(String header, double weight, Kind kind) { columns.add(new Column(header, weight, kind)); return this; }
    public ReportTable row(Object... cells) {
        if (cells.length != columns.size()) throw new IllegalArgumentException("Số ô (" + cells.length + ") khác số cột (" + columns.size() + ").");
        rows.add(java.util.Arrays.asList(cells)); return this;
    }
    public ReportTable totals(Object... cells) {
        if (cells.length != columns.size()) throw new IllegalArgumentException("Số ô tổng khác số cột.");
        totals = java.util.Arrays.asList(cells); return this;
    }
    public ReportTable note(String n) { notes.add(n); return this; }

    /** Định dạng hiển thị cho PDF: tiền/số nguyên có dấu chấm ngăn cách hàng nghìn (kiểu Việt Nam). */
    public static String format(Object v, Kind kind) {
        if (v == null) return "";
        if (v instanceof Number n && kind == Kind.MONEY) return group(new BigDecimal(n.toString()).setScale(0, java.math.RoundingMode.HALF_UP).toPlainString());
        if (v instanceof Number n && kind == Kind.INT) return group(new BigDecimal(n.toString()).setScale(0, java.math.RoundingMode.HALF_UP).toPlainString());
        if (v instanceof Number n && kind == Kind.DECIMAL) return new BigDecimal(n.toString()).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',');
        return String.valueOf(v);
    }
    private static String group(String digits) {
        boolean neg = digits.startsWith("-");
        String d = neg ? digits.substring(1) : digits;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length(); i++) { if (i > 0 && (d.length() - i) % 3 == 0) sb.append('.'); sb.append(d.charAt(i)); }
        return (neg ? "-" : "") + sb;
    }
}
