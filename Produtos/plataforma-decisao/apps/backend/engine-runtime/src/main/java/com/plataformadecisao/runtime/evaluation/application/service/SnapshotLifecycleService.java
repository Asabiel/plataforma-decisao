package com.plataformadecisao.runtime.evaluation.application.service;

import com.plataformadecisao.core.publication.RuleSnapshotChecksum;
import com.plataformadecisao.runtime.evaluation.domain.exception.SnapshotIntegrityException;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.model.SnapshotApplyOutcome;
import com.plataformadecisao.runtime.evaluation.domain.port.in.ApplyPublishedSnapshotUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.SnapshotActivatedHookPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gerencia ciclo de vida de snapshots em memória: isolamento por {@code ENGINE_KEY} (RN-007),
 * verificação de checksum SHA-256 e troca atômica estritamente monotônica.
 */
public class SnapshotLifecycleService implements ApplyPublishedSnapshotUseCase {

    private static final Logger log = LoggerFactory.getLogger(SnapshotLifecycleService.class);

    private final RuntimeIdentity identity;
    private final ActiveSnapshotStorePort snapshotStore;
    private final SnapshotActivatedHookPort activatedHook;
    private final RuntimeMetricsPort metricsPort;
    private final Clock clock;

    public SnapshotLifecycleService(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        SnapshotActivatedHookPort activatedHook,
        RuntimeMetricsPort metricsPort,
        Clock clock
    ) {
        this.identity = Objects.requireNonNull(identity);
        this.snapshotStore = Objects.requireNonNull(snapshotStore);
        this.activatedHook = Objects.requireNonNull(activatedHook);
        this.metricsPort = Objects.requireNonNull(metricsPort);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public SnapshotApplyOutcome apply(IncomingRuleSnapshot incoming) {
        Objects.requireNonNull(incoming, "IncomingRuleSnapshot não pode ser nulo.");
        if (!incoming.engineKey().equals(identity.configuredEngineKey())) {
            return SnapshotApplyOutcome.IGNORED_OTHER_ENGINE;
        }

        if (incoming.eventId() != null && snapshotStore.containsEventId(incoming.eventId())) {
            return SnapshotApplyOutcome.IGNORED_DUPLICATE_EVENT;
        }

        String computedChecksum = RuleSnapshotChecksum.computeSha256(
            incoming.contract(),
            incoming.ruleDefinition()
        );
        if (!computedChecksum.equalsIgnoreCase(incoming.checksumSha256())) {
            throw new SnapshotIntegrityException(
                incoming.engineKey().value(),
                incoming.versionNumber(),
                incoming.checksumSha256(),
                computedChecksum
            );
        }

        Instant loadedAt = Instant.now(clock);
        ActiveRuleSnapshot candidate = incoming.toActiveSnapshot(loadedAt);
        boolean applied = snapshotStore.tryApplyMonotonic(candidate, incoming.eventId());
        if (!applied) {
            return SnapshotApplyOutcome.IGNORED_STALE_VERSION;
        }

        metricsPort.onActiveVersionChanged(
            identity.configuredEngineKey().value(),
            identity.instanceId(),
            candidate.versionNumber()
        );
        activatedHook.onSnapshotActivated(candidate);
        log.info(
            "Snapshot ativado em memória: engineKey={}, instanceId={}, activeVersion={}, eventId={}",
            identity.configuredEngineKey().value(),
            identity.instanceId(),
            candidate.versionNumber(),
            incoming.eventId()
        );
        return SnapshotApplyOutcome.APPLIED;
    }
}
