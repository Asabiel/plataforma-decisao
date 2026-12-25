package com.plataformadecisao.controlplane.publication.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.EngineWebMapper;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.publication.adapter.in.web.dto.ContractSnapshotResponse;
import com.plataformadecisao.controlplane.publication.adapter.in.web.dto.PublishRuleRequest;
import com.plataformadecisao.controlplane.publication.adapter.in.web.dto.RuleSnapshotResponse;
import com.plataformadecisao.controlplane.publication.adapter.in.web.dto.RuleVersionSummaryResponse;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleCommand;
import com.plataformadecisao.controlplane.publication.domain.model.PublishedVersionsPage;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.model.RuleVersionSummary;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.RuleDraftWebMapper;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapeia payloads HTTP do contexto {@code publication} reutilizando mappers de contrato e regras.
 */
@Component
public class RulePublicationWebMapper {

    public PublishRuleCommand toCommand(
        String engineKey,
        PublishRuleRequest request,
        String idempotencyKey,
        String actorId,
        String correlationId
    ) {
        return new PublishRuleCommand(
            engineKey,
            request.expectedDraftVersion(),
            request.releaseNotes(),
            idempotencyKey,
            actorId,
            correlationId
        );
    }

    public RuleSnapshotResponse toSnapshotResponse(RuleSnapshot snapshot) {
        DecisionTableDefinition table = snapshot.ruleDefinition();
        ContractSnapshotResponse contractResponse = new ContractSnapshotResponse(
            EngineWebMapper.toInputResponses(snapshot.contractSnapshot()),
            EngineWebMapper.toOutputResponses(snapshot.contractSnapshot())
        );
        return new RuleSnapshotResponse(
            snapshot.id(),
            snapshot.engineKey().value(),
            snapshot.versionNumber(),
            contractResponse,
            table.ruleType(),
            table.hitPolicy(),
            RuleDraftWebMapper.toRuleResponses(table),
            table.defaultOutput(),
            snapshot.checksumSha256(),
            snapshot.releaseNotes(),
            snapshot.publicationDispatch().status(),
            snapshot.publishedBy(),
            snapshot.publishedAt(),
            snapshot.rollbackOfVersion(),
            snapshot.rollbackReason(),
            snapshot.staticAnalysisSummary(),
            snapshot.approvedBy(),
            snapshot.auditPolicy(),
            snapshot.promotedFromExperimentId()
        );
    }

    public PagedResponse<RuleVersionSummaryResponse> toVersionsPage(PublishedVersionsPage page) {
        List<RuleVersionSummaryResponse> items = page.items().stream()
            .map(RulePublicationWebMapper::toSummaryResponse)
            .toList();
        return new PagedResponse<>(
            items,
            page.page(),
            page.size(),
            page.totalElements(),
            page.totalPages()
        );
    }

    private static RuleVersionSummaryResponse toSummaryResponse(RuleVersionSummary summary) {
        return new RuleVersionSummaryResponse(
            summary.id(),
            summary.engineKey(),
            summary.versionNumber(),
            summary.checksumSha256(),
            summary.releaseNotes(),
            summary.publicationStatus(),
            summary.publishedBy(),
            summary.publishedAt(),
            summary.ruleCount(),
            summary.activeRuleCount(),
            summary.rollbackOfVersion(),
            summary.rollbackReason(),
            summary.staticAnalysisSummary(),
            summary.approvedBy()
        );
    }
}
