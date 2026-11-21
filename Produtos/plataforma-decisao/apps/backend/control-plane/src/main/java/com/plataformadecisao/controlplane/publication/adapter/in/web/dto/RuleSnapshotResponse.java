package com.plataformadecisao.controlplane.publication.adapter.in.web.dto;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.DecisionRuleResponse;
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
    Instant publishedAt
) {
}
