package com.plataformadecisao.controlplane.engine.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB que representa um motor de decisão na coleção {@code engines}.
 */
@Document(collection = "engines")
@CompoundIndex(name = "idx_engines_tenant_engine_key_unique", def = "{'tenantId': 1, 'engineKey': 1}", unique = true)
@CompoundIndex(name = "idx_engines_created_at_desc", def = "{'createdAt': -1}")
@CompoundIndex(name = "idx_engines_name", def = "{'name': 1}")
public class EngineDocument {

    @Id
    private String id;

    private String tenantId = "default";

    private String engineKey;

    private String name;
    private String description;
    private List<InputFieldSubdocument> inputFields;
    private List<OutputFieldSubdocument> outputFields;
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

    public EngineDocument() {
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

    public List<InputFieldSubdocument> getInputFields() {
        return inputFields;
    }

    public void setInputFields(List<InputFieldSubdocument> inputFields) {
        this.inputFields = inputFields;
    }

    public List<OutputFieldSubdocument> getOutputFields() {
        return outputFields;
    }

    public void setOutputFields(List<OutputFieldSubdocument> outputFields) {
        this.outputFields = outputFields;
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

    public static class DriftPolicySubdocument {
        private Boolean enabled;
        private String primaryOutputField;
        private Integer baselineWindowHours;
        private Integer currentWindowHours;
        private Double maxDeltaPercent;
        private Integer minSamples;
        private Integer deadRuleWindowDays;

        public DriftPolicySubdocument() {}

        public DriftPolicySubdocument(Boolean enabled, String primaryOutputField, Integer baselineWindowHours,
                                      Integer currentWindowHours, Double maxDeltaPercent, Integer minSamples, Integer deadRuleWindowDays) {
            this.enabled = enabled;
            this.primaryOutputField = primaryOutputField;
            this.baselineWindowHours = baselineWindowHours;
            this.currentWindowHours = currentWindowHours;
            this.maxDeltaPercent = maxDeltaPercent;
            this.minSamples = minSamples;
            this.deadRuleWindowDays = deadRuleWindowDays;
        }

        public Boolean getEnabled() { return enabled; }
        public void setEnabled(Boolean enabled) { this.enabled = enabled; }
        public String getPrimaryOutputField() { return primaryOutputField; }
        public void setPrimaryOutputField(String primaryOutputField) { this.primaryOutputField = primaryOutputField; }
        public Integer getBaselineWindowHours() { return baselineWindowHours; }
        public void setBaselineWindowHours(Integer baselineWindowHours) { this.baselineWindowHours = baselineWindowHours; }
        public Integer getCurrentWindowHours() { return currentWindowHours; }
        public void setCurrentWindowHours(Integer currentWindowHours) { this.currentWindowHours = currentWindowHours; }
        public Double getMaxDeltaPercent() { return maxDeltaPercent; }
        public void setMaxDeltaPercent(Double maxDeltaPercent) { this.maxDeltaPercent = maxDeltaPercent; }
        public Integer getMinSamples() { return minSamples; }
        public void setMinSamples(Integer minSamples) { this.minSamples = minSamples; }
        public Integer getDeadRuleWindowDays() { return deadRuleWindowDays; }
        public void setDeadRuleWindowDays(Integer deadRuleWindowDays) { this.deadRuleWindowDays = deadRuleWindowDays; }
    }

    public static class ConnectorBindingSubdocument {
        private String connectorKey;
        private Integer order;
        private Boolean enabled;
        private Map<String, String> fieldMappings;

        public ConnectorBindingSubdocument() {}

        public ConnectorBindingSubdocument(String connectorKey, Integer order, Boolean enabled, Map<String, String> fieldMappings) {
            this.connectorKey = connectorKey;
            this.order = order;
            this.enabled = enabled;
            this.fieldMappings = fieldMappings;
        }

        public String getConnectorKey() { return connectorKey; }
        public void setConnectorKey(String connectorKey) { this.connectorKey = connectorKey; }
        public Integer getOrder() { return order; }
        public void setOrder(Integer order) { this.order = order; }
        public Boolean getEnabled() { return enabled; }
        public void setEnabled(Boolean enabled) { this.enabled = enabled; }
        public Map<String, String> getFieldMappings() { return fieldMappings; }
        public void setFieldMappings(Map<String, String> fieldMappings) { this.fieldMappings = fieldMappings; }
    }

    public static class AuditPolicySubdocument {
        private Boolean enabled;
        private Double sampleRate;
        private Integer retentionDays;
        private String maskingMode;
        private List<String> maskedFields;

        public AuditPolicySubdocument() {
        }

        public AuditPolicySubdocument(Boolean enabled, Double sampleRate, Integer retentionDays, String maskingMode, List<String> maskedFields) {
            this.enabled = enabled;
            this.sampleRate = sampleRate;
            this.retentionDays = retentionDays;
            this.maskingMode = maskingMode;
            this.maskedFields = maskedFields;
        }

        public Boolean getEnabled() { return enabled; }
        public void setEnabled(Boolean enabled) { this.enabled = enabled; }
        public Double getSampleRate() { return sampleRate; }
        public void setSampleRate(Double sampleRate) { this.sampleRate = sampleRate; }
        public Integer getRetentionDays() { return retentionDays; }
        public void setRetentionDays(Integer retentionDays) { this.retentionDays = retentionDays; }
        public String getMaskingMode() { return maskingMode; }
        public void setMaskingMode(String maskingMode) { this.maskingMode = maskingMode; }
        public List<String> getMaskedFields() { return maskedFields; }
        public void setMaskedFields(List<String> maskedFields) { this.maskedFields = maskedFields; }
    }

    public static class InputFieldSubdocument {

        private String name;
        private String type;
        private boolean required;
        private String description;
        private Boolean pii;

        public InputFieldSubdocument() {
        }

        public InputFieldSubdocument(String name, String type, boolean required, String description) {
            this(name, type, required, description, false);
        }

        public InputFieldSubdocument(String name, String type, boolean required, String description, Boolean pii) {
            this.name = name;
            this.type = type;
            this.required = required;
            this.description = description;
            this.pii = pii;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public boolean isRequired() {
            return required;
        }

        public void setRequired(boolean required) {
            this.required = required;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public Boolean getPii() {
            return pii;
        }

        public void setPii(Boolean pii) {
            this.pii = pii;
        }
    }

    public static class OutputFieldSubdocument {

        private String name;
        private String type;
        private String description;
        private Boolean pii;

        public OutputFieldSubdocument() {
        }

        public OutputFieldSubdocument(String name, String type, String description) {
            this(name, type, description, false);
        }

        public OutputFieldSubdocument(String name, String type, String description, Boolean pii) {
            this.name = name;
            this.type = type;
            this.description = description;
            this.pii = pii;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public Boolean getPii() {
            return pii;
        }

        public void setPii(Boolean pii) {
            this.pii = pii;
        }
    }
}
