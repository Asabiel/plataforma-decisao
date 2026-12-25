package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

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
 * Documento MongoDB que persiste o rascunho (.dmn) único de um motor DMN na coleção {@code kie_drafts}.
 */
@Document(collection = "kie_drafts")
@CompoundIndex(name = "idx_kie_drafts_tenant_engine_key_unique", def = "{'tenantId': 1, 'engineKey': 1}", unique = true)
@CompoundIndex(name = "idx_kie_drafts_updated_at_desc", def = "{'updatedAt': -1}")
public class KieDmnDraftDocument {

    @Id
    private String id;

    private String tenantId = "default";

    private String engineKey;

    private String dmnXml;
    private ModelSummarySubdocument modelSummary;
    private int xmlSizeBytes;
    private Integer basedOnVersion;

    @Version
    private Long version;

    private String updatedBy;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public KieDmnDraftDocument() {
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

    public String getDmnXml() {
        return dmnXml;
    }

    public void setDmnXml(String dmnXml) {
        this.dmnXml = dmnXml;
    }

    public ModelSummarySubdocument getModelSummary() {
        return modelSummary;
    }

    public void setModelSummary(ModelSummarySubdocument modelSummary) {
        this.modelSummary = modelSummary;
    }

    public int getXmlSizeBytes() {
        return xmlSizeBytes;
    }

    public void setXmlSizeBytes(int xmlSizeBytes) {
        this.xmlSizeBytes = xmlSizeBytes;
    }

    public Integer getBasedOnVersion() {
        return basedOnVersion;
    }

    public void setBasedOnVersion(Integer basedOnVersion) {
        this.basedOnVersion = basedOnVersion;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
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

    public static class ModelSummarySubdocument {

        private String modelNamespace;
        private String modelName;
        private List<String> decisionNames;
        private List<String> inputDataNames;

        public ModelSummarySubdocument() {
        }

        public ModelSummarySubdocument(
            String modelNamespace,
            String modelName,
            List<String> decisionNames,
            List<String> inputDataNames
        ) {
            this.modelNamespace = modelNamespace;
            this.modelName = modelName;
            this.decisionNames = decisionNames;
            this.inputDataNames = inputDataNames;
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

        public List<String> getDecisionNames() {
            return decisionNames;
        }

        public void setDecisionNames(List<String> decisionNames) {
            this.decisionNames = decisionNames;
        }

        public List<String> getInputDataNames() {
            return inputDataNames;
        }

        public void setInputDataNames(List<String> inputDataNames) {
            this.inputDataNames = inputDataNames;
        }
    }
}
