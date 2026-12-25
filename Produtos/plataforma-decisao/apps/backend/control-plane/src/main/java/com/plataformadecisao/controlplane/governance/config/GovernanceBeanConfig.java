package com.plataformadecisao.controlplane.governance.config;

import com.plataformadecisao.controlplane.governance.application.service.ChangeRequestManagementService;
import com.plataformadecisao.controlplane.governance.domain.port.out.ChangeRequestExecutorPort;
import com.plataformadecisao.controlplane.governance.domain.port.out.ChangeRequestRepositoryPort;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GovernanceBeanConfig {

    @Bean
    ChangeRequestManagementService changeRequestManagementService(
        ChangeRequestRepositoryPort repository,
        ChangeRequestExecutorPort executor,
        ObjectProvider<Clock> clockProvider
    ) {
        return new ChangeRequestManagementService(
            repository,
            executor,
            clockProvider.getIfAvailable(Clock::systemUTC),
            () -> UUID.randomUUID().toString()
        );
    }
}
