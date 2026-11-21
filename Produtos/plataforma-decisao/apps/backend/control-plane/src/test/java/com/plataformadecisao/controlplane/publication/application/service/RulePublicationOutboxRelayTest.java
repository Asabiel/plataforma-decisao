package com.plataformadecisao.controlplane.publication.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationMetricsPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationOutboxPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RulePublishedEventPublisherPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RulePublicationOutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-11-20T19:00:00Z");

    private static RuleSnapshot sampleSnapshot(String id, PublicationDispatch dispatch) {
        return new RuleSnapshot(
            id,
            new EngineKey("elegibilidade-credito"),
            1,
            new EngineContract(
                List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, null)),
                List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, null))
            ),
            new DecisionTableDefinition(
                HitPolicy.PRIORITY,
                List.of(new DecisionRule(
                    "r1",
                    0,
                    100,
                    "Regra",
                    true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 700)),
                    Map.of("aprovado", true)
                )),
                Map.of("aprovado", false)
            ),
            "b".repeat(64),
            "v1",
            dispatch,
            "analista",
            NOW
        );
    }

    @Test
    @DisplayName("Deve validar parâmetros de construtor e marcar envio como SENT quando Kafka responder")
    void shouldDispatchImmediateAndMarkSent() {
        PublicationOutboxPort outboxPort = mock(PublicationOutboxPort.class);
        RulePublishedEventPublisherPort publisher = mock(RulePublishedEventPublisherPort.class);
        PublicationMetricsPort metricsPort = mock(PublicationMetricsPort.class);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        assertThatThrownBy(() -> new RulePublicationOutboxRelay(
            outboxPort, publisher, metricsPort, clock, Duration.ofSeconds(5), 0, 10
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new RulePublicationOutboxRelay(
            outboxPort, publisher, metricsPort, clock, Duration.ofSeconds(5), 3, 0
        )).isInstanceOf(IllegalArgumentException.class);

        RulePublicationOutboxRelay relay = new RulePublicationOutboxRelay(
            outboxPort, publisher, metricsPort, clock, Duration.ofSeconds(5), 3, 25
        );
        RuleSnapshot snapshot = sampleSnapshot("snap-1", PublicationDispatch.pending("evt-123"));

        RuleSnapshot dispatched = relay.dispatchImmediate(snapshot, "  corr-99  ");

        assertThat(dispatched.publicationDispatch().status()).isEqualTo(PublicationDispatchStatus.SENT);
        assertThat(dispatched.publicationDispatch().attempts()).isEqualTo(1);
        verify(publisher).publish(snapshot, "corr-99");
        verify(outboxPort).markDispatchSent("snap-1", 1, NOW);
        verify(metricsPort).recordPublication("elegibilidade-credito", PublicationDispatchStatus.SENT);
    }

    @Test
    @DisplayName("CT-06: deve manter PENDING quando Kafka falhar e reenviar preservando o mesmo eventId no relay")
    void shouldKeepPendingOnKafkaErrorAndResendPreservingEventId() {
        PublicationOutboxPort outboxPort = mock(PublicationOutboxPort.class);
        RulePublishedEventPublisherPort publisher = mock(RulePublishedEventPublisherPort.class);
        PublicationMetricsPort metricsPort = mock(PublicationMetricsPort.class);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        RulePublicationOutboxRelay relay = new RulePublicationOutboxRelay(
            outboxPort, publisher, metricsPort, clock, Duration.ofSeconds(10), 2, 10
        );

        RuleSnapshot initial = sampleSnapshot("snap-1", PublicationDispatch.pending("evt-fixed-1"));
        doThrow(new IllegalStateException("Kafka indisponível"))
            .when(publisher).publish(initial, "evt-fixed-1");

        RuleSnapshot failedOnce = relay.dispatchImmediate(initial, "  ");
        assertThat(failedOnce.publicationDispatch().status()).isEqualTo(PublicationDispatchStatus.PENDING);
        assertThat(failedOnce.publicationDispatch().attempts()).isEqualTo(1);
        assertThat(failedOnce.publicationDispatch().eventId()).isEqualTo("evt-fixed-1");
        verify(outboxPort).markDispatchFailedAttempt("snap-1", 1, NOW, "Kafka indisponível", 2);
        verify(metricsPort).recordPublication("elegibilidade-credito", PublicationDispatchStatus.PENDING);

        RuleSnapshot failedWithNullMessage = sampleSnapshot("snap-2", failedOnce.publicationDispatch());
        doThrow(new RuntimeException()).when(publisher).publish(failedWithNullMessage, "evt-fixed-1");
        RuleSnapshot reachedMax = relay.dispatchImmediate(failedWithNullMessage, null);
        assertThat(reachedMax.publicationDispatch().status()).isEqualTo(PublicationDispatchStatus.FAILED);
        verify(outboxPort).markDispatchFailedAttempt("snap-2", 2, NOW, "RuntimeException", 2);

        RuleSnapshot pendingOk = sampleSnapshot("snap-1", failedOnce.publicationDispatch());
        when(outboxPort.findPendingForRelay(NOW.minusSeconds(10), 10))
            .thenReturn(List.of(pendingOk, failedWithNullMessage));
        doNothing().when(publisher).publish(pendingOk, "evt-fixed-1");
        doThrow(new IllegalStateException("Falha segunda")).when(publisher).publish(failedWithNullMessage, "evt-fixed-1");

        int sent = relay.relayPending();

        assertThat(sent).isEqualTo(1);
        verify(outboxPort).markDispatchSent("snap-1", 2, NOW);
    }
}
