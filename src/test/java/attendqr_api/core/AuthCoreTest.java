package attendqr_api.core;

import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class AuthCoreTest {
    private static final byte[] SECRET = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);
    private static final Instant T0 = Instant.parse("2026-11-21T00:00:00Z");

    @Test void passwordHashVerifiesCorrectAndRejectsWrong() {
        String h = PasswordHasher.hash("Mật khẩu 123!");
        assertTrue(PasswordHasher.verify("Mật khẩu 123!", h));
        assertFalse(PasswordHasher.verify("mật khẩu 123!", h));
        assertFalse(PasswordHasher.verify("", h));
    }
    @Test void samePasswordGivesDifferentHashes() {
        assertNotEquals(PasswordHasher.hash("abc12345"), PasswordHasher.hash("abc12345"));
    }
    @Test void malformedStoredHashIsRejectedNotThrown() {
        assertFalse(PasswordHasher.verify("x", "khong-phai-hash"));
        assertFalse(PasswordHasher.verify("x", "pbkdf2$abc$!!$!!"));
        assertFalse(PasswordHasher.verify(null, "pbkdf2$1$a$b"));
    }

    @Test void tokenRoundTrip() {
        TokenService t = new TokenService(SECRET, 3600);
        assertEquals(42, t.verify(t.issue(42, T0), T0.plusSeconds(10)).getAsInt());
    }
    @Test void tokenExpires() {
        TokenService t = new TokenService(SECRET, 3600);
        String tok = t.issue(7, T0);
        assertTrue(t.verify(tok, T0.plusSeconds(3600)).isPresent());      // đúng hạn chót vẫn hợp lệ
        assertFalse(t.verify(tok, T0.plusSeconds(3601)).isPresent());
    }
    @Test void tamperedOrForeignTokensRejected() {
        TokenService t = new TokenService(SECRET, 3600);
        String tok = t.issue(7, T0);
        String[] parts = tok.split("\\.");
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("v1|1|" + (T0.getEpochSecond() + 99999)).getBytes(StandardCharsets.UTF_8));
        assertFalse(t.verify(forgedPayload + "." + parts[1], T0).isPresent());     // đổi payload giữ chữ ký
        assertFalse(t.verify(parts[0] + ".AAAA", T0).isPresent());
        TokenService other = new TokenService("another-secret-another-secret!!".getBytes(StandardCharsets.UTF_8), 3600);
        assertFalse(other.verify(tok, T0).isPresent());                             // khác khóa
        for (String junk : new String[]{null, "", ".", "abc", "a.b.c", "....", "%%%.%%%"}) assertFalse(t.verify(junk, T0).isPresent());
    }
    @Test void shortSecretRejected() {
        assertThrows(IllegalArgumentException.class, () -> new TokenService("short".getBytes(StandardCharsets.UTF_8), 60));
    }

    @Test void roleParse() {
        assertEquals(Role.HR, Role.parse(" hr "));
        assertThrows(IllegalArgumentException.class, () -> Role.parse("boss"));
        assertThrows(IllegalArgumentException.class, () -> Role.parse(null));
    }
}
