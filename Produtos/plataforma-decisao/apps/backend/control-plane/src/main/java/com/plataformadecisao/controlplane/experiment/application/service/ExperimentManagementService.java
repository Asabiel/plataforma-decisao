package com.plataformadecisao.controlplane.experiment.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentAlreadyActiveException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentConcurrencyException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentInvalidStateException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentNotFoundException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.InvalidExperimentConfigException;
import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;
import com.plataformadecisao.controlplane.experiment.domain.model.ExperimentDispatch;
import com.plataformadecisao.controlplane.experiment.domain.model.ShadowComparison;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentEnginePort;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Orquestra ciclo de vida completo de experimentos Shadow Mode e Champion/Challenger (US-022, RN-023).
 */
public class ExperimentManagementService {

    public static final String ENGINE_TYPE_NATIVE = "NATIVE";
    public static final String ENGINE_TYPE_KIE = "APACHE_KIE_DMN";

    private final ExperimentRepositoryPort repository;
    private final ExperimentEnginePort enginePort;
    private final ExperimentPolicyOutboxRelay outboxRelay;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public ExperimentManagementService(
        ExperimentRepositoryPort repository,
        ExperimentEnginePort enginePort,
        ExperimentPolicyOutboxRelay outboxRelay,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.repository = Objects.requireNonNull(repository);
        this.enginePort = Objects.requireNonNull(enginePort);
        this.outboxRelay = Objects.requireNonNull(outboxRelay);
        this.clock = Objects.requireNonNull(clock);
        this.idGenerator = Objects.requireNonNull(idGenerator);
    }

    public Optional<ExperimentView> getActive(String engineType, String engineKey) {
        ensureEngineExists(engineType, engineKey);
        return repository.findActive(engineType, engineKey)
            .map(exp -> new ExperimentView(exp, repository.countComparisons(exp.id(), null), repository.countDivergences(exp.id())));
    }

    public ExperimentPage list(String engineType, String engineKey, int page, int size) {
        ensureEngineExists(engineType, engineKey);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        List<ExperimentView> items = repository.findByEngine(engineType, engineKey, safePage, safeSize).stream()
            .map(exp -> new ExperimentView(exp, repository.countComparisons(exp.id(), null), repository.countDivergences(exp.id())))
            .toList();
        long total = repository.countByEngine(engineType, engineKey);
        int totalPages = (int) Math.ceil((double) total / safeSize);
        return new ExperimentPage(items, safePage, safeSize, total, totalPages);
    }

    public void validateCreation(CreateExperimentCommand cmd) {
        ensureEngineExists(cmd.engineType(), cmd.engineKey());
        if (repository.findActive(cmd.engineType(), cmd.engineKey()).isPresent()) {
            throw new ExperimentAlreadyActiveException(cmd.engineType(), cmd.engineKey());
        }
        if (cmd.mode() == null) {
            throw new InvalidExperimentConfigException("mode é obrigatório (SHADOW ou SPLIT).");
        }
        if (cmd.championVersion() < 1 || cmd.challengerVersion() < 1) {
            throw new InvalidExperimentConfigException("championVersion e challengerVersion devem ser >= 1.");
        }
        if (cmd.championVersion() == cmd.challengerVersion()) {
            throw new InvalidExperimentConfigException("challengerVersion deve ser diferente de championVersion.");
        }
        int pct = cmd.challengerPercentage() == null ? 0 : cmd.challengerPercentage();
        if (cmd.mode() == ExperimentMode.SPLIT && (pct < 1 || pct > 99)) {
            throw new InvalidExperimentConfigException("No modo SPLIT, challengerPercentage deve estar entre 1 e 99.");
        }
        if (cmd.mode() == ExperimentMode.SHADOW && pct != 0) {
            throw new InvalidExperimentConfigException("No modo SHADOW, challengerPercentage deve ser 0.");
        }
        ensureVersionExists(cmd.engineType(), cmd.engineKey(), cmd.championVersion());
        ensureVersionExists(cmd.engineType(), cmd.engineKey(), cmd.challengerVersion());
    }

    public Experiment create(CreateExperimentCommand cmd, String actorId, String approvedBy, String correlationId) {
        validateCreation(cmd);
        Instant now = Instant.now(clock);
        int pct = cmd.mode() == ExperimentMode.SHADOW ? 0 : cmd.challengerPercentage();
        Experiment exp = new Experiment(
            idGenerator.get(),
            cmd.engineType(),
            cmd.engineKey(),
            cmd.mode(),
            ExperimentStatus.ACTIVE,
            cmd.championVersion(),
            cmd.challengerVersion(),
            pct,
            normalizeOptional(cmd.routingKeyField()),
            1L,
            ExperimentDispatch.pending(idGenerator.get()),
            normalizeOptional(actorId),
            normalizeOptional(approvedBy),
            null,
            null,
            now,
            null,
            null
        );
        Experiment saved = repository.insert(exp);
        return outboxRelay.dispatchImmediate(saved, correlationId);
    }

    public Experiment updatePercentage(String engineType, String engineKey, String experimentId, int challengerPercentage, long expectedVersion, String correlationId) {
        Experiment exp = requireByEngine(engineType, engineKey, experimentId);
        if (exp.status() != ExperimentStatus.ACTIVE) {
            throw new ExperimentInvalidStateException("Apenas experimentos ACTIVE podem ter percentual ajustado.");
        }
        if (exp.mode() != ExperimentMode.SPLIT) {
            throw new InvalidExperimentConfigException("Ajuste percentual aplica-se apenas ao modo SPLIT.");
        }
        if (challengerPercentage < 1 || challengerPercentage > 99) {
            throw new InvalidExperimentConfigException("challengerPercentage deve estar entre 1 e 99.");
        }
        if (!Objects.equals(exp.version(), expectedVersion)) {
            throw new ExperimentConcurrencyException(experimentId);
        }
        Experiment updated = new Experiment(
            exp.id(), exp.engineType(), exp.engineKey(), exp.mode(), exp.status(),
            exp.championVersion(), exp.challengerVersion(), challengerPercentage,
            exp.routingKeyField(), exp.policyVersion() + 1,
            ExperimentDispatch.pending(idGenerator.get()),
            exp.createdBy(), exp.approvedBy(), exp.promotedFromReason(), exp.promotedVersionNumber(),
            exp.createdAt(), exp.endedAt(), exp.version()
        );
        Experiment saved = repository.save(updated);
        return outboxRelay.dispatchImmediate(saved, correlationId);
    }

    public Experiment stop(String engineType, String engineKey, String experimentId, String reason, String correlationId) {
        Experiment exp = requireByEngine(engineType, engineKey, experimentId);
        if (exp.status() != ExperimentStatus.ACTIVE) {
            return exp;
        }
        Instant now = Instant.now(clock);
        Experiment stopped = new Experiment(
            exp.id(), exp.engineType(), exp.engineKey(), exp.mode(), ExperimentStatus.STOPPED,
            exp.championVersion(), exp.challengerVersion(), 0,
            exp.routingKeyField(), exp.policyVersion() + 1,
            ExperimentDispatch.pending(idGenerator.get()),
            exp.createdBy(), exp.approvedBy(), normalizeOptional(reason), exp.promotedVersionNumber(),
            exp.createdAt(), now, exp.version()
        );
        Experiment saved = repository.save(stopped);
        return outboxRelay.dispatchImmediate(saved, correlationId);
    }

    public Experiment promote(String engineType, String engineKey, String experimentId, String reason, String actorId, String approvedBy, String correlationId) {
        Experiment exp = requireByEngine(engineType, engineKey, experimentId);
        if (exp.status() != ExperimentStatus.ACTIVE) {
            throw new ExperimentInvalidStateException("Apenas experimentos ACTIVE podem ser promovidos.");
        }
        int promotedVersion = enginePort.promoteVersion(
            engineType, engineKey, exp.challengerVersion(), exp.id(), reason, actorId, approvedBy, correlationId
        );
        Instant now = Instant.now(clock);
        Experiment promoted = new Experiment(
            exp.id(), exp.engineType(), exp.engineKey(), exp.mode(), ExperimentStatus.PROMOTED,
            exp.championVersion(), exp.challengerVersion(), 0,
            exp.routingKeyField(), exp.policyVersion() + 1,
            ExperimentDispatch.pending(idGenerator.get()),
            exp.createdBy(), normalizeOptional(approvedBy), normalizeOptional(reason), promotedVersion,
            exp.createdAt(), now, exp.version()
        );
        Experiment saved = repository.save(promoted);
        return outboxRelay.dispatchImmediate(saved, correlationId);
    }

    public boolean isFourEyesRequired(String engineType, String engineKey) {
        return enginePort.isFourEyesRequired(engineType, engineKey);
    }

    public boolean hasActiveExperiment(String engineType, String engineKey) {
        return repository.findActive(engineType, engineKey).isPresent();
    }

    public Experiment requireByEngine(String engineType, String engineKey, String experimentId) {
        Experiment exp = repository.findById(experimentId)
            .orElseThrow(() -> new ExperimentNotFoundException(experimentId));
        if (!exp.engineType().equals(engineType) || !exp.engineKey().equals(engineKey)) {
            throw new ExperimentNotFoundException(experimentId);
        }
        return exp;
    }

    public ComparisonPage listDivergences(String engineType, String engineKey, String experimentId, Boolean onlyDivergent, int page, int size) {
        requireByEngine(engineType, engineKey, experimentId);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        List<ShadowComparison> items = repository.findComparisons(experimentId, onlyDivergent, safePage, safeSize);
        long total = repository.countComparisons(experimentId, onlyDivergent);
        int totalPages = (int) Math.ceil((double) total / safeSize);
        return new ComparisonPage(items, safePage, safeSize, total, totalPages);
    }

    private void ensureEngineExists(String engineType, String engineKey) {
        if (!enginePort.engineExists(engineType, engineKey)) {
            if (ENGINE_TYPE_KIE.equals(engineType)) {
                throw new KieEngineNotFoundException(engineKey);
            }
            throw new EngineNotFoundException(engineKey);
        }
    }

    private void ensureVersionExists(String engineType, String engineKey, int version) {
        if (!enginePort.versionExists(engineType, engineKey, version)) {
            if (ENGINE_TYPE_KIE.equals(engineType)) {
                throw new KieDmnPublishedSnapshotNotFoundException(engineKey, version);
            }
            throw new PublishedSnapshotNotFoundException(engineKey, version);
        }
    }

    private static String normalizeOptional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }

    public record CreateExperimentCommand(
        String engineType,
        String engineKey,
        ExperimentMode mode,
        int championVersion,
        int challengerVersion,
        Integer challengerPercentage,
        String routingKeyField
    ) {}

    public record ExperimentView(Experiment experiment, long totalComparisons, long divergentCount) {}

    public record ExperimentPage(List<ExperimentView> items, int page, int size, long totalElements, int totalPages) {}

    public record ComparisonPage(List<ShadowComparison> items, int page, int size, long totalElements, int totalPages) {}
}
