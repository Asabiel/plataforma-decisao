package com.plataformadecisao.controlplane.kiedmn.adapter.out.kie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnRuntimeStatus;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnRuntimeProbePort;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

class KieDmnHealthIndicatorTest {

    @Test
    void deveReportarUpComDetalhesQuandoProbeEstiverPronto() {
        KieDmnRuntimeProbePort probePort = mock(KieDmnRuntimeProbePort.class);
        when(probePort.verifyCompatibility())
            .thenReturn(new KieDmnRuntimeStatus(true, "10.2.0", "Operacional"));

        Health health = new KieDmnHealthIndicator(probePort).health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails())
            .containsEntry("engineType", "APACHE_KIE_DMN")
            .containsEntry("kieVersion", "10.2.0")
            .containsEntry("message", "Operacional");
    }

    @Test
    void deveReportarDownQuandoProbeFalhar() {
        KieDmnRuntimeProbePort probePort = mock(KieDmnRuntimeProbePort.class);
        when(probePort.verifyCompatibility())
            .thenReturn(new KieDmnRuntimeStatus(false, "10.2.0", "Erro ao carregar DMN"));

        Health health = new KieDmnHealthIndicator(probePort).health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails())
            .containsEntry("engineType", "APACHE_KIE_DMN")
            .containsEntry("message", "Erro ao carregar DMN");
    }
}
