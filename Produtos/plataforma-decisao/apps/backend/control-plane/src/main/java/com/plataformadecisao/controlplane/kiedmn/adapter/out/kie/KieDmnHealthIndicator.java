package com.plataformadecisao.controlplane.kiedmn.adapter.out.kie;

import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnRuntimeStatus;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnRuntimeProbePort;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Indicador Actuator {@code kieDmn} para observabilidade contínua da compatibilidade
 * do runtime Apache KIE DMN embarcado no Control Plane.
 */
@Component("kieDmn")
public class KieDmnHealthIndicator implements HealthIndicator {

    private final KieDmnRuntimeProbePort probePort;

    public KieDmnHealthIndicator(KieDmnRuntimeProbePort probePort) {
        this.probePort = probePort;
    }

    @Override
    public Health health() {
        KieDmnRuntimeStatus status = probePort.verifyCompatibility();
        Health.Builder builder = status.ready() ? Health.up() : Health.down();
        return builder
            .withDetail("engineType", EngineType.APACHE_KIE_DMN.name())
            .withDetail("kieVersion", status.kieVersion())
            .withDetail("message", status.message())
            .build();
    }
}
