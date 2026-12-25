package com.plataformadecisao.controlplane.governance.adapter.out.persistence;

import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import java.time.Instant;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB da coleção {@code change_requests} (US-021, RN-022).
 */
@Document(collection = "change_requests")
@CompoundIndexes({
    @CompoundIndex(name = "idx_change_requests_status_created_desc", def = "{'status': 1, 'createdAt': -1}"),
    @CompoundIndex(name = "idx_change_requests_engine_status", def = "{'engineType': 1, 'engineKey': 1, 'status': 1}"),
    @CompoundIndex(name = "idx_change_requests_requester_created_desc", def = "{'requesterId': 1, 'createdAt': -1}")
})
public class ChangeRequestDocument {

    @Id
    private String id;
    private String engineType;
    private String engineKey;
    private String type;
    private String status;
    private String requesterId;
    private String requesterName;
    private String approverId;
    private String approverName;
    private Long targetDraftVersion;
    private String targetChecksumSha256;
    private Integer targetRollbackVersion;
    private Map<String, Object> payloadSnapshot;
    private StaticAnalysisSummary staticAnalysisSummary;
    private String regressionRunId;
    private String reason;
    private String decisionComment;
    private Integer resultVersionNumber;
    private String failureReason;
    @Version
    private Long version;
    private Instant createdAt;
    private Instant decidedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getRequesterId() { return requesterId; }
    public void setRequesterId(String requesterId) { this.requesterId = requesterId; }
    public String getRequesterName() { return requesterName; }
    public void setRequesterName(String requesterName) { this.requesterName = requesterName; }
    public String getApproverId() { return approverId; }
    public void setApproverId(String approverId) { this.approverId = approverId; }
    public String getApproverName() { return approverName; }
    public void setApproverName(String approverName) { this.approverName = approverName; }
    public Long getTargetDraftVersion() { return targetDraftVersion; }
    public void setTargetDraftVersion(Long targetDraftVersion) { this.targetDraftVersion = targetDraftVersion; }
    public String getTargetChecksumSha256() { return targetChecksumSha256; }
    public void setTargetChecksumSha256(String targetChecksumSha256) { this.targetChecksumSha256 = targetChecksumSha256; }
    public Integer getTargetRollbackVersion() { return targetRollbackVersion; }
    public void setTargetRollbackVersion(Integer targetRollbackVersion) { this.targetRollbackVersion = targetRollbackVersion; }
    public Map<String, Object> getPayloadSnapshot() { return payloadSnapshot; }
    public void setPayloadSnapshot(Map<String, Object> payloadSnapshot) { this.payloadSnapshot = payloadSnapshot; }
    public StaticAnalysisSummary getStaticAnalysisSummary() { return staticAnalysisSummary; }
    public void setStaticAnalysisSummary(StaticAnalysisSummary staticAnalysisSummary) { this.staticAnalysisSummary = staticAnalysisSummary; }
    public String getRegressionRunId() { return regressionRunId; }
    public void setRegressionRunId(String regressionRunId) { this.regressionRunId = regressionRunId; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getDecisionComment() { return decisionComment; }
    public void setDecisionComment(String decisionComment) { this.decisionComment = decisionComment; }
    public Integer getResultVersionNumber() { return resultVersionNumber; }
    public void setResultVersionNumber(Integer resultVersionNumber) { this.resultVersionNumber = resultVersionNumber; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getDecidedAt() { return decidedAt; }
    public void setDecidedAt(Instant decidedAt) { this.decidedAt = decidedAt; }
}
