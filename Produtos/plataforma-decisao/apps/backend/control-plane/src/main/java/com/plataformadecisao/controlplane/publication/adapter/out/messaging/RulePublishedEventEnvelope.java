package com.plataformadecisao.controlplane.publication.adapter.out.messaging;

import com.plataformadecisao.controlplane.engine.adapter.in.web.EngineWebMapper;
import com.plataformadecisao.controlplane.publication.adapter.in.web.dto.ContractSnapshotResponse;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.RuleDraftWebMapper;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.DecisionRuleResponse;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Envelope de evento Kafka publicado em {@code plataforma-decisao.rules.published.v1} (RN-007, RN-019, RN-022, ADR-0002).
 */
public record RulePublishedEventEnvelope(
    String eventId,
    String eventType,
    String eventVersion,
    Instant occurredAt,
    String source,
    String correlationId,
    String aggregateId,
    EventPayload payload
) {

    public static final String EVENT_TYPE = "plataforma-decisao.rules.published";
    public static final String EVENT_VERSION = "1.0";
    public static final String EVENT_SOURCE = "control-plane";

    public static RulePublishedEventEnvelope from(RuleSnapshot snapshot, String correlationId) {
        DecisionTableDefinition table = snapshot.ruleDefinition();
        ContractSnapshotResponse contractSnapshot = new ContractSnapshotResponse(
            EngineWebMapper.toInputResponses(snapshot.contractSnapshot()),
            EngineWebMapper.toOutputResponses(snapshot.contractSnapshot())
        );
        RuleDefinitionPayload ruleDefinition = new RuleDefinitionPayload(
            table.ruleType(),
            table.hitPolicy(),
            RuleDraftWebMapper.toRuleResponses(table),
            table.defaultOutput()
        );
        EventPayload payload = new EventPayload(
            snapshot.id(),
            snapshot.engineKey().value(),
            snapshot.versionNumber(),
            snapshot.checksumSha256(),
            snapshot.releaseNotes(),
            snapshot.publishedBy(),
            snapshot.publishedAt(),
            contractSnapshot,
            ruleDefinition,
            snapshot.rollbackOfVersion(),
            snapshot.rollbackReason(),
            snapshot.approvedBy(),
            snapshot.auditPolicy(),
            snapshot.promotedFromExperimentId()
        );
        return new RulePublishedEventEnvelope(
            snapshot.publicationDispatch().eventId(),
            EVENT_TYPE,
            EVENT_VERSION,
            snapshot.publishedAt(),
            EVENT_SOURCE,
            correlationId,
            snapshot.engineKey().value(),
            payload
        );
    }

    public record EventPayload(
        String snapshotId,
        String engineKey,
        int versionNumber,
        String checksumSha256,
        String releaseNotes,
        String publishedBy,
        Instant publishedAt,
        ContractSnapshotResponse contractSnapshot,
        RuleDefinitionPayload ruleDefinition,
        Integer rollbackOfVersion,
        String rollbackReason,
        String approvedBy,
        AuditPolicy auditPolicy,
        String promotedFromExperimentId
    ) {
        public EventPayload(
            String snapshotId,
            String engineKey,
            int versionNumber,
            String checksumSha256,
            String releaseNotes,
            String publishedBy,
            Instant publishedAt,
            ContractSnapshotResponse contractSnapshot,
            RuleDefinitionPayload ruleDefinition
        ) {
            this(snapshotId, engineKey, versionNumber, checksumSha256, releaseNotes, publishedBy, publishedAt,
                contractSnapshot, ruleDefinition, null, null, null, AuditPolicy.DEFAULT, null);
        }

        public EventPayload(
            String snapshotId,
            String engineKey,
            int versionNumber,
            String checksumSha256,
            String releaseNotes,
            String publishedBy,
            Instant publishedAt,
            ContractSnapshotResponse contractSnapshot,
            RuleDefinitionPayload ruleDefinition,
            Integer rollbackOfVersion,
            String rollbackReason,
            String approvedBy
        ) {
            this(snapshotId, engineKey, versionNumber, checksumSha256, releaseNotes, publishedBy, publishedAt,
                contractSnapshot, ruleDefinition, rollbackOfVersion, rollbackReason, approvedBy, AuditPolicy.DEFAULT, null);
        }
    }

    public record RuleDefinitionPayload(
        String ruleType,
        HitPolicy hitPolicy,
        List<DecisionRuleResponse> rules,
        Map<String, Object> defaultOutput
    ) {
    }
}
