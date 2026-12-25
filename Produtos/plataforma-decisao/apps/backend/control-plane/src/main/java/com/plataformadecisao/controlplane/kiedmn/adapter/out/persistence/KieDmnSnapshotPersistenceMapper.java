package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EnginePersistenceMapper;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnDraftDocument.ModelSummarySubdocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnSnapshotDocument.PublicationDispatchSubdocument;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnVersionSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatchStatus;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.List;

/**
 * Mapeia o agregado {@link KieDmnSnapshot} para {@link KieDmnSnapshotDocument} e projeções resumidas.
 */
public class KieDmnSnapshotPersistenceMapper {

    public KieDmnSnapshotDocument toDocument(KieDmnSnapshot domain) {
        KieDmnSnapshotDocument doc = new KieDmnSnapshotDocument();
        doc.setId(domain.id());
        doc.setEngineKey(domain.engineKey().value());
        doc.setVersionNumber(domain.versionNumber());
        doc.setDmnXml(domain.dmnXml());
        doc.setModelSummary(new ModelSummarySubdocument(
            domain.modelSummary().modelNamespace(),
            domain.modelSummary().modelName(),
            domain.modelSummary().decisionNames(),
            domain.modelSummary().inputDataNames()
        ));
        doc.setXmlSizeBytes(domain.xmlSizeBytes());
        doc.setChecksumSha256(domain.checksumSha256());
        doc.setReleaseNotes(domain.releaseNotes());
        doc.setPublishedAt(domain.publishedAt());
        doc.setPublishedBy(domain.publishedBy());
        doc.setRollbackOfVersion(domain.rollbackOfVersion());
        doc.setRollbackReason(domain.rollbackReason());
        doc.setStaticAnalysisSummary(domain.staticAnalysisSummary());
        doc.setApprovedBy(domain.approvedBy());
        doc.setAuditPolicy(EnginePersistenceMapper.toAuditSubdocument(domain.auditPolicy()));
        doc.setPromotedFromExperimentId(domain.promotedFromExperimentId());
        doc.setPublicationDispatch(new PublicationDispatchSubdocument(
            domain.publicationDispatch().eventId(),
            domain.publicationDispatch().status().name(),
            domain.publicationDispatch().attempts(),
            domain.publicationDispatch().lastAttemptAt(),
            domain.publicationDispatch().publishedToKafkaAt(),
            domain.publicationDispatch().lastError()
        ));
        return doc;
    }

    public KieDmnSnapshot toDomain(KieDmnSnapshotDocument doc) {
        ModelSummarySubdocument sub = doc.getModelSummary();
        KieDmnModelSummary summary = new KieDmnModelSummary(
            sub.getModelNamespace(),
            sub.getModelName(),
            sub.getDecisionNames(),
            sub.getInputDataNames()
        );
        PublicationDispatchSubdocument dispatchSub = doc.getPublicationDispatch();
        KiePublicationDispatch dispatch = new KiePublicationDispatch(
            dispatchSub.getEventId(),
            KiePublicationDispatchStatus.valueOf(dispatchSub.getStatus()),
            dispatchSub.getAttempts(),
            dispatchSub.getLastAttemptAt(),
            dispatchSub.getPublishedToKafkaAt(),
            dispatchSub.getLastError()
        );
        return new KieDmnSnapshot(
            doc.getId(),
            new EngineKey(doc.getEngineKey()),
            doc.getVersionNumber(),
            doc.getDmnXml(),
            summary,
            doc.getXmlSizeBytes(),
            doc.getChecksumSha256(),
            doc.getReleaseNotes(),
            dispatch,
            doc.getPublishedBy(),
            doc.getPublishedAt(),
            doc.getRollbackOfVersion(),
            doc.getRollbackReason(),
            doc.getStaticAnalysisSummary(),
            doc.getApprovedBy(),
            EnginePersistenceMapper.toAuditPolicy(doc.getAuditPolicy()),
            doc.getPromotedFromExperimentId()
        );
    }

    public KieDmnVersionSummary toSummary(KieDmnSnapshotDocument doc) {
        ModelSummarySubdocument sub = doc.getModelSummary();
        List<String> decisions = sub.getDecisionNames() == null ? List.of() : sub.getDecisionNames();
        PublicationDispatchSubdocument dispatchSub = doc.getPublicationDispatch();
        return new KieDmnVersionSummary(
            doc.getId(),
            doc.getEngineKey(),
            doc.getVersionNumber(),
            sub.getModelNamespace(),
            sub.getModelName(),
            decisions.size(),
            doc.getXmlSizeBytes(),
            doc.getChecksumSha256(),
            doc.getReleaseNotes(),
            doc.getPublishedBy(),
            doc.getPublishedAt(),
            KiePublicationDispatchStatus.valueOf(dispatchSub.getStatus()),
            dispatchSub.getPublishedToKafkaAt(),
            doc.getRollbackOfVersion(),
            doc.getRollbackReason(),
            doc.getStaticAnalysisSummary(),
            doc.getApprovedBy()
        );
    }
}
