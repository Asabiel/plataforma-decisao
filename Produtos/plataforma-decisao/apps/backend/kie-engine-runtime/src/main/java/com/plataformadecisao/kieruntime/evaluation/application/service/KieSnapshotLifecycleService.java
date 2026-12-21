package com.plataformadecisao.kieruntime.evaluation.application.service;

import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotIntegrityException;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.SnapshotApplyResult;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.ApplyKieSnapshotUseCase;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieSnapshotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieDmnCompilerPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieRuntimeMetricsPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieSnapshotActivatedHookPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gerencia o ciclo de vida de snapshots DMN em memória: isolamento por {@code ENGINE_KEY} (RN-007),
 * idempotência por {@code eventId}, verificação SHA-256, pré-compilação fora do caminho síncrono (RN-015)
 * e troca atômica estritamente monotônica.
 */
public class KieSnapshotLifecycleService implements ApplyKieSnapshotUseCase {

    private static final Logger log = LoggerFactory.getLogger(KieSnapshotLifecycleService.class);

    private final KieRuntimeIdentity identity;
    private final CompiledKieSnapshotStorePort snapshotStore;
    private final KieDmnCompilerPort compilerPort;
    private final KieSnapshotActivatedHookPort activatedHook;
    private final KieRuntimeMetricsPort metricsPort;
    private final Clock clock;

    public KieSnapshotLifecycleService(
        KieRuntimeIdentity identity,
        CompiledKieSnapshotStorePort snapshotStore,
        KieDmnCompilerPort compilerPort,
        KieSnapshotActivatedHookPort activatedHook,
        KieRuntimeMetricsPort metricsPort,
        Clock clock
    ) {
        this.identity = Objects.requireNonNull(identity);
        this.snapshotStore = Objects.requireNonNull(snapshotStore);
        this.compilerPort = Objects.requireNonNull(compilerPort);
        this.activatedHook = Objects.requireNonNull(activatedHook);
        this.metricsPort = Objects.requireNonNull(metricsPort);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public SnapshotApplyResult apply(KieDmnSnapshotCandidate candidate) {
        Objects.requireNonNull(candidate, "KieDmnSnapshotCandidate não pode ser nulo.");
        String configuredKey = identity.configuredEngineKey().value();

        if (!candidate.engineKey().equals(identity.configuredEngineKey())) {
            metricsPort.recordReloadOutcome(configuredKey, SnapshotApplyResult.IGNORED_OTHER_ENGINE);
            return SnapshotApplyResult.IGNORED_OTHER_ENGINE;
        }

        if (candidate.eventId() != null && snapshotStore.containsEventId(candidate.eventId())) {
            metricsPort.recordReloadOutcome(configuredKey, SnapshotApplyResult.IGNORED_DUPLICATE_EVENT);
            return SnapshotApplyResult.IGNORED_DUPLICATE_EVENT;
        }

        Optional<CompiledKieSnapshot> active = snapshotStore.current();
        if (active.isPresent() && candidate.versionNumber() <= active.get().metadata().versionNumber()) {
            metricsPort.recordReloadOutcome(configuredKey, SnapshotApplyResult.IGNORED_STALE_VERSION);
            return SnapshotApplyResult.IGNORED_STALE_VERSION;
        }

        String computedChecksum = DmnSnapshotChecksum.computeSha256(candidate.dmnXml());
        if (!computedChecksum.equalsIgnoreCase(candidate.checksumSha256())) {
            throw new KieSnapshotIntegrityException(
                configuredKey,
                candidate.versionNumber(),
                candidate.checksumSha256(),
                computedChecksum
            );
        }

        Instant loadedAt = Instant.now(clock);
        CompiledKieSnapshot compiled = compilerPort.compile(candidate, loadedAt);
        long compilationMicros = Math.max(1L, Math.round(compiled.metadata().compilationTimeMs() * 1_000.0));
        metricsPort.recordCompilation(configuredKey, compilationMicros);

        boolean applied = snapshotStore.tryApplyMonotonic(compiled, candidate.eventId());
        if (!applied) {
            metricsPort.recordReloadOutcome(configuredKey, SnapshotApplyResult.IGNORED_STALE_VERSION);
            return SnapshotApplyResult.IGNORED_STALE_VERSION;
        }

        metricsPort.recordReloadOutcome(configuredKey, SnapshotApplyResult.APPLIED);
        activatedHook.onSnapshotActivated(compiled.metadata());
        log.info(
            "Snapshot DMN pré-compilado e ativado em memória: engineKey={}, instanceId={}, activeVersion={}, modelName={}, decisionCount={}, compilationTimeMs={}, eventId={}",
            configuredKey,
            identity.instanceId(),
            compiled.metadata().versionNumber(),
            compiled.metadata().modelName(),
            compiled.metadata().decisionNames().size(),
            compiled.metadata().compilationTimeMs(),
            candidate.eventId()
        );
        return SnapshotApplyResult.APPLIED;
    }
}
