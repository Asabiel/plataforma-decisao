package com.plataformadecisao.controlplane.experiment.application.service;

import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;
import com.plataformadecisao.controlplane.experiment.domain.model.ExperimentDispatch;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentPolicyPublisherPort;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentRepositoryPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Outbox Relay com claim lease distribuído para {@code plataforma-decisao.experiments.policy.v1} (US-022, ADR-0004).
 */
public class ExperimentPolicyOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(ExperimentPolicyOutboxRelay.class);

    private final ExperimentRepositoryPort repository;
    private final ExperimentPolicyPublisherPort publisher;
    private final Clock clock;
    private final Duration retryBackoff;
    private final Duration claimLease;
    private final int maxAttempts;
    private final int batchSize;
    private final String claimOwner;

    public ExperimentPolicyOutboxRelay(
        ExperimentRepositoryPort repository,
        ExperimentPolicyPublisherPort publisher,
        Clock clock,
        Duration retryBackoff,
        Duration claimLease,
        int maxAttempts,
        int batchSize,
        String claimOwner
    ) {
        this.repository = Objects.requireNonNull(repository);
        this.publisher = Objects.requireNonNull(publisher);
        this.clock = Objects.requireNonNull(clock);
        this.retryBackoff = Objects.requireNonNull(retryBackoff);
        this.claimLease = Objects.requireNonNull(claimLease);
        this.maxAttempts = Math.max(1, maxAttempts);
        this.batchSize = Math.max(1, batchSize);
        this.claimOwner = (claimOwner == null || claimOwner.isBlank()) ? "control-plane" : claimOwner;
    }

    public Experiment dispatchImmediate(Experiment experiment, String correlationId) {
        Instant now = Instant.now(clock);
        String effectiveCorr = (correlationId == null || correlationId.isBlank())
            ? experiment.dispatch().eventId()
            : correlationId.trim();
        try {
            publisher.publish(experiment, effectiveCorr);
            ExperimentDispatch sent = experiment.dispatch().markSent(now);
            repository.markDispatchSent(experiment.id(), sent.attempts(), now);
            return experiment.withDispatch(sent);
        } catch (RuntimeException ex) {
            String msg = ex.getMessage() != null && !ex.getMessage().isBlank() ? ex.getMessage() : ex.getClass().getSimpleName();
            ExperimentDispatch failed = experiment.dispatch().markFailed(now, msg, maxAttempts);
            repository.markDispatchFailed(experiment.id(), failed.attempts(), now, failed.lastError(), maxAttempts);
            log.warn("Falha ao publicar política de experimento id={}, tentativa={}/{}, motivo={}",
                experiment.id(), failed.attempts(), maxAttempts, msg);
            return experiment.withDispatch(failed);
        }
    }

    public int relayPending() {
        Instant now = Instant.now(clock);
        List<Experiment> claimed = repository.claimPendingForRelay(
            now.minus(retryBackoff),
            now.plus(claimLease),
            claimOwner,
            batchSize
        );
        int sent = 0;
        for (Experiment exp : claimed) {
            Experiment result = dispatchImmediate(exp, exp.dispatch().eventId());
            if (ExperimentDispatch.SENT.equals(result.dispatch().status())) {
                sent++;
            }
        }
        return sent;
    }
}
