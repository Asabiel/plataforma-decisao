package com.plataformadecisao.controlplane.ruleset.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB que representa o rascunho de regras na coleção {@code rule_drafts}.
 */
@Document(collection = "rule_drafts")
@CompoundIndex(name = "idx_rule_drafts_tenant_engine_key_unique", def = "{'tenantId': 1, 'engineKey': 1}", unique = true)
@CompoundIndex(name = "idx_rule_drafts_updated_at_desc", def = "{'updatedAt': -1}")
public class RuleDraftDocument {

    @Id
    private String id;

    private String tenantId = "default";

    private String engineKey;
    private String ruleType;
    private String hitPolicy;
    private List<DecisionRuleSubdocument> rules;
    private Map<String, Object> defaultOutput;
    private Integer basedOnVersion;

    @Version
    private Long version;

    private String updatedBy;
    private Instant createdAt;
    private Instant updatedAt;

    public RuleDraftDocument() {
    }

    public RuleDraftDocument(
        String id,
        String engineKey,
        String ruleType,
        String hitPolicy,
        List<DecisionRuleSubdocument> rules,
        Map<String, Object> defaultOutput,
        Integer basedOnVersion,
        Long version,
        String updatedBy,
        Instant createdAt,
        Instant updatedAt
    ) {
        this.id = id;
        this.engineKey = engineKey;
        this.ruleType = ruleType;
        this.hitPolicy = hitPolicy;
        this.rules = rules;
        this.defaultOutput = defaultOutput;
        this.basedOnVersion = basedOnVersion;
        this.version = version;
        this.updatedBy = updatedBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getEngineKey() {
        return engineKey;
    }

    public void setEngineKey(String engineKey) {
        this.engineKey = engineKey;
    }

    public String getRuleType() {
        return ruleType;
    }

    public void setRuleType(String ruleType) {
        this.ruleType = ruleType;
    }

    public String getHitPolicy() {
        return hitPolicy;
    }

    public void setHitPolicy(String hitPolicy) {
        this.hitPolicy = hitPolicy;
    }

    public List<DecisionRuleSubdocument> getRules() {
        return rules;
    }

    public void setRules(List<DecisionRuleSubdocument> rules) {
        this.rules = rules;
    }

    public Map<String, Object> getDefaultOutput() {
        return defaultOutput;
    }

    public void setDefaultOutput(Map<String, Object> defaultOutput) {
        this.defaultOutput = defaultOutput;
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

    public record DecisionRuleSubdocument(
        String id,
        int order,
        int priority,
        String description,
        boolean enabled,
        List<RuleConditionSubdocument> conditions,
        Map<String, Object> outputs
    ) {
    }

    public record RuleConditionSubdocument(
        String field,
        String operator,
        Object value
    ) {
    }
}
