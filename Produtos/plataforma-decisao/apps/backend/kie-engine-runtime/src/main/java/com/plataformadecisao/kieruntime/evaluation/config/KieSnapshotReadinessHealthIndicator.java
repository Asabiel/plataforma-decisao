package com.plataformadecisao.kieruntime.evaluation.config;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Readiness probe dedicada do runtime KIE DMN (RN-018): só libera tráfego quando há snapshot compilado
 * em memória ou quando {@code app.readiness.require-snapshot=false} e o bootstrap inicial já concluiu.
 */
@Component("snapshotReadiness")
public class KieSnapshotReadinessHealthIndicator implements HealthIndicator {

    private final GetKieRuntimeInfoUseCase getInfoUseCase;
    private final KieRuntimeStartupBootstrap startupBootstrap;
    private final boolean requireSnapshot;

    public KieSnapshotReadinessHealthIndicator(
        GetKieRuntimeInfoUseCase getInfoUseCase,
        KieRuntimeStartupBootstrap startupBootstrap,
        @Value("${app.readiness.require-snapshot:false}") boolean requireSnapshot
    ) {
        this.getInfoUseCase = getInfoUseCase;
        this.startupBootstrap = startupBootstrap;
        this.requireSnapshot = requireSnapshot;
    }

    @Override
    public Health health() {
        KieRuntimeState state = getInfoUseCase.getInfo();
        boolean bootstrapDone = startupBootstrap.isBootstrapCompleted();
        boolean ready = state.snapshotLoaded() || (!requireSnapshot && bootstrapDone);

        Health.Builder builder = ready ? Health.up() : Health.outOfService();
        return builder
            .withDetail("engineKey", state.engineKey().value())
            .withDetail("engineType", state.engineType())
            .withDetail("instanceId", state.instanceId())
            .withDetail("snapshotLoaded", state.snapshotLoaded())
            .withDetail("bootstrapCompleted", bootstrapDone)
            .withDetail("requireSnapshot", requireSnapshot)
            .build();
    }
}
