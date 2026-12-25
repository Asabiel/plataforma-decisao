package com.plataformadecisao.controlplane.tenant.config;

import com.plataformadecisao.controlplane.tenant.application.service.TenantManagementService;
import com.plataformadecisao.controlplane.tenant.domain.port.out.TenantRepositoryPort;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TenantBeanConfig {

    @Bean
    TenantManagementService tenantManagementService(TenantRepositoryPort repository, Clock clock) {
        return new TenantManagementService(repository, clock);
    }
}
