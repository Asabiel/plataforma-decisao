package com.plataformadecisao.controlplane.governance.domain.model;

import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * Solicitação de mudança sujeita a aprovação 4-olhos (Maker-Checker) (US-021, RN-022).
 */
public record ChangeRequest(
    String id,
    String engineType,
    String engineKey,
    ChangeRequestType type,
    ChangeRequestStatus status,
    String requesterId,
    String requesterName,
    String approverId,
    String approverName,
    Long targetDraftVersion,
    String targetChecksumSha256,
    Integer targetRollbackVersion,
    Map<String, Object> payloadSnapshot,
    StaticAnalysisSummary staticAnalysisSummary,
    String regressionRunId,
    String reason,
    String decisionComment,
    Integer resultVersionNumber,
    String failureReason,
    Long version,
    Instant createdAt,
    Instant decidedAt
) {
    public ChangeRequest {
        Objects.requireNonNull(id, "id é obrigatório.");
        Objects.requireNonNull(engineType, "engineType é obrigatório.");
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        Objects.requireNonNull(type, "type é obrigatório.");
        Objects.requireNonNull(status, "status é obrigatório.");
        Objects.requireNonNull(requesterId, "requesterId é obrigatório.");
        requesterName = (requesterName == null || requesterName.isBlank()) ? requesterId : requesterName.trim();
        payloadSnapshot = payloadSnapshot == null ? Map.of() : Map.copyOf(payloadSnapshot);
        Objects.requireNonNull(createdAt, "createdAt é obrigatório.");
    }

    public boolean isPending() {
        return status == ChangeRequestStatus.PENDING_APPROVAL;
    }

    public ChangeRequest markExecuted(ActorPrincipal approver, String comment, Integer resultVersion, Instant now) {
        return new ChangeRequest(
            id, engineType, engineKey, type, ChangeRequestStatus.EXECUTED,
            requesterId, requesterName, approver.actorId(), approver.displayName(),
            targetDraftVersion, targetChecksumSha256, targetRollbackVersion,
            payloadSnapshot, staticAnalysisSummary, regressionRunId, reason,
            comment, resultVersion, null, version, createdAt, now
        );
    }

    public ChangeRequest markFailed(ActorPrincipal approver, String comment, String error, Instant now) {
        return new ChangeRequest(
            id, engineType, engineKey, type, ChangeRequestStatus.FAILED,
            requesterId, requesterName, approver.actorId(), approver.displayName(),
            targetDraftVersion, targetChecksumSha256, targetRollbackVersion,
            payloadSnapshot, staticAnalysisSummary, regressionRunId, reason,
            comment, null, error, version, createdAt, now
        );
    }

    public ChangeRequest markRejected(ActorPrincipal approver, String comment, Instant now) {
        return new ChangeRequest(
            id, engineType, engineKey, type, ChangeRequestStatus.REJECTED,
            requesterId, requesterName, approver.actorId(), approver.displayName(),
            targetDraftVersion, targetChecksumSha256, targetRollbackVersion,
            payloadSnapshot, staticAnalysisSummary, regressionRunId, reason,
            comment, null, null, version, createdAt, now
        );
    }

    public ChangeRequest markCancelled(Instant now) {
        return new ChangeRequest(
            id, engineType, engineKey, type, ChangeRequestStatus.CANCELLED,
            requesterId, requesterName, approverId, approverName,
            targetDraftVersion, targetChecksumSha256, targetRollbackVersion,
            payloadSnapshot, staticAnalysisSummary, regressionRunId, reason,
            decisionComment, resultVersionNumber, failureReason, version, createdAt, now
        );
    }
}
