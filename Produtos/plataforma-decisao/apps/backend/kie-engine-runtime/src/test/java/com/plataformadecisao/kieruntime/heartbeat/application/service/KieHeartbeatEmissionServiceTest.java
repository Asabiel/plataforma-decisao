package com.plataformadecisao.kieruntime.heartbeat.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import com.plataformadecisao.kieruntime.heartbeat.domain.model.KieRuntimeHeartbeat;
import com.plataformadecisao.kieruntime.heartbeat.domain.port.out.KieHeartbeatPublisherPort;
import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class KieHeartbeatEmissionServiceTest {

    @Test
    void deveEmitirHeartbeatComEstadoAtualETolerarFalhaDoBroker() {
        GetKieRuntimeInfoUseCase infoUseCase = mock(GetKieRuntimeInfoUseCase.class);
        KieHeartbeatPublisherPort publisher = mock(KieHeartbeatPublisherPort.class);
        Clock clock = Clock.fixed(KieRuntimeTestFixtures.NOW, ZoneOffset.UTC);

        when(infoUseCase.getInfo()).thenReturn(new KieRuntimeState(
            new EngineKey("credito-scorecard-dmn"),
            KieRuntimeIdentity.ENGINE_TYPE,
            "kie-credito-1",
            true,
            2,
            "sha",
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            3,
            120.5,
            KieRuntimeTestFixtures.NOW.minusSeconds(10),
            KieRuntimeTestFixtures.NOW.minusSeconds(60)
        ));

        KieHeartbeatEmissionService service = new KieHeartbeatEmissionService(infoUseCase, publisher, clock, "host-1");

        assertThat(service.emitCurrentState()).isTrue();
        ArgumentCaptor<KieRuntimeHeartbeat> captor = ArgumentCaptor.forClass(KieRuntimeHeartbeat.class);
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue().engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(captor.getValue().activeVersion()).isEqualTo(2);
        assertThat(captor.getValue().compilationTimeMs()).isEqualTo(120.5);

        doThrow(new RuntimeException("broker down")).when(publisher).publish(org.mockito.ArgumentMatchers.any());
        assertThat(service.emitCurrentState()).isFalse();
    }

    @Test
    void deveEmitirShutdownApenasUmaVezEPropagarExecucoesENodeName() {
        GetKieRuntimeInfoUseCase infoUseCase = mock(GetKieRuntimeInfoUseCase.class);
        KieHeartbeatPublisherPort publisher = mock(KieHeartbeatPublisherPort.class);
        Clock clock = Clock.fixed(KieRuntimeTestFixtures.NOW, ZoneOffset.UTC);

        when(infoUseCase.getInfo()).thenReturn(new KieRuntimeState(
            new EngineKey("credito-scorecard-dmn"),
            KieRuntimeIdentity.ENGINE_TYPE,
            "kie-credito-1",
            true,
            2,
            "sha",
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            3,
            120.5,
            KieRuntimeTestFixtures.NOW.minusSeconds(10),
            KieRuntimeTestFixtures.NOW.minusSeconds(60),
            55L,
            "k8s-node-1",
            "prod"
        ));

        KieHeartbeatEmissionService service = new KieHeartbeatEmissionService(infoUseCase, publisher, clock, "10.0.0.2");

        assertThat(service.emitShutdown()).isTrue();
        assertThat(service.emitShutdown()).isFalse();
        assertThat(service.emitCurrentState()).isFalse();

        ArgumentCaptor<KieRuntimeHeartbeat> captor = ArgumentCaptor.forClass(KieRuntimeHeartbeat.class);
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue().lifecycleState()).isEqualTo(KieRuntimeHeartbeat.LIFECYCLE_SHUTDOWN);
        assertThat(captor.getValue().executionsLastMinute()).isEqualTo(55L);
        assertThat(captor.getValue().nodeName()).isEqualTo("k8s-node-1");
        assertThat(captor.getValue().podNamespace()).isEqualTo("prod");
    }
}
