package attendqr_api.config;

import attendqr_api.security.AuthInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final AuthInterceptor interceptor;
    private final String[] origins;

    public WebConfig(AuthInterceptor interceptor,
                     @Value("${cors.allowed-origins:https://vinhphung2803-beep.github.io,http://localhost:5500,http://127.0.0.1:5500,http://localhost:8080}") String origins) {
        this.interceptor = interceptor;
        this.origins = origins.split("\\s*,\\s*");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/api/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**").allowedOrigins(origins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*").exposedHeaders("Content-Disposition");
    }
}
