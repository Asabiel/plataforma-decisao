package com.plataformadecisao.controlplane.kiedmn.application.service;

import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.KIE_ENGINE_KEY;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.MODEL_NAME;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NAMESPACE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatchStatus;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnPublishedEventPublisherPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublicationMetricsPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublicationOutboxPort;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieDmnPublicationOutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-11-22T22:45:00Z");
    private static final String XML = "<definitions name=\"CreditoPF\"><decision name=\"D1\"/></definitions>";

    private KiePublicationOutboxPort outboxPort;
    private KieDmnPublishedEventPublisherPort publisher;
    private KiePublicationMetricsPort metrics;
    private KieDmnPublicationOutboxRelay relay;

    @BeforeEach
    void setUp() {
        outboxPort = mock(KiePublicationOutboxPort.class);
        publisher = mock(KieDmnPublishedEventPublisherPort.class);
        metrics = mock(KiePublicationMetricsPort.class);
        relay = new KieDmnPublicationOutboxRelay(
            outboxPort,
            publisher,
            metrics,
            Clock.fixed(NOW, ZoneOffset.UTC),
            Duration.ofSeconds(5),
            2,
            10
        );
    }

    @Test
    @DisplayName("Deve validar parâmetros de construção do relay")
    void deveValidarParametrosDeConstrucao() {
        assertThatThrownBy(() -> new KieDmnPublicationOutboxRelay(outboxPort, publisher, metrics, Clock.fixed(NOW, ZoneOffset.UTC), Duration.ZERO, 0, 10))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieDmnPublicationOutboxRelay(outboxPort, publisher, metrics, Clock.fixed(NOW, ZoneOffset.UTC), Duration.ZERO, 2, 0))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("CT-01 / CT-05: deve enviar imediatamente quando broker responde e manter PENDING -> FAILED ao atingir maxAttempts")
    void deveDespacharImediatamenteEMarcarFalhas() {
        KieDmnSnapshot pending = snapshot("snap-1", "evt-1", 0);

        KieDmnSnapshot sent = relay.dispatchImmediate(pending, "  ");
        assertThat(sent.publicationDispatch().status()).isEqualTo(KiePublicationDispatchStatus.SENT);
        verify(publisher).publish(pending, "evt-1");
        verify(outboxPort).markDispatchSent("snap-1", 1, NOW);
        verify(metrics).recordPublication("credito-dmn", KiePublicationDispatchStatus.SENT, "immediate");

        doThrow(new RuntimeException("Broker offline")).when(publisher).publish(pending, "corr-1");
        KieDmnSnapshot retry = relay.dispatchImmediate(pending, "corr-1");
        assertThat(retry.publicationDispatch().status()).isEqualTo(KiePublicationDispatchStatus.PENDING);
        assertThat(retry.publicationDispatch().attempts()).isEqualTo(1);
        verify(outboxPort).markDispatchFailedAttempt("snap-1", 1, NOW, "Broker offline", 2);
        verify(metrics).recordPublication("credito-dmn", KiePublicationDispatchStatus.PENDING, "immediate");

        doThrow(new IllegalStateException()).when(publisher).publish(retry, "corr-2");
        KieDmnSnapshot terminal = relay.dispatchImmediate(retry, "corr-2");
        assertThat(terminal.publicationDispatch().status()).isEqualTo(KiePublicationDispatchStatus.FAILED);
        assertThat(terminal.publicationDispatch().attempts()).isEqualTo(2);
        assertThat(terminal.publicationDispatch().lastError()).isEqualTo("IllegalStateException");
        verify(outboxPort).markDispatchFailedAttempt("snap-1", 2, NOW, "IllegalStateException", 2);
    }

    @Test
    @DisplayName("CT-05: relayPending deve buscar pendentes expirados e contar apenas os enviados com sucesso")
    void deveReenviarPendentesNoScheduler() {
        KieDmnSnapshot p1 = snapshot("snap-1", "evt-1", 1);
        KieDmnSnapshot p2 = snapshot("snap-2", "evt-2", 1);
        when(outboxPort.findPendingForRelay(NOW.minusSeconds(5), 10)).thenReturn(List.of(p1, p2));
        doThrow(new IllegalStateException("timeout")).when(publisher).publish(p2, "evt-2");

        int count = relay.relayPending();

        assertThat(count).isEqualTo(1);
        verify(publisher).publish(p1, "evt-1");
        verify(outboxPort).markDispatchSent("snap-1", 2, NOW);
        verify(metrics).recordPublication("credito-dmn", KiePublicationDispatchStatus.SENT, "scheduler");
        verify(outboxPort).markDispatchFailedAttempt("snap-2", 2, NOW, "timeout", 2);
        verify(metrics).recordPublication("credito-dmn", KiePublicationDispatchStatus.FAILED, "scheduler");
    }

    private static KieDmnSnapshot snapshot(String id, String eventId, int attempts) {
        return new KieDmnSnapshot(
            id,
            KIE_ENGINE_KEY,
            1,
            XML,
            new KieDmnModelSummary(NAMESPACE, MODEL_NAME, List.of("D1"), List.of()),
            XML.length(),
            DmnSnapshotChecksum.computeSha256(XML),
            "Notas",
            new KiePublicationDispatch(eventId, KiePublicationDispatchStatus.PENDING, attempts, null, null, null),
            "ana",
            NOW
        );
    }
}
