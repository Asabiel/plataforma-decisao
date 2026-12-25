package com.plataformadecisao.controlplane.publication.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EnginePersistenceMapper;
import com.plataformadecisao.controlplane.publication.adapter.out.persistence.RuleSnapshotDocument.ContractSnapshotSubdocument;
import com.plataformadecisao.controlplane.publication.adapter.out.persistence.RuleSnapshotDocument.PublicationDispatchSubdocument;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftPersistenceMapper;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.DecisionTableDefinition;

/**
 * Mapeia {@link RuleSnapshot} para {@link RuleSnapshotDocument} reutilizando os helpers de contrato e {@link org.bson.types.Decimal128}.
 */
public class RuleSnapshotPersistenceMapper {

    public RuleSnapshotDocument toDocument(RuleSnapshot snapshot) {
        DecisionTableDefinition table = snapshot.ruleDefinition();
        ContractSnapshotSubdocument contractDoc = new ContractSnapshotSubdocument(
            EnginePersistenceMapper.toInputSubdocuments(snapshot.contractSnapshot()),
            EnginePersistenceMapper.toOutputSubdocuments(snapshot.contractSnapshot())
        );
        PublicationDispatch dispatch = snapshot.publicationDispatch();
        PublicationDispatchSubdocument dispatchDoc = new PublicationDispatchSubdocument(
            dispatch.eventId(),
            dispatch.status().name(),
            dispatch.attempts(),
            dispatch.lastAttemptAt(),
            dispatch.publishedToKafkaAt(),
            dispatch.lastError()
        );

        RuleSnapshotDocument doc = new RuleSnapshotDocument(
            snapshot.id(),
            snapshot.engineKey().value(),
            snapshot.versionNumber(),
            contractDoc,
            table.ruleType(),
            table.hitPolicy().name(),
            RuleDraftPersistenceMapper.toRuleSubdocuments(table),
            RuleDraftPersistenceMapper.toMongoMap(table.defaultOutput()),
            snapshot.checksumSha256(),
            snapshot.releaseNotes(),
            snapshot.publishedAt(),
            snapshot.publishedBy(),
            dispatchDoc
        );
        doc.setRollbackOfVersion(snapshot.rollbackOfVersion());
        doc.setRollbackReason(snapshot.rollbackReason());
        doc.setStaticAnalysisSummary(snapshot.staticAnalysisSummary());
        doc.setApprovedBy(snapshot.approvedBy());
        doc.setAuditPolicy(EnginePersistenceMapper.toAuditSubdocument(snapshot.auditPolicy()));
        doc.setPromotedFromExperimentId(snapshot.promotedFromExperimentId());
        return doc;
    }

    public RuleSnapshot toDomain(RuleSnapshotDocument doc) {
        ContractSnapshotSubdocument contractDoc = doc.getContractSnapshot();
        EngineContract contract = EnginePersistenceMapper.toContract(
            contractDoc == null ? null : contractDoc.getInputFields(),
            contractDoc == null ? null : contractDoc.getOutputFields()
        );
        DecisionTableDefinition table = RuleDraftPersistenceMapper.toDecisionTable(
            doc.getHitPolicy(),
            doc.getRules(),
            doc.getDefaultOutput()
        );
        PublicationDispatchSubdocument dispatchDoc = doc.getPublicationDispatch();
        PublicationDispatch dispatch = new PublicationDispatch(
            dispatchDoc.getEventId(),
            PublicationDispatchStatus.valueOf(dispatchDoc.getStatus()),
            dispatchDoc.getAttempts(),
            dispatchDoc.getLastAttemptAt(),
            dispatchDoc.getPublishedToKafkaAt(),
            dispatchDoc.getLastError()
        );

        return new RuleSnapshot(
            doc.getId(),
            new EngineKey(doc.getEngineKey()),
            doc.getVersionNumber(),
            contract,
            table,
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
}
