package com.plataformadecisao.runtime.evaluation.config;

import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import com.plataformadecisao.runtime.evaluation.domain.port.in.GetRuntimeStateUseCase;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Health indicator customizado expondo {@code engineKey}, {@code instanceId}, {@code snapshotLoaded}
 * e {@code activeVersion} em {@code /actuator/health}, mantendo status UP mesmo antes da 1ª publicação (CA-01).
 */
@Component("runtime")
public class RuntimeHealthIndicator implements HealthIndicator {

    private final GetRuntimeStateUseCase getRuntimeStateUseCase;

    public RuntimeHealthIndicator(GetRuntimeStateUseCase getRuntimeStateUseCase) {
        this.getRuntimeStateUseCase = getRuntimeStateUseCase;
    }

    @Override
    public Health health() {
        RuntimeState state = getRuntimeStateUseCase.getState();
        Health.Builder builder = Health.up()
            .withDetail("engineKey", state.engineKey().value())
            .withDetail("instanceId", state.instanceId())
            .withDetail("snapshotLoaded", state.snapshotLoaded());
        if (state.activeVersion() != null) {
            builder.withDetail("activeVersion", state.activeVersion());
        }
        return builder.build();
    }
}
