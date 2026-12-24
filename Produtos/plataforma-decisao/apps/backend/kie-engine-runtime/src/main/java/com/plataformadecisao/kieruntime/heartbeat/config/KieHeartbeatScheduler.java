package com.plataformadecisao.kieruntime.heartbeat.config;

import com.plataformadecisao.kieruntime.heartbeat.domain.port.in.EmitKieHeartbeatUseCase;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Agendador periódico de emissão de heartbeats do {@code kie-engine-runtime}.
 */
@Component
@ConditionalOnProperty(name = "app.heartbeat.enabled", havingValue = "true", matchIfMissing = true)
public class KieHeartbeatScheduler {

    private final EmitKieHeartbeatUseCase emitHeartbeatUseCase;

    public KieHeartbeatScheduler(EmitKieHeartbeatUseCase emitHeartbeatUseCase) {
        this.emitHeartbeatUseCase = emitHeartbeatUseCase;
    }

    @Scheduled(
        initialDelayString = "${app.heartbeat.initial-delay-ms:1000}",
        fixedDelayString = "${app.heartbeat.interval-ms:10000}"
    )
    public void emitScheduledHeartbeat() {
        emitHeartbeatUseCase.emitCurrentState();
    }

    @PreDestroy
    public void onShutdown() {
        emitHeartbeatUseCase.emitShutdown();
    }
}
