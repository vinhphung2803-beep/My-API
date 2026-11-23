package attendqr_api.core.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Ghi file .xlsx (Office Open XML) thuần JDK, không cần thư viện ngoài. Mỗi ReportTable là một sheet. Chuỗi ghi dạng inlineStr nên không bao giờ bị Excel hiểu là công thức. */
public final class XlsxWriter {
    private final List<ReportTable> sheets = new ArrayList<>();
    public XlsxWriter add(ReportTable t) { sheets.add(t); return this; }

    public byte[] toBytes() {
        if (sheets.isEmpty()) throw new IllegalStateException("Cần ít nhất một sheet.");
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (ZipOutputStream z = new ZipOutputStream(bos)) {
                put(z, "[Content_Types].xml", contentTypes());
                put(z, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
                put(z, "xl/workbook.xml", workbook());
                put(z, "xl/_rels/workbook.xml.rels", workbookRels());
                put(z, "xl/styles.xml", styles());
                for (int i = 0; i < sheets.size(); i++) put(z, "xl/worksheets/sheet" + (i + 1) + ".xml", sheet(sheets.get(i)));
            }
            return bos.toByteArray();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    // styles: 0 thường | 1 tiêu đề lớn đậm | 2 đầu cột (đậm, nền xám, viền) | 3 chữ có viền | 4 số nguyên #,##0 có viền | 5 số thập phân 0.00 có viền | 6 dòng tổng (đậm, #,##0) | 7 dòng tổng chữ | 8 ghi chú nghiêng | 9 căn giữa có viền
    private static String styles() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"#,##0\"/></numFmts>"
            + "<fonts count=\"4\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"14\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font><font><i/><sz val=\"10\"/><color rgb=\"FF666666\"/><name val=\"Calibri\"/></font></fonts>"
            + "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFE5E7EB\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>"
            + "<borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border><border><left style=\"thin\"><color rgb=\"FFBBBBBB\"/></left><right style=\"thin\"><color rgb=\"FFBBBBBB\"/></right><top style=\"thin\"><color rgb=\"FFBBBBBB\"/></top><bottom style=\"thin\"><color rgb=\"FFBBBBBB\"/></bottom><diagonal/></border></borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"10\">"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
            + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf>"
            + "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\"/>"
            + "<xf numFmtId=\"2\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\"/>"
            + "<xf numFmtId=\"164\" fontId=\"2\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"top\"/></xf>"
            + "</cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>";
    }

    private static String sheet(ReportTable t) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
        int headerRow = 3 + (t.subtitle == null ? 0 : 0);   // dòng 1 tiêu đề, dòng 2 phụ đề, dòng 3 đầu cột
        sb.append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"").append(headerRow).append("\" topLeftCell=\"A").append(headerRow + 1).append("\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>");
        sb.append("<sheetFormatPr defaultRowHeight=\"15\"/><cols>");
        double sum = t.columns.stream().mapToDouble(ReportTable.Column::weight).sum();
        for (int i = 0; i < t.columns.size(); i++) {
            double w = Math.max(8, Math.min(60, t.columns.get(i).weight() / sum * 130));
            sb.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1).append("\" width=\"").append(String.format(java.util.Locale.ROOT, "%.1f", w)).append("\" customWidth=\"1\"/>");
        }
        sb.append("</cols><sheetData>");
        row(sb, 1, new String[]{cellStr(1, 1, t.title, 1)});
        row(sb, 2, new String[]{t.subtitle == null ? "" : cellStr(2, 1, t.subtitle, 0)});
        StringBuilder h = new StringBuilder();
        for (int c = 0; c < t.columns.size(); c++) h.append(cellStr(3, c + 1, t.columns.get(c).header(), 2));
        row(sb, 3, new String[]{h.toString()});
        int r = 4;
        for (List<Object> cells : t.rows) { row(sb, r, new String[]{cells(t, cells, r, false)}); r++; }
        if (t.totals != null) { row(sb, r, new String[]{cells(t, t.totals, r, true)}); r++; }
        r++;
        for (String n : t.notes) { row(sb, r, new String[]{cellStr(r, 1, n, 8)}); r++; }
        sb.append("</sheetData>");
        if (!t.rows.isEmpty()) sb.append("<autoFilter ref=\"A3:").append(colName(t.columns.size())).append(3 + t.rows.size()).append("\"/>");
        sb.append("<pageMargins left=\"0.5\" right=\"0.5\" top=\"0.6\" bottom=\"0.6\" header=\"0.3\" footer=\"0.3\"/><pageSetup paperSize=\"9\" orientation=\"").append(t.landscape ? "landscape" : "portrait").append("\" fitToHeight=\"0\"/>");
        return sb.append("</worksheet>").toString();
    }

    private static String cells(ReportTable t, List<Object> cells, int r, boolean totals) {
        StringBuilder sb = new StringBuilder();
        for (int c = 0; c < cells.size(); c++) {
            Object v = cells.get(c);
            ReportTable.Kind kind = t.columns.get(c).kind();
            if (v instanceof Number n && (kind == ReportTable.Kind.INT || kind == ReportTable.Kind.MONEY || kind == ReportTable.Kind.DECIMAL))
                sb.append(cellNum(r, c + 1, new BigDecimal(n.toString()), totals ? 6 : kind == ReportTable.Kind.DECIMAL ? 5 : 4));
            else sb.append(cellStr(r, c + 1, v == null ? "" : String.valueOf(v), totals ? 7 : kind == ReportTable.Kind.CENTER ? 9 : 3));
        }
        return sb.toString();
    }

    private static void row(StringBuilder sb, int r, String[] cellXml) { sb.append("<row r=\"").append(r).append("\">").append(String.join("", cellXml)).append("</row>"); }
    private static String cellStr(int r, int c, String s, int style) {
        if (s == null || s.isEmpty()) return style == 0 ? "" : "<c r=\"" + colName(c) + r + "\" s=\"" + style + "\"/>";
        return "<c r=\"" + colName(c) + r + "\" s=\"" + style + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\">" + esc(s) + "</t></is></c>";
    }
    private static String cellNum(int r, int c, BigDecimal v, int style) { return "<c r=\"" + colName(c) + r + "\" s=\"" + style + "\"><v>" + v.toPlainString() + "</v></c>"; }

    static String colName(int n) { StringBuilder sb = new StringBuilder(); while (n > 0) { n--; sb.insert(0, (char) ('A' + n % 26)); n /= 26; } return sb.toString(); }

    /** Thoát XML và loại ký tự điều khiển không hợp lệ (XML 1.0 không cho phép). */
    static String esc(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        s.codePoints().forEach(cp -> {
            if (cp == '&') sb.append("&amp;"); else if (cp == '<') sb.append("&lt;"); else if (cp == '>') sb.append("&gt;"); else if (cp == '"') sb.append("&quot;");
            else if (cp == 0x9 || cp == 0xA || cp == 0xD || (cp >= 0x20 && cp <= 0xD7FF) || (cp >= 0xE000 && cp <= 0xFFFD) || (cp >= 0x10000 && cp <= 0x10FFFF)) sb.appendCodePoint(cp);
        });
        return sb.toString();
    }

    private String contentTypes() {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 1; i <= sheets.size(); i++) sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i).append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        return sb.append("</Types>").toString();
    }
    private String workbook() {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>");
        for (int i = 0; i < sheets.size(); i++) sb.append("<sheet name=\"").append(esc(sheetName(sheets.get(i).title, i))).append("\" sheetId=\"").append(i + 1).append("\" r:id=\"rId").append(i + 1).append("\"/>");
        return sb.append("</sheets></workbook>").toString();
    }
    private String workbookRels() {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 1; i <= sheets.size(); i++) sb.append("<Relationship Id=\"rId").append(i).append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet").append(i).append(".xml\"/>");
        return sb.append("<Relationship Id=\"rId").append(sheets.size() + 1).append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>").toString();
    }
    /** Tên sheet: tối đa 31 ký tự, không chứa \ / ? * [ ] : */
    static String sheetName(String title, int idx) {
        String n = title == null ? "" : title.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        if (n.isEmpty()) n = "Sheet" + (idx + 1);
        return n.length() > 31 ? n.substring(0, 31) : n;
    }
    private static void put(ZipOutputStream z, String name, String content) throws IOException {
        z.putNextEntry(new ZipEntry(name)); z.write(content.getBytes(StandardCharsets.UTF_8)); z.closeEntry();
    }
}
