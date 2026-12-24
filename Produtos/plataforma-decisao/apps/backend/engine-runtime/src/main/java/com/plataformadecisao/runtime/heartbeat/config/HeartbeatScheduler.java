package com.plataformadecisao.runtime.heartbeat.config;

import com.plataformadecisao.runtime.heartbeat.domain.port.in.EmitHeartbeatUseCase;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Agendador periódico de heartbeats para manter a instância como {@code ONLINE} no Control Plane.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.heartbeat", name = "enabled", havingValue = "true", matchIfMissing = true)
public class HeartbeatScheduler {

    private final EmitHeartbeatUseCase emitHeartbeatUseCase;

    public HeartbeatScheduler(EmitHeartbeatUseCase emitHeartbeatUseCase) {
        this.emitHeartbeatUseCase = emitHeartbeatUseCase;
    }

    @Scheduled(
        initialDelayString = "${app.heartbeat.initial-delay-ms:1000}",
        fixedDelayString = "${app.heartbeat.interval-ms:10000}"
    )
    public void scheduledHeartbeat() {
        emitHeartbeatUseCase.emit();
    }

    @PreDestroy
    public void onShutdown() {
        emitHeartbeatUseCase.emitShutdown();
    }
}
