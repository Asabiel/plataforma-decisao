package com.plataformadecisao.controlplane.regression.adapter.out.persistence;

import java.time.Instant;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB da coleção {@code test_scenarios} (US-020, RN-021).
 */
@Document(collection = "test_scenarios")
@CompoundIndexes({
    @CompoundIndex(name = "idx_test_scenarios_tenant_unique_name", def = "{'tenantId': 1, 'engineType': 1, 'engineKey': 1, 'name': 1}", unique = true),
    @CompoundIndex(name = "idx_test_scenarios_tenant_engine_enabled", def = "{'tenantId': 1, 'engineType': 1, 'engineKey': 1, 'enabled': 1}")
})
public class TestScenarioDocument {

    @Id
    private String id;
    private String tenantId = "default";
    private String engineType;
    private String engineKey;
    private String name;
    private String description;
    private Map<String, Object> input;
    private Map<String, Object> expectedOutput;
    private Boolean expectedMatched;
    private boolean enabled;
    private String sourceFormat;
    @Version
    private Long version;
    private String createdBy;
    private Instant createdAt;
    private Instant updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Map<String, Object> getInput() { return input; }
    public void setInput(Map<String, Object> input) { this.input = input; }
    public Map<String, Object> getExpectedOutput() { return expectedOutput; }
    public void setExpectedOutput(Map<String, Object> expectedOutput) { this.expectedOutput = expectedOutput; }
    public Boolean getExpectedMatched() { return expectedMatched; }
    public void setExpectedMatched(Boolean expectedMatched) { this.expectedMatched = expectedMatched; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getSourceFormat() { return sourceFormat; }
    public void setSourceFormat(String sourceFormat) { this.sourceFormat = sourceFormat; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
