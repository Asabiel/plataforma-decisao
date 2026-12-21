package com.plataformadecisao.kieruntime.evaluation.config;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Health indicator customizado {@code kieRuntime} mantendo status {@code UP} mesmo antes da 1ª publicação (CA-01).
 */
@Component("kieRuntime")
public class KieRuntimeHealthIndicator implements HealthIndicator {

    private final GetKieRuntimeInfoUseCase getInfoUseCase;

    public KieRuntimeHealthIndicator(GetKieRuntimeInfoUseCase getInfoUseCase) {
        this.getInfoUseCase = getInfoUseCase;
    }

    @Override
    public Health health() {
        KieRuntimeState state = getInfoUseCase.getInfo();
        Health.Builder builder = Health.up()
            .withDetail("engineKey", state.engineKey().value())
            .withDetail("engineType", state.engineType())
            .withDetail("instanceId", state.instanceId())
            .withDetail("snapshotLoaded", state.snapshotLoaded());
        if (state.activeVersion() != null) {
            builder.withDetail("activeVersion", state.activeVersion())
                .withDetail("modelName", state.modelName())
                .withDetail("compilationTimeMs", state.compilationTimeMs());
        }
        return builder.build();
    }
}
