package attendqr_api.service;

import attendqr_api.core.PasswordHasher;
import attendqr_api.core.Role;
import attendqr_api.core.TokenService;
import attendqr_api.entity.UserAccount;
import attendqr_api.repository.UserAccountRepository;
import attendqr_api.security.AuthPrincipal;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.OptionalInt;

@Service
public class AuthService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    /** Băm giả để thời gian phản hồi khi sai tên đăng nhập gần giống khi sai mật khẩu. */
    private static final String DUMMY_HASH = PasswordHasher.hash("khong-ai-biet-mat-khau-nay");

    public record LoginResult(String token, long expiresInSeconds, AuthPrincipal user) { }

    private final UserAccountRepository accounts;
    private final TokenService tokens;

    public AuthService(UserAccountRepository accounts, TokenService tokens) { this.accounts = accounts; this.tokens = tokens; }

    /** Trả rỗng khi sai thông tin hoặc tài khoản bị khóa (không phân biệt, tránh lộ tên đăng nhập tồn tại). */
    public Optional<LoginResult> login(String username, String password) {
        Optional<UserAccount> found = username == null ? Optional.empty() : accounts.findByUsernameIgnoreCase(username.trim());
        boolean ok = PasswordHasher.verify(password, found.map(UserAccount::getPasswordHash).orElse(DUMMY_HASH));
        if (found.isEmpty() || !ok || !Boolean.TRUE.equals(found.get().getActive())) return Optional.empty();
        UserAccount acc = found.get();
        acc.setLastLoginAt(OffsetDateTime.now(ZONE));
        accounts.save(acc);
        return Optional.of(new LoginResult(tokens.issue(acc.getId(), Instant.now()), tokens.ttlSeconds(), toPrincipal(acc)));
    }

    /** Xác thực token và nạp lại tài khoản từ DB (tài khoản bị khóa/xóa quyền thì token cũ vô hiệu ngay). */
    public Optional<AuthPrincipal> authenticate(String token) {
        OptionalInt id = tokens.verify(token, Instant.now());
        if (id.isEmpty()) return Optional.empty();
        return accounts.findById(id.getAsInt()).filter(a -> Boolean.TRUE.equals(a.getActive())).map(AuthService::toPrincipal);
    }

    public static AuthPrincipal toPrincipal(UserAccount a) {
        return new AuthPrincipal(a.getId(), a.getUsername(), Role.parse(a.getRole()), a.getEmployeeId());
    }
}
