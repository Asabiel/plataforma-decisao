package com.plataformadecisao.controlplane.audit.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB na coleção {@code decision_audit_logs} com TTL dinâmico via {@code expiresAt} (RN-025).
 */
@Document(collection = "decision_audit_logs")
public class DecisionAuditDocument {

    @Id
    private String id;
    private String correlationId;
    private String engineType;
    private String engineKey;
    private int ruleVersion;
    private String variant;
    private String instanceId;
    private boolean matched;
    private String appliedRuleId;
    private boolean hasErrors;
    private double evaluationTimeMs;
    private Map<String, Object> inputMasked;
    private Map<String, Object> outputMasked;
    private List<Map<String, Object>> trace;
    private Instant evaluatedAt;
    private Instant expiresAt;

    public DecisionAuditDocument() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public int getRuleVersion() { return ruleVersion; }
    public void setRuleVersion(int ruleVersion) { this.ruleVersion = ruleVersion; }
    public String getVariant() { return variant; }
    public void setVariant(String variant) { this.variant = variant; }
    public String getInstanceId() { return instanceId; }
    public void setInstanceId(String instanceId) { this.instanceId = instanceId; }
    public boolean isMatched() { return matched; }
    public void setMatched(boolean matched) { this.matched = matched; }
    public String getAppliedRuleId() { return appliedRuleId; }
    public void setAppliedRuleId(String appliedRuleId) { this.appliedRuleId = appliedRuleId; }
    public boolean isHasErrors() { return hasErrors; }
    public void setHasErrors(boolean hasErrors) { this.hasErrors = hasErrors; }
    public double getEvaluationTimeMs() { return evaluationTimeMs; }
    public void setEvaluationTimeMs(double evaluationTimeMs) { this.evaluationTimeMs = evaluationTimeMs; }
    public Map<String, Object> getInputMasked() { return inputMasked; }
    public void setInputMasked(Map<String, Object> inputMasked) { this.inputMasked = inputMasked; }
    public Map<String, Object> getOutputMasked() { return outputMasked; }
    public void setOutputMasked(Map<String, Object> outputMasked) { this.outputMasked = outputMasked; }
    public List<Map<String, Object>> getTrace() { return trace; }
    public void setTrace(List<Map<String, Object>> trace) { this.trace = trace; }
    public Instant getEvaluatedAt() { return evaluatedAt; }
    public void setEvaluatedAt(Instant evaluatedAt) { this.evaluatedAt = evaluatedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
}
