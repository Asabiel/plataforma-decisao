package com.plataformadecisao.controlplane.backtest.domain.model;

import com.plataformadecisao.core.backtest.BacktestImpactSummary;
import java.time.Instant;

public record BacktestJob(
    String id,
    String engineType,
    String engineKey,
    String name,
    BacktestStatus status,
    BacktestSourceType sourceType,
    int baselineVersion,
    String candidateTarget,
    Integer candidateVersion,
    String candidateChecksumSha256,
    String primaryOutputField,
    String uploadFilePath,
    long totalRows,
    long processedRows,
    long changedRows,
    long errorRows,
    boolean cancelRequested,
    BacktestImpactSummary impactSummary,
    String errorMessage,
    String createdBy,
    Instant createdAt,
    Instant completedAt,
    Instant expiresAt
) {
    public enum BacktestStatus {
        QUEUED, RUNNING, COMPLETED, CANCELLED, FAILED
    }

    public enum BacktestSourceType {
        UPLOAD_CSV, UPLOAD_JSON, AUDIT_SAMPLE
    }
}
