package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnDraftDocument.ModelSummarySubdocument;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Mapeia o agregado {@link KieDmnDraft} para {@link KieDmnDraftDocument} e vice-versa.
 */
public class KieDmnDraftPersistenceMapper {

    public KieDmnDraftDocument toDocument(KieDmnDraft domain) {
        KieDmnDraftDocument doc = new KieDmnDraftDocument();
        doc.setId(domain.id());
        doc.setEngineKey(domain.engineKey().value());
        doc.setDmnXml(domain.dmnXml());
        doc.setModelSummary(new ModelSummarySubdocument(
            domain.modelSummary().modelNamespace(),
            domain.modelSummary().modelName(),
            domain.modelSummary().decisionNames(),
            domain.modelSummary().inputDataNames()
        ));
        doc.setXmlSizeBytes(domain.xmlSizeBytes());
        doc.setBasedOnVersion(domain.basedOnVersion());
        doc.setVersion(domain.version());
        doc.setUpdatedBy(domain.updatedBy());
        doc.setCreatedAt(domain.createdAt());
        doc.setUpdatedAt(domain.updatedAt());
        return doc;
    }

    public KieDmnDraft toDomain(KieDmnDraftDocument doc) {
        ModelSummarySubdocument sub = doc.getModelSummary();
        KieDmnModelSummary summary = new KieDmnModelSummary(
            sub.getModelNamespace(),
            sub.getModelName(),
            sub.getDecisionNames(),
            sub.getInputDataNames()
        );
        return new KieDmnDraft(
            doc.getId(),
            new EngineKey(doc.getEngineKey()),
            doc.getDmnXml(),
            summary,
            doc.getXmlSizeBytes(),
            doc.getBasedOnVersion(),
            doc.getVersion(),
            doc.getUpdatedBy(),
            doc.getCreatedAt(),
            doc.getUpdatedAt()
        );
    }
}
