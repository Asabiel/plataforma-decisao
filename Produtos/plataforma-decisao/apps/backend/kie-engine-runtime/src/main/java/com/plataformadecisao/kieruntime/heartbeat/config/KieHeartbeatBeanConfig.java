package com.plataformadecisao.kieruntime.heartbeat.config;

import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import com.plataformadecisao.kieruntime.heartbeat.application.service.KieHeartbeatEmissionService;
import com.plataformadecisao.kieruntime.heartbeat.domain.port.out.KieHeartbeatPublisherPort;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Configuração Spring do módulo de heartbeat do {@code kie-engine-runtime}.
 */
@Configuration
@EnableScheduling
public class KieHeartbeatBeanConfig {

    @Bean
    KieHeartbeatEmissionService kieHeartbeatEmissionService(
        GetKieRuntimeInfoUseCase getRuntimeInfoUseCase,
        KieHeartbeatPublisherPort publisherPort,
        Clock systemClock,
        @Value("${app.runtime.host-address:}") String configuredHostAddress
    ) {
        return new KieHeartbeatEmissionService(
            getRuntimeInfoUseCase,
            publisherPort,
            systemClock,
            resolveHostAddress(configuredHostAddress)
        );
    }

    private static String resolveHostAddress(String configuredHostAddress) {
        if (configuredHostAddress != null && !configuredHostAddress.isBlank()) {
            return configuredHostAddress.trim();
        }
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException ex) {
            return null;
        }
    }
}
