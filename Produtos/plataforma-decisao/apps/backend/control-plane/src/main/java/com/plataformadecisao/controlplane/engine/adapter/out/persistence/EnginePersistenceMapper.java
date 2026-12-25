package com.plataformadecisao.controlplane.engine.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.AuditPolicySubdocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.DriftPolicySubdocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.InputFieldSubdocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.OutputFieldSubdocument;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.GovernancePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.RegressionGatePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.StaticAnalysisPolicy;
import com.plataformadecisao.core.analytics.DriftPolicy;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.audit.MaskingStrategy;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.util.List;

/**
 * Mapeador explícito entre o agregado {@link DecisionEngine} e {@link EngineDocument}.
 */
public class EnginePersistenceMapper {

    public EngineDocument toDocument(DecisionEngine domain) {
        EngineDocument doc = new EngineDocument();
        doc.setId(domain.id());
        doc.setEngineKey(domain.engineKey().value());
        doc.setName(domain.name());
        doc.setDescription(domain.description());
        doc.setInputFields(toInputSubdocuments(domain.contract()));
        doc.setOutputFields(toOutputSubdocuments(domain.contract()));
        doc.setLatestPublishedVersion(domain.latestPublishedVersion());
        doc.setVersion(domain.version());
        doc.setCreatedAt(domain.createdAt());
        doc.setUpdatedAt(domain.updatedAt());
        doc.setBlockOnStaticAnalysisErrors(domain.policies().staticAnalysisPolicy().blockOnErrors());
        doc.setRegressionGateEnabled(domain.policies().regressionGatePolicy().enabled());
        doc.setFourEyesRequired(domain.policies().governancePolicy().fourEyesRequired());
        doc.setAuditPolicy(toAuditSubdocument(domain.policies().auditPolicy()));
        doc.setDriftPolicy(toDriftSubdocument(domain.policies().driftPolicy()));
        return doc;
    }

    public DecisionEngine toDomain(EngineDocument doc) {
        EnginePolicies policies = new EnginePolicies(
            new StaticAnalysisPolicy(Boolean.TRUE.equals(doc.getBlockOnStaticAnalysisErrors())),
            new RegressionGatePolicy(Boolean.TRUE.equals(doc.getRegressionGateEnabled())),
            new GovernancePolicy(Boolean.TRUE.equals(doc.getFourEyesRequired())),
            toAuditPolicy(doc.getAuditPolicy()),
            toDriftPolicy(doc.getDriftPolicy())
        );
        return new DecisionEngine(
            doc.getId(),
            new EngineKey(doc.getEngineKey()),
            doc.getName(),
            doc.getDescription(),
            toContract(doc.getInputFields(), doc.getOutputFields()),
            doc.getLatestPublishedVersion(),
            doc.getVersion(),
            doc.getCreatedAt(),
            doc.getUpdatedAt(),
            policies
        );
    }

    public static AuditPolicySubdocument toAuditSubdocument(AuditPolicy policy) {
        AuditPolicy effective = policy == null ? AuditPolicy.DEFAULT : policy;
        return new AuditPolicySubdocument(
            effective.enabled(),
            effective.sampleRate(),
            effective.retentionDays(),
            effective.maskingMode().name(),
            effective.maskedFields()
        );
    }

    public static AuditPolicy toAuditPolicy(AuditPolicySubdocument sub) {
        if (sub == null) {
            return AuditPolicy.DEFAULT;
        }
        MaskingStrategy mode = sub.getMaskingMode() == null
            ? MaskingStrategy.REDACT
            : MaskingStrategy.valueOf(sub.getMaskingMode());
        return new AuditPolicy(
            sub.getEnabled() == null || sub.getEnabled(),
            sub.getSampleRate() == null ? 1.0 : sub.getSampleRate(),
            sub.getRetentionDays() == null ? AuditPolicy.DEFAULT_RETENTION_DAYS : sub.getRetentionDays(),
            mode,
            sub.getMaskedFields() == null ? List.of() : sub.getMaskedFields()
        );
    }

    public static DriftPolicySubdocument toDriftSubdocument(DriftPolicy policy) {
        DriftPolicy effective = policy == null ? DriftPolicy.defaultPolicy() : policy;
        return new DriftPolicySubdocument(
            effective.enabled(),
            effective.primaryOutputField(),
            effective.baselineWindowHours(),
            effective.currentWindowHours(),
            effective.maxDeltaPercent(),
            effective.minSamples(),
            effective.deadRuleWindowDays()
        );
    }

    public static DriftPolicy toDriftPolicy(DriftPolicySubdocument sub) {
        if (sub == null) {
            return DriftPolicy.defaultPolicy();
        }
        return new DriftPolicy(
            Boolean.TRUE.equals(sub.getEnabled()),
            sub.getPrimaryOutputField(),
            sub.getBaselineWindowHours() == null ? 24 : sub.getBaselineWindowHours(),
            sub.getCurrentWindowHours() == null ? 1 : sub.getCurrentWindowHours(),
            sub.getMaxDeltaPercent() == null ? 15.0 : sub.getMaxDeltaPercent(),
            sub.getMinSamples() == null ? 100 : sub.getMinSamples(),
            sub.getDeadRuleWindowDays() == null ? 30 : sub.getDeadRuleWindowDays()
        );
    }

    public static List<InputFieldSubdocument> toInputSubdocuments(EngineContract contract) {
        return contract.inputFields().stream()
            .map(f -> new InputFieldSubdocument(f.name(), f.type().name(), f.required(), f.description(), f.pii()))
            .toList();
    }

    public static List<OutputFieldSubdocument> toOutputSubdocuments(EngineContract contract) {
        return contract.outputFields().stream()
            .map(f -> new OutputFieldSubdocument(f.name(), f.type().name(), f.description(), f.pii()))
            .toList();
    }

    public static EngineContract toContract(
        List<InputFieldSubdocument> inputDocs,
        List<OutputFieldSubdocument> outputDocs
    ) {
        List<InputFieldDefinition> inputFields = inputDocs == null
            ? List.of()
            : inputDocs.stream()
                .map(f -> new InputFieldDefinition(
                    f.getName(),
                    FieldType.valueOf(f.getType()),
                    f.isRequired(),
                    f.getDescription(),
                    Boolean.TRUE.equals(f.getPii())
                ))
                .toList();

        List<OutputFieldDefinition> outputFields = outputDocs == null
            ? List.of()
            : outputDocs.stream()
                .map(f -> new OutputFieldDefinition(
                    f.getName(),
                    FieldType.valueOf(f.getType()),
                    f.getDescription(),
                    Boolean.TRUE.equals(f.getPii())
                ))
                .toList();

        return new EngineContract(inputFields, outputFields);
    }
}
