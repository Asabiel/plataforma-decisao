package com.plataformadecisao.controlplane.topology.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.port.in.RecordHeartbeatUseCase.RecordHeartbeatCommand;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class HeartbeatIngestionServiceTest {

    private static final Instant STARTED = Instant.parse("2026-11-21T14:00:00Z");
    private static final Instant HB_AT = Instant.parse("2026-11-21T15:00:00Z");

    private RuntimeInstanceRepositoryPort repositoryPort;
    private HeartbeatIngestionService service;

    @BeforeEach
    void setUp() {
        this.repositoryPort = mock(RuntimeInstanceRepositoryPort.class);
        this.service = new HeartbeatIngestionService(repositoryPort);
    }

    @Test
    void shouldRecordValidHeartbeatsWithCompositeIdAndHandleStaleDiscard() {
        when(repositoryPort.upsertMonotonic(any())).thenReturn(true, false, true);
        RecordHeartbeatCommand nativeCmd = new RecordHeartbeatCommand(
            "elegibilidade-credito", "credito-01", 3, STARTED, HB_AT, "10.0.0.1"
        );
        RecordHeartbeatCommand kieCmd = new RecordHeartbeatCommand(
            TopologyEngineType.APACHE_KIE_DMN, "credito-scorecard-dmn", "kie-01", 2, STARTED, HB_AT, "pd-kie-1"
        );

        assertThat(service.record(nativeCmd)).isTrue();
        assertThat(service.record(nativeCmd)).isFalse();
        assertThat(service.record(kieCmd)).isTrue();

        ArgumentCaptor<RuntimeInstanceRecord> captor = ArgumentCaptor.forClass(RuntimeInstanceRecord.class);
        verify(repositoryPort, org.mockito.Mockito.times(3)).upsertMonotonic(captor.capture());
        assertThat(captor.getAllValues().get(0).id()).isEqualTo("NATIVE:elegibilidade-credito:credito-01");
        assertThat(captor.getAllValues().get(2).id()).isEqualTo("APACHE_KIE_DMN:credito-scorecard-dmn:kie-01");
        assertThat(captor.getAllValues().get(2).engineType()).isEqualTo(TopologyEngineType.APACHE_KIE_DMN);
    }

    @Test
    void shouldRejectInvalidEngineKeyWithoutTouchingRepository() {
        RecordHeartbeatCommand invalid = new RecordHeartbeatCommand(
            null, "Chave_Invalida", "credito-01", 1, STARTED, HB_AT, null
        );

        assertThatThrownBy(() -> service.record(invalid))
            .isInstanceOf(InvalidEngineKeyException.class);
        verifyNoInteractions(repositoryPort);
    }

    @Test
    void shouldRouteShutdownEventToMonotonicDelete() {
        when(repositoryPort.deleteIfNotNewer("APACHE_KIE_DMN:credito-scorecard-dmn:kie-01", HB_AT)).thenReturn(true);
        RecordHeartbeatCommand shutdown = new RecordHeartbeatCommand(
            TopologyEngineType.APACHE_KIE_DMN,
            "credito-scorecard-dmn",
            "kie-01",
            2,
            STARTED,
            HB_AT,
            "10.0.0.5",
            12L,
            com.plataformadecisao.controlplane.topology.domain.model.HeartbeatLifecycleState.SHUTDOWN,
            "k8s-node-1",
            "prod"
        );

        assertThat(service.record(shutdown)).isTrue();
        verify(repositoryPort).deleteIfNotNewer("APACHE_KIE_DMN:credito-scorecard-dmn:kie-01", HB_AT);
    }
}
