package com.plataformadecisao.controlplane.backtest.domain.port.out;

import com.plataformadecisao.controlplane.backtest.domain.model.BacktestDivergenceRecord;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestStatus;
import com.plataformadecisao.core.backtest.BacktestImpactSummary;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface BacktestRepositoryPort {
    BacktestJob insert(BacktestJob job);
    Optional<BacktestJob> findById(String jobId);
    List<BacktestJob> findByEngine(String engineType, String engineKey, BacktestStatus status, int page, int size);
    long countByEngine(String engineType, String engineKey, BacktestStatus status);
    Optional<BacktestJob> claimNextQueued(String jobId, Instant claimUntil, String claimOwner);
    void updateProgress(String jobId, long processedRows, long changedRows, long errorRows);
    boolean isCancelRequested(String jobId);
    boolean requestCancel(String jobId, Instant now);
    void markCompleted(String jobId, long totalRows, long processedRows, long changedRows, long errorRows, BacktestImpactSummary summary, Instant completedAt);
    void markCancelled(String jobId, long processedRows, long changedRows, long errorRows, Instant completedAt);
    void markFailed(String jobId, String errorMessage, Instant completedAt);
    void saveResultsBatch(List<BacktestDivergenceRecord> records);
    List<BacktestDivergenceRecord> findResults(String jobId, String fromValue, String toValue, int page, int size);
    long countResults(String jobId, String fromValue, String toValue);
}
