package attendqr_api.core.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Bộ dựng PDF thuần JDK: khổ A4, một font TrueType nhúng (Identity-H) nên hiển thị và sao chép được tiếng Việt.
 * Hỗ trợ tiêu đề, đoạn văn tự xuống dòng, khối "nhãn: giá trị", bảng nhiều trang (lặp lại dòng đầu cột, số trang).
 * GHI CHÚ: nhúng NGUYÊN font (không cắt tập con) nên mỗi file ~0,4 MB sau nén.
 */
public final class PdfDocument {
    private static final float A4_W = 595.28f, A4_H = 841.89f, MARGIN = 36f;
    private final TtfFont font;
    private final boolean landscape;
    private final float pageW, pageH;
    private final List<StringBuilder> pages = new ArrayList<>();
    private StringBuilder cur;
    private float y;                       // vị trí con trỏ tính từ đỉnh trang
    private String footer = "";
    private final Set<Integer> usedCodePoints = new TreeSet<>();

    public PdfDocument(TtfFont font, boolean landscape) {
        this.font = font; this.landscape = landscape;
        this.pageW = landscape ? A4_H : A4_W; this.pageH = landscape ? A4_W : A4_H;
        newPage();
    }

    public PdfDocument footer(String text) { this.footer = text; return this; }
    private float usableW() { return pageW - 2 * MARGIN; }
    private void newPage() { cur = new StringBuilder(); pages.add(cur); y = MARGIN; }
    private void ensure(float h) { if (y + h > pageH - MARGIN - 14) newPage(); }

    // ---- khối nội dung -----------------------------------------------------------------------
    public PdfDocument heading(String text, float size) {
        ensure(size * 1.6f);
        text(MARGIN, y + size, text, size, 0f);
        y += size * 1.5f;
        return this;
    }
    public PdfDocument paragraph(String text, float size, float gray) {
        for (String line : wrap(text, usableW(), size)) { ensure(size * 1.4f); text(MARGIN, y + size, line, size, gray); y += size * 1.4f; }
        return this;
    }
    public PdfDocument spacer(float h) { y += h; return this; }
    /** Khối nhãn: giá trị trên hai cột, không viền. */
    public PdfDocument keyValues(List<String[]> pairs, float size) {
        float labelW = usableW() * 0.32f;
        for (String[] kv : pairs) {
            List<String> v = wrap(kv[1], usableW() - labelW, size);
            ensure(size * 1.5f * Math.max(1, v.size()));
            text(MARGIN, y + size, kv[0], size, 0.35f);
            for (String line : v) { text(MARGIN + labelW, y + size, line, size, 0f); y += size * 1.5f; }
            if (v.isEmpty()) y += size * 1.5f;
        }
        return this;
    }

    public PdfDocument table(ReportTable t, float size) {
        float sum = (float) t.columns.stream().mapToDouble(ReportTable.Column::weight).sum();
        float[] w = new float[t.columns.size()];
        for (int i = 0; i < w.length; i++) w[i] = (float) t.columns.get(i).weight() / sum * usableW();
        float pad = 3f, lh = size * 1.25f;
        drawRow(t, w, headerCells(t), size, pad, lh, true, false, null);
        for (List<Object> r : t.rows) drawRow(t, w, r, size, pad, lh, false, false, t);
        if (t.totals != null) drawRow(t, w, t.totals, size, pad, lh, false, true, t);
        for (String n : t.notes) { y += 4; paragraph(n, size - 0.5f, 0.4f); }
        return this;
    }
    private List<Object> headerCells(ReportTable t) { List<Object> h = new ArrayList<>(); t.columns.forEach(c -> h.add(c.header())); return h; }

    private void drawRow(ReportTable t, float[] w, List<Object> cells, float size, float pad, float lh, boolean header, boolean totals, ReportTable fmtFrom) {
        List<List<String>> lines = new ArrayList<>();
        int maxLines = 1;
        for (int c = 0; c < w.length; c++) {
            String s = header ? String.valueOf(cells.get(c)) : ReportTable.format(cells.get(c), t.columns.get(c).kind());
            List<String> l = wrap(s, w[c] - 2 * pad, size);
            if (l.isEmpty()) l = List.of("");
            lines.add(l); maxLines = Math.max(maxLines, l.size());
        }
        float h = maxLines * lh + 2 * pad;
        if (y + h > pageH - MARGIN - 14) { newPage(); if (!header) drawRow(t, w, headerCells(t), size, pad, lh, true, false, null); }
        float x = MARGIN;
        for (int c = 0; c < w.length; c++) {
            if (header || totals) fill(x, y, w[c], h, 0.90f);
            rect(x, y, w[c], h);
            ReportTable.Kind k = t.columns.get(c).kind();
            boolean right = !header && (k == ReportTable.Kind.INT || k == ReportTable.Kind.MONEY || k == ReportTable.Kind.DECIMAL);
            boolean center = header || k == ReportTable.Kind.CENTER;
            float ty = y + pad + size;
            for (String line : lines.get(c)) {
                float tw = width(line, size);
                float tx = right ? x + w[c] - pad - tw : center ? x + (w[c] - tw) / 2 : x + pad;
                text(tx, ty, line, size, 0f);
                ty += lh;
            }
            x += w[c];
        }
        y += h;
    }

    // ---- nguyên liệu vẽ ----------------------------------------------------------------------
    private void text(float x, float yFromTop, String s, float size, float gray) {
        if (s.isEmpty()) return;
        cur.append("BT ").append(num(gray)).append(" g /F1 ").append(num(size)).append(" Tf 1 0 0 1 ").append(num(x)).append(' ').append(num(pageH - yFromTop)).append(" Tm <");
        s.codePoints().forEach(cp -> { if (cp >= 0x20) { usedCodePoints.add(cp); cur.append(String.format("%04X", font.glyph(cp))); } });
        cur.append("> Tj ET\n");
    }
    private void fill(float x, float yTop, float w, float h, float gray) { cur.append(num(gray)).append(" g ").append(num(x)).append(' ').append(num(pageH - yTop - h)).append(' ').append(num(w)).append(' ').append(num(h)).append(" re f\n"); }
    private void rect(float x, float yTop, float w, float h) { cur.append("0.7 G 0.5 w ").append(num(x)).append(' ').append(num(pageH - yTop - h)).append(' ').append(num(w)).append(' ').append(num(h)).append(" re S\n"); }
    private static String num(float f) { return String.format(Locale.ROOT, "%.2f", f); }

    float width(String s, float size) {
        int[] total = {0};
        s.codePoints().forEach(cp -> { if (cp >= 0x20) total[0] += font.width1000(font.glyph(cp)); });
        return total[0] * size / 1000f;
    }

    /** Xuống dòng theo từ; từ dài hơn ô thì cắt cứng. Giữ nguyên ký tự xuống dòng \n của người dùng. */
    List<String> wrap(String text, float maxW, float size) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        for (String para : text.replace("\r", "").split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String cand = line.length() == 0 ? word : line + " " + word;
                if (width(cand, size) <= maxW) { line = new StringBuilder(cand); continue; }
                if (line.length() > 0) { out.add(line.toString()); line = new StringBuilder(); }
                StringBuilder chunk = new StringBuilder();
                for (int cp : word.codePoints().toArray()) {
                    if (width(chunk.toString() + new String(Character.toChars(cp)), size) > maxW && chunk.length() > 0) { out.add(chunk.toString()); chunk = new StringBuilder(); }
                    chunk.appendCodePoint(cp);
                }
                line = chunk;
            }
            out.add(line.toString());
        }
        return out;
    }

    // ---- xuất file ---------------------------------------------------------------------------
    public byte[] toBytes() {
        try {
            int n = pages.size();
            for (int i = 0; i < n; i++) {   // chân trang đánh số "Trang i/n"
                StringBuilder p = pages.get(i);
                String f = (footer.isEmpty() ? "" : footer + "  ·  ") + "Trang " + (i + 1) + "/" + n;
                cur = p; text(MARGIN, pageH - MARGIN + 4, f, 8f, 0.45f);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            List<Integer> offsets = new ArrayList<>();
            write(out, "%PDF-1.5\n%\u00e2\u00e3\u00cf\u00d3\n");
            int fontObj = 3, pagesObj = 2, firstPageObj = 8;
            StringBuilder kids = new StringBuilder();
            for (int i = 0; i < n; i++) kids.append(firstPageObj + 2 * i).append(" 0 R ");
            obj(out, offsets, 1, "<< /Type /Catalog /Pages 2 0 R >>");
            obj(out, offsets, 2, "<< /Type /Pages /Kids [" + kids + "] /Count " + n + " >>");
            obj(out, offsets, fontObj, "<< /Type /Font /Subtype /Type0 /BaseFont /DejaVuSans /Encoding /Identity-H /DescendantFonts [4 0 R] /ToUnicode 7 0 R >>");
            obj(out, offsets, 4, "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /DejaVuSans /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> /FontDescriptor 5 0 R /CIDToGIDMap /Identity /DW 600 /W [" + widths() + "] >>");
            obj(out, offsets, 5, "<< /Type /FontDescriptor /FontName /DejaVuSans /Flags 32 /FontBBox [" + font.scale1000(font.xMin) + " " + font.scale1000(font.yMin) + " " + font.scale1000(font.xMax) + " " + font.scale1000(font.yMax)
                    + "] /ItalicAngle 0 /Ascent " + font.scale1000(font.ascent) + " /Descent " + font.scale1000(font.descent) + " /CapHeight " + font.scale1000(font.ascent) + " /StemV 80 /FontFile2 6 0 R >>");
            stream(out, offsets, 6, "/Length1 " + font.raw().length, font.raw());
            stream(out, offsets, 7, "", toUnicode().getBytes(StandardCharsets.US_ASCII));
            for (int i = 0; i < n; i++) {
                int pageObj = firstPageObj + 2 * i, contentObj = pageObj + 1;
                obj(out, offsets, pageObj, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + num(pageW) + " " + num(pageH) + "] /Resources << /Font << /F1 3 0 R >> >> /Contents " + contentObj + " 0 R >>");
                stream(out, offsets, contentObj, "", pages.get(i).toString().getBytes(StandardCharsets.ISO_8859_1));
            }
            int xref = out.size();
            int count = offsets.size() + 1;
            write(out, "xref\n0 " + count + "\n0000000000 65535 f \n");
            for (int off : offsets) write(out, String.format("%010d 00000 n \n", off));
            write(out, "trailer\n<< /Size " + count + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
            return out.toByteArray();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** Mảng /W: chỉ khai báo độ rộng cho glyph đã dùng. */
    private String widths() {
        TreeMap<Integer, Integer> w = new TreeMap<>();
        for (int cp : usedCodePoints) { int g = font.glyph(cp); w.put(g, font.width1000(g)); }
        w.put(0, font.width1000(0));
        StringBuilder sb = new StringBuilder();
        w.forEach((g, width) -> sb.append(g).append(" [").append(width).append("] "));
        return sb.toString();
    }

    private String toUnicode() {
        StringBuilder sb = new StringBuilder("/CIDInit /ProcSet findresource begin 12 dict begin begincmap /CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def /CMapName /Adobe-Identity-UCS def /CMapType 2 def\n1 begincodespacerange <0000> <FFFF> endcodespacerange\n");
        List<int[]> map = new ArrayList<>();
        for (int cp : usedCodePoints) map.add(new int[]{font.glyph(cp), cp});
        for (int i = 0; i < map.size(); i += 100) {
            List<int[]> chunk = map.subList(i, Math.min(map.size(), i + 100));
            sb.append(chunk.size()).append(" beginbfchar\n");
            for (int[] m : chunk) sb.append(String.format("<%04X> <%s>\n", m[0], utf16hex(m[1])));
            sb.append("endbfchar\n");
        }
        return sb.append("endcmap CMapName currentdict /CMap defineresource pop end end").toString();
    }
    private static String utf16hex(int cp) {
        StringBuilder sb = new StringBuilder();
        for (char c : Character.toChars(cp)) sb.append(String.format("%04X", (int) c));
        return sb.toString();
    }

    private static void obj(ByteArrayOutputStream out, List<Integer> offs, int id, String body) throws IOException {
        while (offs.size() < id - 1) offs.add(0);
        offs.add(out.size());
        write(out, id + " 0 obj\n" + body + "\nendobj\n");
    }
    private static void stream(ByteArrayOutputStream out, List<Integer> offs, int id, String extraDict, byte[] raw) throws IOException {
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        try (DeflaterOutputStream d = new DeflaterOutputStream(z, new Deflater(Deflater.BEST_COMPRESSION))) { d.write(raw); }
        byte[] comp = z.toByteArray();
        while (offs.size() < id - 1) offs.add(0);
        offs.add(out.size());
        write(out, id + " 0 obj\n<< /Length " + comp.length + " /Filter /FlateDecode " + extraDict + " >>\nstream\n");
        out.write(comp);
        write(out, "\nendstream\nendobj\n");
    }
    private static void write(ByteArrayOutputStream out, String s) throws IOException { out.write(s.getBytes(StandardCharsets.ISO_8859_1)); }
}
