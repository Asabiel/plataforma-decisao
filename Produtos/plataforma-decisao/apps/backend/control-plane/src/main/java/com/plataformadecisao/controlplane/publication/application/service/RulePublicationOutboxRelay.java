package com.plataformadecisao.controlplane.publication.application.service;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationMetricsPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationOutboxPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RulePublishedEventPublisherPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Orquestra o envio imediato e o reenvio agendado do Embedded Outbox em {@code rule_snapshots} (ADR-0002).
 * Sempre reutiliza o mesmo {@code eventId} para garantir entrega idempotente no consumidor (RN-007).
 */
public class RulePublicationOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(RulePublicationOutboxRelay.class);

    private final PublicationOutboxPort outboxPort;
    private final RulePublishedEventPublisherPort eventPublisher;
    private final PublicationMetricsPort metricsPort;
    private final Clock clock;
    private final Duration retryBackoff;
    private final int maxAttempts;
    private final int batchSize;

    public RulePublicationOutboxRelay(
        PublicationOutboxPort outboxPort,
        RulePublishedEventPublisherPort eventPublisher,
        PublicationMetricsPort metricsPort,
        Clock clock,
        Duration retryBackoff,
        int maxAttempts,
        int batchSize
    ) {
        this.outboxPort = Objects.requireNonNull(outboxPort);
        this.eventPublisher = Objects.requireNonNull(eventPublisher);
        this.metricsPort = Objects.requireNonNull(metricsPort);
        this.clock = Objects.requireNonNull(clock);
        this.retryBackoff = Objects.requireNonNull(retryBackoff);
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts deve ser >= 1.");
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize deve ser >= 1.");
        }
        this.maxAttempts = maxAttempts;
        this.batchSize = batchSize;
    }

    public RuleSnapshot dispatchImmediate(RuleSnapshot snapshot, String correlationId) {
        Objects.requireNonNull(snapshot, "Snapshot é obrigatório para despacho do outbox.");
        PublicationDispatch currentDispatch = snapshot.publicationDispatch();
        String effectiveCorrelationId = (correlationId == null || correlationId.isBlank())
            ? currentDispatch.eventId()
            : correlationId.trim();

        Instant attemptAt = Instant.now(clock);
        try {
            eventPublisher.publish(snapshot, effectiveCorrelationId);
            PublicationDispatch sentDispatch = currentDispatch.markSent(attemptAt);
            outboxPort.markDispatchSent(snapshot.id(), sentDispatch.attempts(), attemptAt);
            metricsPort.recordPublication(snapshot.engineKey().value(), PublicationDispatchStatus.SENT);
            log.info(
                "Evento de publicação enviado ao Kafka: engineKey={}, version={}, eventId={}, correlationId={}",
                snapshot.engineKey().value(),
                snapshot.versionNumber(),
                currentDispatch.eventId(),
                effectiveCorrelationId
            );
            return snapshot.withPublicationDispatch(sentDispatch);
        } catch (RuntimeException ex) {
            String errorMessage = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : ex.getClass().getSimpleName();
            PublicationDispatch failedDispatch = currentDispatch.markAttemptFailed(
                attemptAt,
                errorMessage,
                maxAttempts
            );
            outboxPort.markDispatchFailedAttempt(
                snapshot.id(),
                failedDispatch.attempts(),
                attemptAt,
                failedDispatch.lastError(),
                maxAttempts
            );
            metricsPort.recordPublication(snapshot.engineKey().value(), failedDispatch.status());
            log.warn(
                "Falha ao enviar evento de publicação ao Kafka (outbox mantém {}): engineKey={}, version={}, eventId={}, tentativa={}/{}, motivo={}",
                failedDispatch.status(),
                snapshot.engineKey().value(),
                snapshot.versionNumber(),
                currentDispatch.eventId(),
                failedDispatch.attempts(),
                maxAttempts,
                errorMessage
            );
            return snapshot.withPublicationDispatch(failedDispatch);
        }
    }

    public int relayPending() {
        Instant retryBefore = Instant.now(clock).minus(retryBackoff);
        List<RuleSnapshot> pendingSnapshots = outboxPort.findPendingForRelay(retryBefore, batchSize);
        int sentCount = 0;
        for (RuleSnapshot pending : pendingSnapshots) {
            RuleSnapshot result = dispatchImmediate(pending, pending.publicationDispatch().eventId());
            if (result.publicationDispatch().status() == PublicationDispatchStatus.SENT) {
                sentCount++;
            }
        }
        return sentCount;
    }
}
