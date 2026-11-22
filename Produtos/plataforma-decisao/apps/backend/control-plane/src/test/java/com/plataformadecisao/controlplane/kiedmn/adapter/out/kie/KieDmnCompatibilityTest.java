package com.plataformadecisao.controlplane.kiedmn.adapter.out.kie;

import static org.assertj.core.api.Assertions.assertThat;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnRuntimeStatus;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class KieDmnCompatibilityTest {

    @Test
    void deveCompilarEAvaliarModeloDmnEmJava25SemConflitos() {
        KieDmnRuntimeProbeAdapter adapter = new KieDmnRuntimeProbeAdapter();

        KieDmnRuntimeStatus result = adapter.verifyCompatibility();
        KieDmnRuntimeStatus cached = adapter.verifyCompatibility();

        assertThat(result.ready()).as(result.message()).isTrue();
        assertThat(result.kieVersion()).isNotBlank();
        assertThat(cached).isSameAs(result);
        assertThat(adapter.evaluateProbeScore(820)).isEqualTo("APROVADO");
        assertThat(adapter.evaluateProbeScore(500)).isEqualTo("REPROVADO");
        assertThat(adapter.evaluateProbeScore(700)).isEqualTo("APROVADO");
    }

    @Test
    void deveManterCoexistenciaComJackson3DaStackSpringBoot4() {
        KieDmnRuntimeProbeAdapter adapter = new KieDmnRuntimeProbeAdapter();
        ObjectMapper jackson3 = new ObjectMapper();

        KieDmnRuntimeStatus result = adapter.verifyCompatibility();
        String json = jackson3.writeValueAsString(result);

        assertThat(result.ready()).isTrue();
        assertThat(json).contains("\"ready\":true");
    }
}
