package attendqr_api.core.report;

import org.junit.jupiter.api.Test;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;

class ReportWritersTest {
    static ReportTable sample(int rows) {
        ReportTable t = new ReportTable("Báo cáo thử", "Kỳ 2026-09");
        t.column("Mã", 1, ReportTable.Kind.TEXT).column("Tên", 2, ReportTable.Kind.TEXT).column("Ngày", 1, ReportTable.Kind.INT).column("Tiền", 1.5, ReportTable.Kind.MONEY);
        for (int i = 0; i < rows; i++) t.row("NV" + i, "Nguyễn Thị Ánh Tuyết " + i, i % 25, new BigDecimal("1234567.5"));
        return t;
    }
    static Map<String, String> unzip(byte[] xlsx) throws Exception {
        Map<String, String> out = new LinkedHashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) out.put(e.getName(), new String(z.readAllBytes(), StandardCharsets.UTF_8));
        }
        return out;
    }
    static void assertWellFormed(String xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance(); f.setNamespaceAware(true);
        f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    // ------------------------------------------------------------------ định dạng số
    @Test void moneyFormattingUsesDotsAndRoundsHalfUp() {
        assertEquals("1.234.568", ReportTable.format(new BigDecimal("1234567.5"), ReportTable.Kind.MONEY));
        assertEquals("999", ReportTable.format(999L, ReportTable.Kind.MONEY));
        assertEquals("1.000", ReportTable.format(1000, ReportTable.Kind.INT));
        assertEquals("-12.345", ReportTable.format(-12345, ReportTable.Kind.MONEY));
        assertEquals("0", ReportTable.format(0, ReportTable.Kind.MONEY));
        assertEquals("3,50", ReportTable.format(new BigDecimal("3.5"), ReportTable.Kind.DECIMAL));
        assertEquals("", ReportTable.format(null, ReportTable.Kind.MONEY));
        assertEquals("abc", ReportTable.format("abc", ReportTable.Kind.MONEY));
    }
    @Test void rowArityMismatchRejected() {
        assertThrows(IllegalArgumentException.class, () -> sample(0).row("chỉ một ô"));
        assertThrows(IllegalArgumentException.class, () -> sample(0).totals("a", "b"));
    }

    // ------------------------------------------------------------------ XLSX
    @Test void xlsxHasAllPartsAndEveryXmlIsWellFormed() throws Exception {
        Map<String, String> parts = unzip(new XlsxWriter().add(sample(5)).toBytes());
        for (String p : List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml")) {
            assertTrue(parts.containsKey(p), "thiếu " + p);
            assertWellFormed(parts.get(p));
        }
    }
    @Test void xlsxStoresNumbersAsNumbersAndTextAsInlineStrings() throws Exception {
        String sheet = unzip(new XlsxWriter().add(sample(2)).toBytes()).get("xl/worksheets/sheet1.xml");
        assertTrue(sheet.contains("<v>1234567.5</v>"));
        assertTrue(sheet.contains("t=\"inlineStr\""));
        assertTrue(sheet.contains("Nguyễn Thị Ánh Tuyết 0"));
        assertTrue(sheet.contains("<pane ySplit=\"3\""));            // đóng băng dòng tiêu đề
        assertTrue(sheet.contains("<autoFilter ref=\"A3:D5\"/>"));
    }
    @Test void xlsxEscapesXmlAndDropsInvalidControlCharacters() throws Exception {
        ReportTable t = new ReportTable("T", null).column("C", 1, ReportTable.Kind.TEXT);
        t.row("a & b < c > \"d\" \u0000\u0007\u001Bđ");
        String sheet = unzip(new XlsxWriter().add(t).toBytes()).get("xl/worksheets/sheet1.xml");
        assertWellFormed(sheet);
        assertTrue(sheet.contains("a &amp; b &lt; c &gt; &quot;d&quot; đ"));
    }
    @Test void xlsxFormulaLikeTextIsNeverAFormula() throws Exception {
        ReportTable t = new ReportTable("T", null).column("C", 1, ReportTable.Kind.TEXT);
        t.row("=HYPERLINK(\"http://x\")").row("+1+1").row("@SUM(1)");
        String sheet = unzip(new XlsxWriter().add(t).toBytes()).get("xl/worksheets/sheet1.xml");
        assertFalse(sheet.contains("<f>"));
        assertEquals(5, countOf(sheet, "t=\"inlineStr\""));            // tiêu đề + đầu cột + 3 ô dữ liệu, tất cả đều là chuỗi
    }
    @Test void xlsxSheetNamesAreSanitizedAndColumnLettersCorrect() {
        assertEquals("A", XlsxWriter.colName(1));
        assertEquals("Z", XlsxWriter.colName(26));
        assertEquals("AA", XlsxWriter.colName(27));
        assertEquals("AZ", XlsxWriter.colName(52));
        assertEquals("BA", XlsxWriter.colName(53));
        assertEquals("Lương 09 2026", XlsxWriter.sheetName("Lương 09/2026", 0));
        assertEquals("a b c d e f", XlsxWriter.sheetName("a\\b/c?d*e[f]:", 0).replaceAll("\\s+", " ").trim().substring(0, 11));
        assertEquals(31, XlsxWriter.sheetName("x".repeat(80), 0).length());
        assertEquals("Sheet3", XlsxWriter.sheetName("   ", 2));
    }
    @Test void xlsxMultipleSheetsAndTotalsAndEmptyTable() throws Exception {
        ReportTable a = sample(3).totals("", "Tổng", 6, new BigDecimal("3703702.5")), empty = new ReportTable("Trống", "không có dữ liệu").column("C", 1, ReportTable.Kind.TEXT);
        Map<String, String> parts = unzip(new XlsxWriter().add(a).add(empty).toBytes());
        assertTrue(parts.containsKey("xl/worksheets/sheet2.xml"));
        assertWellFormed(parts.get("xl/worksheets/sheet2.xml"));
        assertFalse(parts.get("xl/worksheets/sheet2.xml").contains("autoFilter"));        // bảng rỗng không có bộ lọc
        assertTrue(parts.get("xl/worksheets/sheet1.xml").contains("<v>3703702.5</v>"));
        assertThrows(IllegalStateException.class, () -> new XlsxWriter().toBytes());
    }

    // ------------------------------------------------------------------ Font & PDF
    @Test void fontCoversEveryVietnameseLetter() {
        TtfFont f = TtfFont.load("/core-fonts/DejaVuSans.ttf");
        String vn = "aàáảãạăằắẳẵặâầấẩẫậeèéẻẽẹêềếểễệiìíỉĩịoòóỏõọôồốổỗộơờớởỡợuùúủũụưừứửữựyỳýỷỹỵđ"
                + "AÀÁẢÃẠĂẰẮẲẴẶÂẦẤẨẪẬEÈÉẺẼẸÊỀẾỂỄỆIÌÍỈĨỊOÒÓỎÕỌÔỒỐỔỖỘƠỜỚỞỠỢUÙÚỦŨỤƯỪỨỬỮỰYỲÝỶỸỴĐ·–—₫";
        List<String> missing = new ArrayList<>();
        vn.codePoints().forEach(cp -> { if (!f.has(cp)) missing.add(new String(Character.toChars(cp))); });
        assertTrue(missing.isEmpty(), "font thiếu glyph: " + missing);
        assertEquals(2048, f.unitsPerEm);
        assertTrue(f.width1000(f.glyph('i')) < f.width1000(f.glyph('W')));
    }
    @Test void pdfStructureIsValidAndXrefOffsetsPointToObjects() {
        byte[] pdf = new PdfDocument(TtfFont.load("/core-fonts/DejaVuSans.ttf"), true).footer("AttendQR").heading("Tiêu đề", 14).table(sample(8), 8).toBytes();
        String s = new String(pdf, StandardCharsets.ISO_8859_1);
        assertTrue(s.startsWith("%PDF-1.5"));
        assertTrue(s.trim().endsWith("%%EOF"));
        Matcher sx = Pattern.compile("startxref\\n(\\d+)\\n").matcher(s);
        assertTrue(sx.find());
        int xrefPos = Integer.parseInt(sx.group(1));
        assertTrue(s.startsWith("xref\n", xrefPos));
        Matcher size = Pattern.compile("/Size (\\d+)").matcher(s);
        assertTrue(size.find());
        int n = Integer.parseInt(size.group(1));
        String[] lines = s.substring(xrefPos).split("\n");
        for (int i = 1; i < n; i++) {
            int off = Integer.parseInt(lines[2 + i].substring(0, 10));      // lines[0]=xref lines[1]="0 n" lines[2]=entry 0
            assertTrue(s.startsWith(i + " 0 obj", off), "offset của object " + i + " sai");
        }
    }
    @Test void pdfPagesGrowWithRowsAndHeaderRepeats() {
        TtfFont f = TtfFont.load("/core-fonts/DejaVuSans.ttf");
        String small = new String(new PdfDocument(f, true).table(sample(5), 8).toBytes(), StandardCharsets.ISO_8859_1);
        String big = new String(new PdfDocument(f, true).table(sample(150), 8).toBytes(), StandardCharsets.ISO_8859_1);
        assertEquals(1, countOf(small, "/Type /Page /"));
        assertTrue(countOf(big, "/Type /Page /") >= 4);
        assertTrue(big.contains("/Count " + countOf(big, "/Type /Page /")));
    }
    @Test void wrapKeepsNewlinesBreaksLongWordsAndRespectsWidth() {
        PdfDocument d = new PdfDocument(TtfFont.load("/core-fonts/DejaVuSans.ttf"), false);
        List<String> l = d.wrap("một hai\nba", 500, 10);
        assertEquals(List.of("một hai", "ba"), l);
        List<String> longWord = d.wrap("x".repeat(300), 100, 10);
        assertTrue(longWord.size() > 1);
        assertTrue(longWord.stream().allMatch(line -> d.width(line, 10) <= 100.01f));
        assertEquals("x".repeat(300), String.join("", longWord));          // không mất ký tự
        for (String line : d.wrap("Nguyễn Văn A đang làm việc tại công ty rất lâu năm và có nhiều đóng góp quan trọng", 120, 9))
            assertTrue(d.width(line, 9) <= 120.01f);
        assertTrue(d.wrap("", 100, 10).isEmpty());
    }
    @Test void pdfEmbedsFontAndToUnicode() {
        String s = new String(new PdfDocument(TtfFont.load("/core-fonts/DejaVuSans.ttf"), false).heading("Đặng Thị Hồng", 12).toBytes(), StandardCharsets.ISO_8859_1);
        assertTrue(s.contains("/FontFile2"));
        assertTrue(s.contains("/ToUnicode"));
        assertTrue(s.contains("/Identity-H"));
    }
    private static int countOf(String s, String sub) { int c = 0, i = 0; while ((i = s.indexOf(sub, i)) >= 0) { c++; i += sub.length(); } return c; }
}
