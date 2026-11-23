package attendqr_api.service;

import attendqr_api.core.PasswordHasher;
import attendqr_api.core.Role;
import attendqr_api.entity.UserAccount;
import attendqr_api.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/** Lần chạy đầu (chưa có tài khoản nào) tạo ADMIN. Mật khẩu lấy từ AUTH_BOOTSTRAP_PASSWORD, nếu trống thì sinh ngẫu nhiên và in ra log MỘT lần. */
@Component
public class BootstrapAdmin implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(BootstrapAdmin.class);
    private final UserAccountRepository accounts;
    private final String username, password;

    public BootstrapAdmin(UserAccountRepository accounts,
                          @Value("${auth.bootstrap-admin-username:admin}") String username,
                          @Value("${auth.bootstrap-admin-password:}") String password) {
        this.accounts = accounts; this.username = username; this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (accounts.count() > 0) return;
        boolean generated = password == null || password.length() < 8;
        String pwd = generated ? randomPassword() : password;
        UserAccount a = new UserAccount();
        a.setUsername(username.trim());
        a.setPasswordHash(PasswordHasher.hash(pwd));
        a.setRole(Role.ADMIN.name());
        a.setActive(true);
        a.setCreatedAt(OffsetDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));
        accounts.save(a);
        log.warn("Đã tạo tài khoản ADMIN ban đầu '{}'.{}", a.getUsername(), generated ? " Mật khẩu sinh ngẫu nhiên (chỉ hiện lần này): " + pwd : "");
    }

    private static String randomPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 14; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }
}
