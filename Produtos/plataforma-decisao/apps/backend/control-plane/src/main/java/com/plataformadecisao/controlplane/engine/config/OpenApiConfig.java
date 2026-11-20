package com.plataformadecisao.controlplane.engine.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadados OpenAPI 3.1 da API do Control Plane.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI controlPlaneOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Plataforma Interna de Decisão — Control Plane API")
                .version("v1")
                .description("Portal único de parametrização, contratos, simulação e governança de motores isolados."));
    }
}
