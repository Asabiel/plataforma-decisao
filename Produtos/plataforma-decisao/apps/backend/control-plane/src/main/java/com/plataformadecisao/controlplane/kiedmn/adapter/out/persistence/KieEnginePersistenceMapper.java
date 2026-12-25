package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EnginePersistenceMapper;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.GovernancePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.RegressionGatePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.StaticAnalysisPolicy;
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
        doc.setBlockOnStaticAnalysisErrors(domain.policies().staticAnalysisPolicy().blockOnErrors());
        doc.setRegressionGateEnabled(domain.policies().regressionGatePolicy().enabled());
        doc.setFourEyesRequired(domain.policies().governancePolicy().fourEyesRequired());
        doc.setAuditPolicy(EnginePersistenceMapper.toAuditSubdocument(domain.policies().auditPolicy()));
        doc.setDriftPolicy(EnginePersistenceMapper.toDriftSubdocument(domain.policies().driftPolicy()));
        return doc;
    }

    public KieEngine toDomain(KieEngineDocument doc) {
        EngineType type = doc.getEngineType() == null
            ? EngineType.APACHE_KIE_DMN
            : EngineType.valueOf(doc.getEngineType());
        EnginePolicies policies = new EnginePolicies(
            new StaticAnalysisPolicy(Boolean.TRUE.equals(doc.getBlockOnStaticAnalysisErrors())),
            new RegressionGatePolicy(Boolean.TRUE.equals(doc.getRegressionGateEnabled())),
            new GovernancePolicy(Boolean.TRUE.equals(doc.getFourEyesRequired())),
            EnginePersistenceMapper.toAuditPolicy(doc.getAuditPolicy()),
            EnginePersistenceMapper.toDriftPolicy(doc.getDriftPolicy())
        );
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
            doc.getUpdatedAt(),
            policies
        );
    }
}
