package com.plataformadecisao.controlplane.publication.adapter.in.web.dto;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.DecisionRuleResponse;
import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.rule.HitPolicy;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Representação REST completa e somente leitura de um snapshot publicado de regras.
 */
public record RuleSnapshotResponse(
    String id,
    String engineKey,
    int versionNumber,
    ContractSnapshotResponse contractSnapshot,
    String ruleType,
    HitPolicy hitPolicy,
    List<DecisionRuleResponse> rules,
    Map<String, Object> defaultOutput,
    String checksumSha256,
    String releaseNotes,
    PublicationDispatchStatus publicationStatus,
    String publishedBy,
    Instant publishedAt,
    Integer rollbackOfVersion,
    String rollbackReason,
    StaticAnalysisSummary staticAnalysisSummary,
    String approvedBy,
    AuditPolicy auditPolicy,
    String promotedFromExperimentId
) {
    public RuleSnapshotResponse(
        String id,
        String engineKey,
        int versionNumber,
        ContractSnapshotResponse contractSnapshot,
        String ruleType,
        HitPolicy hitPolicy,
        List<DecisionRuleResponse> rules,
        Map<String, Object> defaultOutput,
        String checksumSha256,
        String releaseNotes,
        PublicationDispatchStatus publicationStatus,
        String publishedBy,
        Instant publishedAt
    ) {
        this(id, engineKey, versionNumber, contractSnapshot, ruleType, hitPolicy, rules, defaultOutput,
            checksumSha256, releaseNotes, publicationStatus, publishedBy, publishedAt, null, null, null, null,
            AuditPolicy.DEFAULT, null);
    }

    public RuleSnapshotResponse(
        String id,
        String engineKey,
        int versionNumber,
        ContractSnapshotResponse contractSnapshot,
        String ruleType,
        HitPolicy hitPolicy,
        List<DecisionRuleResponse> rules,
        Map<String, Object> defaultOutput,
        String checksumSha256,
        String releaseNotes,
        PublicationDispatchStatus publicationStatus,
        String publishedBy,
        Instant publishedAt,
        Integer rollbackOfVersion,
        String rollbackReason,
        StaticAnalysisSummary staticAnalysisSummary,
        String approvedBy
    ) {
        this(id, engineKey, versionNumber, contractSnapshot, ruleType, hitPolicy, rules, defaultOutput,
            checksumSha256, releaseNotes, publicationStatus, publishedBy, publishedAt,
            rollbackOfVersion, rollbackReason, staticAnalysisSummary, approvedBy, AuditPolicy.DEFAULT, null);
    }
}
