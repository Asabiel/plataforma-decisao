package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.AuditPolicySubdocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.ConnectorBindingSubdocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.DriftPolicySubdocument;
import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB que representa um motor Apache KIE DMN na coleção segregada {@code kie_engines}.
 */
@Document(collection = "kie_engines")
@CompoundIndex(name = "idx_kie_engines_tenant_engine_key_unique", def = "{'tenantId': 1, 'engineKey': 1}", unique = true)
@CompoundIndex(name = "idx_kie_engines_created_at_desc", def = "{'createdAt': -1}")
@CompoundIndex(name = "idx_kie_engines_name", def = "{'name': 1}")
public class KieEngineDocument {

    @Id
    private String id;

    private String tenantId = "default";

    private String engineKey;

    private String engineType;
    private String name;
    private String description;
    private String modelNamespace;
    private String modelName;
    private Integer latestPublishedVersion;
    private Integer publishedVersionSequence;
    private Boolean blockOnStaticAnalysisErrors;
    private Boolean regressionGateEnabled;
    private Boolean fourEyesRequired;
    private AuditPolicySubdocument auditPolicy;
    private DriftPolicySubdocument driftPolicy;
    private List<ConnectorBindingSubdocument> connectorBindings;

    @Version
    private Long version;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public KieEngineDocument() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getEngineKey() {
        return engineKey;
    }

    public void setEngineKey(String engineKey) {
        this.engineKey = engineKey;
    }

    public String getEngineType() {
        return engineType;
    }

    public void setEngineType(String engineType) {
        this.engineType = engineType;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getModelNamespace() {
        return modelNamespace;
    }

    public void setModelNamespace(String modelNamespace) {
        this.modelNamespace = modelNamespace;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public Integer getLatestPublishedVersion() {
        return latestPublishedVersion;
    }

    public void setLatestPublishedVersion(Integer latestPublishedVersion) {
        this.latestPublishedVersion = latestPublishedVersion;
    }

    public Integer getPublishedVersionSequence() {
        return publishedVersionSequence;
    }

    public void setPublishedVersionSequence(Integer publishedVersionSequence) {
        this.publishedVersionSequence = publishedVersionSequence;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Boolean getBlockOnStaticAnalysisErrors() {
        return blockOnStaticAnalysisErrors;
    }

    public void setBlockOnStaticAnalysisErrors(Boolean blockOnStaticAnalysisErrors) {
        this.blockOnStaticAnalysisErrors = blockOnStaticAnalysisErrors;
    }

    public Boolean getRegressionGateEnabled() {
        return regressionGateEnabled;
    }

    public void setRegressionGateEnabled(Boolean regressionGateEnabled) {
        this.regressionGateEnabled = regressionGateEnabled;
    }

    public Boolean getFourEyesRequired() {
        return fourEyesRequired;
    }

    public void setFourEyesRequired(Boolean fourEyesRequired) {
        this.fourEyesRequired = fourEyesRequired;
    }

    public AuditPolicySubdocument getAuditPolicy() {
        return auditPolicy;
    }

    public void setAuditPolicy(AuditPolicySubdocument auditPolicy) {
        this.auditPolicy = auditPolicy;
    }

    public DriftPolicySubdocument getDriftPolicy() {
        return driftPolicy;
    }

    public void setDriftPolicy(DriftPolicySubdocument driftPolicy) {
        this.driftPolicy = driftPolicy;
    }

    public List<ConnectorBindingSubdocument> getConnectorBindings() {
        return connectorBindings;
    }

    public void setConnectorBindings(List<ConnectorBindingSubdocument> connectorBindings) {
        this.connectorBindings = connectorBindings;
    }
}
