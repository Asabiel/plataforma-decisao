package com.plataformadecisao.runtime.heartbeat.config;

import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExecutionRateTrackerPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.SnapshotActivatedHookPort;
import com.plataformadecisao.runtime.heartbeat.application.service.HeartbeatEmissionService;
import com.plataformadecisao.runtime.heartbeat.domain.port.in.EmitHeartbeatUseCase;
import com.plataformadecisao.runtime.heartbeat.domain.port.out.HeartbeatPublisherPort;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Composição dos beans do módulo de heartbeat e hook imediato pós hot-reload (US-006).
 */
@Configuration
public class HeartbeatBeanConfig {

    @Bean
    HeartbeatEmissionService heartbeatEmissionService(
        RuntimeIdentity runtimeIdentity,
        ActiveSnapshotStorePort snapshotStore,
        HeartbeatPublisherPort heartbeatPublisherPort,
        Clock systemClock,
        ExecutionRateTrackerPort executionRateTracker,
        @Value("${app.runtime.host-address:}") String configuredHostAddress,
        @Value("${app.runtime.node-name:}") String nodeName,
        @Value("${app.runtime.pod-namespace:}") String podNamespace
    ) {
        return new HeartbeatEmissionService(
            runtimeIdentity,
            snapshotStore,
            heartbeatPublisherPort,
            systemClock,
            resolveHostAddress(configuredHostAddress),
            executionRateTracker,
            nodeName,
            podNamespace
        );
    }

    @Bean
    @Primary
    SnapshotActivatedHookPort immediateHeartbeatOnReloadHook(EmitHeartbeatUseCase emitHeartbeatUseCase) {
        return activatedSnapshot -> emitHeartbeatUseCase.emit();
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
