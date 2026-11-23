package attendqr_api.core;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.OptionalInt;

/** Token đăng nhập ký HMAC-SHA256: base64url("v1|accountId|expEpochSec") + "." + base64url(chữ ký). Vai trò KHÔNG nằm trong token. */
public final class TokenService {
    private final byte[] secret;
    private final long ttlSeconds;

    public TokenService(byte[] secret, long ttlSeconds) {
        if (secret == null || secret.length < 16) throw new IllegalArgumentException("Khóa ký token phải dài ít nhất 16 byte.");
        this.secret = secret.clone();
        this.ttlSeconds = ttlSeconds;
    }

    public String issue(int accountId, Instant now) {
        String payload = b64(("v1|" + accountId + "|" + (now.getEpochSecond() + ttlSeconds)).getBytes(StandardCharsets.UTF_8));
        return payload + "." + b64(hmac(payload));
    }

    /** Trả về accountId nếu token hợp lệ và chưa hết hạn; ngược lại rỗng. */
    public OptionalInt verify(String token, Instant now) {
        if (token == null) return OptionalInt.empty();
        int dot = token.indexOf('.');
        if (dot <= 0 || dot == token.length() - 1) return OptionalInt.empty();
        String payload = token.substring(0, dot);
        try {
            byte[] given = Base64.getUrlDecoder().decode(token.substring(dot + 1));
            if (!MessageDigest.isEqual(given, hmac(payload))) return OptionalInt.empty();
            String[] f = new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8).split("\\|");
            if (f.length != 3 || !f[0].equals("v1") || Long.parseLong(f[2]) < now.getEpochSecond()) return OptionalInt.empty();
            return OptionalInt.of(Integer.parseInt(f[1]));
        } catch (IllegalArgumentException e) { return OptionalInt.empty(); }
    }

    public long ttlSeconds() { return ttlSeconds; }

    private byte[] hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    private static String b64(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
}
