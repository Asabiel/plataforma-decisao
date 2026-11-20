package com.plataformadecisao.controlplane.engine.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configuração de CORS para desenvolvimento local com o Portal Angular.
 */
@Configuration
@Profile("local")
public class LocalCorsConfig implements WebMvcConfigurer {

    private final List<String> allowedOrigins;

    public LocalCorsConfig(
        @Value("${app.cors.allowed-origins:http://localhost:4200}") List<String> allowedOrigins
    ) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
            .allowedOrigins(allowedOrigins.toArray(String[]::new))
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            .allowedHeaders("*")
            .exposedHeaders("Location", "X-Correlation-Id");
    }
}
