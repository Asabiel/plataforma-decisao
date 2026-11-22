package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Mapeia o agregado {@link KieEngine} para {@link KieEngineDocument} e vice-versa.
 */
public class KieEnginePersistenceMapper {

    public KieEngineDocument toDocument(KieEngine domain) {
        KieEngineDocument doc = new KieEngineDocument();
        doc.setId(domain.id());
        doc.setEngineKey(domain.engineKey().value());
        doc.setEngineType(domain.engineType().name());
        doc.setName(domain.name());
        doc.setDescription(domain.description());
        doc.setModelNamespace(domain.modelNamespace());
        doc.setModelName(domain.modelName());
        doc.setLatestPublishedVersion(domain.latestPublishedVersion());
        doc.setVersion(domain.version());
        doc.setCreatedAt(domain.createdAt());
        doc.setUpdatedAt(domain.updatedAt());
        return doc;
    }

    public KieEngine toDomain(KieEngineDocument doc) {
        EngineType type = doc.getEngineType() == null
            ? EngineType.APACHE_KIE_DMN
            : EngineType.valueOf(doc.getEngineType());
        return new KieEngine(
            doc.getId(),
            new EngineKey(doc.getEngineKey()),
            type,
            doc.getName(),
            doc.getDescription(),
            doc.getModelNamespace(),
            doc.getModelName(),
            doc.getLatestPublishedVersion(),
            doc.getVersion(),
            doc.getCreatedAt(),
            doc.getUpdatedAt()
        );
    }
}
