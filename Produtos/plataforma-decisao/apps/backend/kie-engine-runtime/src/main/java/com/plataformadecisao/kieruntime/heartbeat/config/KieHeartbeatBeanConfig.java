package com.plataformadecisao.kieruntime.heartbeat.config;

import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import com.plataformadecisao.kieruntime.heartbeat.application.service.KieHeartbeatEmissionService;
import com.plataformadecisao.kieruntime.heartbeat.domain.port.out.KieHeartbeatPublisherPort;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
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
        Clock systemClock
    ) {
        return new KieHeartbeatEmissionService(getRuntimeInfoUseCase, publisherPort, systemClock, resolveHostName());
    }

    private static String resolveHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException ex) {
            return "unknown-host";
        }
    }
}
