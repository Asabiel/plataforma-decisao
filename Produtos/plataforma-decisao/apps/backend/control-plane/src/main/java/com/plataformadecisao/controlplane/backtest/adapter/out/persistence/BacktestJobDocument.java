package com.plataformadecisao.controlplane.backtest.adapter.out.persistence;

import com.plataformadecisao.core.backtest.BacktestImpactSummary;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "backtest_jobs")
public class BacktestJobDocument {

    @Id
    private String id;
    private String engineType;
    private String engineKey;
    private String name;
    private String status;
    private String sourceType;
    private int baselineVersion;
    private String candidateTarget;
    private Integer candidateVersion;
    private String candidateChecksumSha256;
    private String primaryOutputField;
    private String uploadFilePath;
    private long totalRows;
    private long processedRows;
    private long changedRows;
    private long errorRows;
    private boolean cancelRequested;
    private BacktestImpactSummary impactSummary;
    private String errorMessage;
    private Instant claimUntil;
    private String claimOwner;
    private String createdBy;
    private Instant createdAt;
    private Instant completedAt;
    private Instant expiresAt;

    public BacktestJobDocument() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public int getBaselineVersion() { return baselineVersion; }
    public void setBaselineVersion(int baselineVersion) { this.baselineVersion = baselineVersion; }
    public String getCandidateTarget() { return candidateTarget; }
    public void setCandidateTarget(String candidateTarget) { this.candidateTarget = candidateTarget; }
    public Integer getCandidateVersion() { return candidateVersion; }
    public void setCandidateVersion(Integer candidateVersion) { this.candidateVersion = candidateVersion; }
    public String getCandidateChecksumSha256() { return candidateChecksumSha256; }
    public void setCandidateChecksumSha256(String candidateChecksumSha256) { this.candidateChecksumSha256 = candidateChecksumSha256; }
    public String getPrimaryOutputField() { return primaryOutputField; }
    public void setPrimaryOutputField(String primaryOutputField) { this.primaryOutputField = primaryOutputField; }
    public String getUploadFilePath() { return uploadFilePath; }
    public void setUploadFilePath(String uploadFilePath) { this.uploadFilePath = uploadFilePath; }
    public long getTotalRows() { return totalRows; }
    public void setTotalRows(long totalRows) { this.totalRows = totalRows; }
    public long getProcessedRows() { return processedRows; }
    public void setProcessedRows(long processedRows) { this.processedRows = processedRows; }
    public long getChangedRows() { return changedRows; }
    public void setChangedRows(long changedRows) { this.changedRows = changedRows; }
    public long getErrorRows() { return errorRows; }
    public void setErrorRows(long errorRows) { this.errorRows = errorRows; }
    public boolean isCancelRequested() { return cancelRequested; }
    public void setCancelRequested(boolean cancelRequested) { this.cancelRequested = cancelRequested; }
    public BacktestImpactSummary getImpactSummary() { return impactSummary; }
    public void setImpactSummary(BacktestImpactSummary impactSummary) { this.impactSummary = impactSummary; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getClaimUntil() { return claimUntil; }
    public void setClaimUntil(Instant claimUntil) { this.claimUntil = claimUntil; }
    public String getClaimOwner() { return claimOwner; }
    public void setClaimOwner(String claimOwner) { this.claimOwner = claimOwner; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
}
