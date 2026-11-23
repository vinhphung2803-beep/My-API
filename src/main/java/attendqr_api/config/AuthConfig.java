package attendqr_api.config;

import attendqr_api.core.AccessRules;
import attendqr_api.core.TokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

@Configuration
public class AuthConfig {
    private static final Logger log = LoggerFactory.getLogger(AuthConfig.class);

    @Bean
    public TokenService tokenService(@Value("${auth.secret:}") String secret,
                                     @Value("${auth.token-ttl-hours:12}") long ttlHours) {
        byte[] key;
        if (secret == null || secret.length() < 16) {
            key = new byte[32];
            new SecureRandom().nextBytes(key);
            log.warn("AUTH_SECRET chưa đặt (hoặc < 16 ký tự): dùng khóa ngẫu nhiên, mọi token sẽ mất hiệu lực khi khởi động lại.");
        } else {
            key = secret.getBytes(StandardCharsets.UTF_8);
        }
        return new TokenService(key, ttlHours * 3600);
    }

    @Bean
    public AccessRules accessRules(@Value("${auth.protect-legacy:true}") boolean protectLegacy) {
        return new AccessRules(protectLegacy);
    }
}
