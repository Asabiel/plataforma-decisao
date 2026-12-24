package com.plataformadecisao.runtime.evaluation.config;

import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import com.plataformadecisao.runtime.evaluation.domain.port.in.GetRuntimeStateUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Readiness probe dedicada do runtime (RN-018): só libera tráfego quando há snapshot carregado
 * ou quando {@code app.readiness.require-snapshot=false} e o bootstrap inicial já concluiu.
 */
@Component("snapshotReadiness")
public class SnapshotReadinessHealthIndicator implements HealthIndicator {

    private final GetRuntimeStateUseCase getRuntimeStateUseCase;
    private final RuntimeStartupBootstrap startupBootstrap;
    private final boolean requireSnapshot;

    public SnapshotReadinessHealthIndicator(
        GetRuntimeStateUseCase getRuntimeStateUseCase,
        RuntimeStartupBootstrap startupBootstrap,
        @Value("${app.readiness.require-snapshot:false}") boolean requireSnapshot
    ) {
        this.getRuntimeStateUseCase = getRuntimeStateUseCase;
        this.startupBootstrap = startupBootstrap;
        this.requireSnapshot = requireSnapshot;
    }

    @Override
    public Health health() {
        RuntimeState state = getRuntimeStateUseCase.getState();
        boolean bootstrapDone = startupBootstrap.isBootstrapCompleted();
        boolean ready = state.snapshotLoaded() || (!requireSnapshot && bootstrapDone);

        Health.Builder builder = ready ? Health.up() : Health.outOfService();
        return builder
            .withDetail("engineKey", state.engineKey().value())
            .withDetail("instanceId", state.instanceId())
            .withDetail("snapshotLoaded", state.snapshotLoaded())
            .withDetail("bootstrapCompleted", bootstrapDone)
            .withDetail("requireSnapshot", requireSnapshot)
            .build();
    }
}
