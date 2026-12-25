package com.plataformadecisao.controlplane.experiment.domain.port.out;

import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;
import com.plataformadecisao.controlplane.experiment.domain.model.ShadowComparison;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ExperimentRepositoryPort {
    Experiment insert(Experiment experiment);
    Experiment save(Experiment experiment);
    Optional<Experiment> findById(String id);
    Optional<Experiment> findActive(String engineType, String engineKey);
    List<Experiment> findByEngine(String engineType, String engineKey, int page, int size);
    long countByEngine(String engineType, String engineKey);
    List<Experiment> claimPendingForRelay(Instant retryBefore, Instant claimUntil, String claimOwner, int batchSize);
    void markDispatchSent(String id, int attempts, Instant at);
    void markDispatchFailed(String id, int attempts, Instant at, String error, int maxAttempts);
    boolean saveComparisonIfAbsent(ShadowComparison comparison);
    List<ShadowComparison> findComparisons(String experimentId, Boolean onlyDivergent, int page, int size);
    long countComparisons(String experimentId, Boolean onlyDivergent);
    long countDivergences(String experimentId);
}
