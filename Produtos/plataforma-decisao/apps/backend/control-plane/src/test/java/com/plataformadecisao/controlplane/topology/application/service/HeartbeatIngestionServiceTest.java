package com.plataformadecisao.controlplane.topology.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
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
    void shouldRecordValidHeartbeatAndHandleStaleDiscard() {
        when(repositoryPort.upsertMonotonic(any())).thenReturn(true, false);
        RecordHeartbeatCommand cmd = new RecordHeartbeatCommand(
            "elegibilidade-credito", "credito-01", 3, STARTED, HB_AT, "10.0.0.1"
        );

        assertThat(service.record(cmd)).isTrue();
        assertThat(service.record(cmd)).isFalse();

        ArgumentCaptor<RuntimeInstanceRecord> captor = ArgumentCaptor.forClass(RuntimeInstanceRecord.class);
        verify(repositoryPort, org.mockito.Mockito.times(2)).upsertMonotonic(captor.capture());
        assertThat(captor.getValue().id()).isEqualTo("elegibilidade-credito:credito-01");
        assertThat(captor.getValue().activeVersion()).isEqualTo(3);
    }

    @Test
    void shouldRejectInvalidEngineKeyWithoutTouchingRepository() {
        RecordHeartbeatCommand invalid = new RecordHeartbeatCommand(
            "Chave_Invalida", "credito-01", 1, STARTED, HB_AT, null
        );

        assertThatThrownBy(() -> service.record(invalid))
            .isInstanceOf(InvalidEngineKeyException.class);
        verifyNoInteractions(repositoryPort);
    }
}
