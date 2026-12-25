package com.plataformadecisao.controlplane.kiedmn.adapter.out.messaging;

import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnModelSummaryResponse;
import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.core.audit.AuditPolicy;
import java.time.Instant;

/**
 * Envelope de evento Kafka publicado em {@code plataforma-decisao.kie.rules.published.v1} (US-012, RN-007, RN-019, RN-022).
 */
public record KieDmnPublishedEventEnvelope(
    String eventId,
    String eventType,
    String eventVersion,
    Instant occurredAt,
    String source,
    String correlationId,
    String aggregateId,
    EventPayload payload
) {

    public static final String EVENT_TYPE = "plataforma-decisao.kie.rules.published";
    public static final String EVENT_VERSION = "1.0";
    public static final String EVENT_SOURCE = "control-plane";

    public static KieDmnPublishedEventEnvelope from(KieDmnSnapshot snapshot, String correlationId) {
        KieDmnModelSummaryResponse summary = new KieDmnModelSummaryResponse(
            snapshot.modelSummary().modelNamespace(),
            snapshot.modelSummary().modelName(),
            snapshot.modelSummary().decisionNames(),
            snapshot.modelSummary().inputDataNames()
        );
        EventPayload payload = new EventPayload(
            snapshot.id(),
            snapshot.engineKey().value(),
            EngineType.APACHE_KIE_DMN.name(),
            snapshot.versionNumber(),
            snapshot.checksumSha256(),
            snapshot.xmlSizeBytes(),
            summary,
            snapshot.dmnXml(),
            snapshot.releaseNotes(),
            snapshot.publishedBy(),
            snapshot.publishedAt(),
            snapshot.rollbackOfVersion(),
            snapshot.rollbackReason(),
            snapshot.approvedBy(),
            snapshot.auditPolicy(),
            snapshot.promotedFromExperimentId()
        );
        return new KieDmnPublishedEventEnvelope(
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
        String engineType,
        int versionNumber,
        String checksumSha256,
        int xmlSizeBytes,
        KieDmnModelSummaryResponse modelSummary,
        String dmnXml,
        String releaseNotes,
        String publishedBy,
        Instant publishedAt,
        Integer rollbackOfVersion,
        String rollbackReason,
        String approvedBy,
        AuditPolicy auditPolicy,
        String promotedFromExperimentId
    ) {
        public EventPayload(
            String snapshotId,
            String engineKey,
            String engineType,
            int versionNumber,
            String checksumSha256,
            int xmlSizeBytes,
            KieDmnModelSummaryResponse modelSummary,
            String dmnXml,
            String releaseNotes,
            String publishedBy,
            Instant publishedAt
        ) {
            this(snapshotId, engineKey, engineType, versionNumber, checksumSha256, xmlSizeBytes,
                modelSummary, dmnXml, releaseNotes, publishedBy, publishedAt, null, null, null, AuditPolicy.DEFAULT, null);
        }

        public EventPayload(
            String snapshotId,
            String engineKey,
            String engineType,
            int versionNumber,
            String checksumSha256,
            int xmlSizeBytes,
            KieDmnModelSummaryResponse modelSummary,
            String dmnXml,
            String releaseNotes,
            String publishedBy,
            Instant publishedAt,
            Integer rollbackOfVersion,
            String rollbackReason,
            String approvedBy
        ) {
            this(snapshotId, engineKey, engineType, versionNumber, checksumSha256, xmlSizeBytes,
                modelSummary, dmnXml, releaseNotes, publishedBy, publishedAt, rollbackOfVersion, rollbackReason, approvedBy,
                AuditPolicy.DEFAULT, null);
        }
    }
}
