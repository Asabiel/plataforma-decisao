package com.plataformadecisao.controlplane.kiedmn.application.service;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatchStatus;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnPublishedEventPublisherPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublicationMetricsPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublicationOutboxPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Orquestra o despacho imediato e o reenvio agendado do Embedded Outbox em {@code kie_snapshots} (ADR-0002).
 * Reutiliza sempre o mesmo {@code eventId} para idempotência no consumidor DMN (RN-007).
 */
public class KieDmnPublicationOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(KieDmnPublicationOutboxRelay.class);
    private static final String ORIGIN_IMMEDIATE = "immediate";
    private static final String ORIGIN_SCHEDULER = "scheduler";

    private final KiePublicationOutboxPort outboxPort;
    private final KieDmnPublishedEventPublisherPort eventPublisher;
    private final KiePublicationMetricsPort metricsPort;
    private final Clock clock;
    private final Duration retryBackoff;
    private final int maxAttempts;
    private final int batchSize;

    public KieDmnPublicationOutboxRelay(
        KiePublicationOutboxPort outboxPort,
        KieDmnPublishedEventPublisherPort eventPublisher,
        KiePublicationMetricsPort metricsPort,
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

    public KieDmnSnapshot dispatchImmediate(KieDmnSnapshot snapshot, String correlationId) {
        return dispatch(snapshot, correlationId, ORIGIN_IMMEDIATE);
    }

    public int relayPending() {
        Instant retryBefore = Instant.now(clock).minus(retryBackoff);
        List<KieDmnSnapshot> pendingSnapshots = outboxPort.findPendingForRelay(retryBefore, batchSize);
        int sentCount = 0;
        for (KieDmnSnapshot pending : pendingSnapshots) {
            KieDmnSnapshot result = dispatch(pending, pending.publicationDispatch().eventId(), ORIGIN_SCHEDULER);
            if (result.publicationDispatch().status() == KiePublicationDispatchStatus.SENT) {
                sentCount++;
            }
        }
        return sentCount;
    }

    private KieDmnSnapshot dispatch(KieDmnSnapshot snapshot, String correlationId, String origin) {
        Objects.requireNonNull(snapshot, "Snapshot DMN é obrigatório para despacho do outbox.");
        KiePublicationDispatch currentDispatch = snapshot.publicationDispatch();
        String effectiveCorrelationId = (correlationId == null || correlationId.isBlank())
            ? currentDispatch.eventId()
            : correlationId.trim();

        Instant attemptAt = Instant.now(clock);
        try {
            eventPublisher.publish(snapshot, effectiveCorrelationId);
            KiePublicationDispatch sentDispatch = currentDispatch.markSent(attemptAt);
            outboxPort.markDispatchSent(snapshot.id(), sentDispatch.attempts(), attemptAt);
            metricsPort.recordPublication(snapshot.engineKey().value(), KiePublicationDispatchStatus.SENT, origin);
            log.info(
                "Snapshot DMN publicado no Kafka: engineKey={}, version={}, eventId={}, checksumSha256={}, dispatchStatus=SENT, correlationId={}",
                snapshot.engineKey().value(),
                snapshot.versionNumber(),
                currentDispatch.eventId(),
                snapshot.checksumSha256(),
                effectiveCorrelationId
            );
            return snapshot.withPublicationDispatch(sentDispatch);
        } catch (RuntimeException ex) {
            String errorMessage = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : ex.getClass().getSimpleName();
            KiePublicationDispatch failedDispatch = currentDispatch.markAttemptFailed(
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
            metricsPort.recordPublication(snapshot.engineKey().value(), failedDispatch.status(), origin);
            log.warn(
                "Falha ao publicar snapshot DMN no Kafka (outbox mantém {}): engineKey={}, version={}, eventId={}, tentativa={}/{}, motivo={}, correlationId={}",
                failedDispatch.status(),
                snapshot.engineKey().value(),
                snapshot.versionNumber(),
                currentDispatch.eventId(),
                failedDispatch.attempts(),
                maxAttempts,
                errorMessage,
                effectiveCorrelationId
            );
            return snapshot.withPublicationDispatch(failedDispatch);
        }
    }
}
