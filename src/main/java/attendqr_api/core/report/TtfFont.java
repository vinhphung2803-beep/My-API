package attendqr_api.core.report;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/** Bộ đọc TrueType tối thiểu: cmap (format 4/12), độ rộng ký tự (hmtx), số liệu head/hhea. Đủ để nhúng font vào PDF. */
public final class TtfFont {
    private final byte[] data;
    private final ByteBuffer buf;
    private final Map<String, int[]> tables = new HashMap<>();   // tag -> {offset, length}
    private final Map<Integer, Integer> cmap = new HashMap<>();
    public final int unitsPerEm, numGlyphs, ascent, descent, xMin, yMin, xMax, yMax;
    private final int numHMetrics, hmtxOffset;

    public TtfFont(byte[] data) {
        this.data = data;
        this.buf = ByteBuffer.wrap(data);
        int numTables = u16(4);
        for (int i = 0; i < numTables; i++) {
            int rec = 12 + i * 16;
            tables.put(new String(data, rec, 4, java.nio.charset.StandardCharsets.US_ASCII), new int[]{(int) u32(rec + 8), (int) u32(rec + 12)});
        }
        for (String t : new String[]{"head", "hhea", "hmtx", "maxp", "cmap"}) if (!tables.containsKey(t)) throw new IllegalArgumentException("Font thiếu bảng " + t);
        int head = tables.get("head")[0], hhea = tables.get("hhea")[0];
        unitsPerEm = u16(head + 18);
        xMin = s16(head + 36); yMin = s16(head + 38); xMax = s16(head + 40); yMax = s16(head + 42);
        ascent = s16(hhea + 4); descent = s16(hhea + 6);
        numHMetrics = u16(hhea + 34);
        hmtxOffset = tables.get("hmtx")[0];
        numGlyphs = u16(tables.get("maxp")[0] + 4);
        readCmap(tables.get("cmap")[0]);
    }

    public static TtfFont load(String resource) {
        try (InputStream in = TtfFont.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("Không tìm thấy font " + resource);
            return new TtfFont(in.readAllBytes());
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    public byte[] raw() { return data; }
    public int glyph(int codePoint) { return cmap.getOrDefault(codePoint, 0); }
    public boolean has(int codePoint) { return cmap.containsKey(codePoint); }
    /** Độ rộng ký tự theo đơn vị 1/1000 em (chuẩn PDF). */
    public int width1000(int glyphId) {
        int idx = Math.min(glyphId, numHMetrics - 1);
        return Math.round(u16(hmtxOffset + idx * 4) * 1000f / unitsPerEm);
    }
    public int scale1000(int v) { return Math.round(v * 1000f / unitsPerEm); }

    private void readCmap(int off) {
        int n = u16(off + 2);
        int best = -1, bestScore = -1;
        for (int i = 0; i < n; i++) {
            int rec = off + 4 + i * 8, plat = u16(rec), enc = u16(rec + 2), sub = (int) u32(rec + 4);
            int fmt = u16(off + sub);
            int score = (plat == 3 && enc == 10 && fmt == 12) ? 4 : (plat == 3 && enc == 1 && fmt == 4) ? 3 : (plat == 0 && (fmt == 4 || fmt == 12)) ? 2 : -1;
            if (score > bestScore) { bestScore = score; best = off + sub; }
        }
        if (best < 0) throw new IllegalArgumentException("Font không có cmap Unicode hỗ trợ.");
        if (u16(best) == 12) {
            long groups = u32(best + 12);
            for (int g = 0; g < groups; g++) {
                int p = best + 16 + g * 12;
                long start = u32(p), end = u32(p + 4), gid = u32(p + 8);
                for (long c = start; c <= end && c - start < 70000; c++) cmap.put((int) c, (int) (gid + (c - start)));
            }
        } else {
            int segX2 = u16(best + 6), endCodes = best + 14, startCodes = endCodes + segX2 + 2, deltas = startCodes + segX2, rangeOffs = deltas + segX2;
            for (int s = 0; s < segX2 / 2; s++) {
                int end = u16(endCodes + s * 2), start = u16(startCodes + s * 2), delta = s16(deltas + s * 2), ro = u16(rangeOffs + s * 2);
                for (int c = start; c <= end && c != 0xFFFF; c++) {
                    int gid;
                    if (ro == 0) gid = (c + delta) & 0xFFFF;
                    else { int p = rangeOffs + s * 2 + ro + (c - start) * 2; gid = u16(p); if (gid != 0) gid = (gid + delta) & 0xFFFF; }
                    if (gid != 0) cmap.put(c, gid);
                }
            }
        }
    }
    private int u16(int p) { return buf.getShort(p) & 0xFFFF; }
    private int s16(int p) { return buf.getShort(p); }
    private long u32(int p) { return buf.getInt(p) & 0xFFFFFFFFL; }
}
