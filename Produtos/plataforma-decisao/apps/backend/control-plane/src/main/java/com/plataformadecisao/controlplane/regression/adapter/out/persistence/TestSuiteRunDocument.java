package com.plataformadecisao.controlplane.regression.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB da coleção {@code test_scenario_runs} com TTL de 90 dias (US-020, RN-021).
 */
@Document(collection = "test_scenario_runs")
@CompoundIndex(name = "idx_test_runs_engine_executed_desc", def = "{'engineType': 1, 'engineKey': 1, 'executedAt': -1}")
public class TestSuiteRunDocument {

    @Id
    private String id;
    private String engineType;
    private String engineKey;
    private String target;
    private Integer targetVersion;
    private String targetChecksumSha256;
    private String status;
    private int totalScenarios;
    private int passedCount;
    private int failedCount;
    private long durationMs;
    private List<RunResultSubdocument> results;
    private String executedBy;
    @Indexed(name = "idx_test_runs_ttl_90d", expireAfter = "90d")
    private Instant executedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public String getTarget() { return target; }
    public void setTarget(String target) { this.target = target; }
    public Integer getTargetVersion() { return targetVersion; }
    public void setTargetVersion(Integer targetVersion) { this.targetVersion = targetVersion; }
    public String getTargetChecksumSha256() { return targetChecksumSha256; }
    public void setTargetChecksumSha256(String targetChecksumSha256) { this.targetChecksumSha256 = targetChecksumSha256; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getTotalScenarios() { return totalScenarios; }
    public void setTotalScenarios(int totalScenarios) { this.totalScenarios = totalScenarios; }
    public int getPassedCount() { return passedCount; }
    public void setPassedCount(int passedCount) { this.passedCount = passedCount; }
    public int getFailedCount() { return failedCount; }
    public void setFailedCount(int failedCount) { this.failedCount = failedCount; }
    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
    public List<RunResultSubdocument> getResults() { return results; }
    public void setResults(List<RunResultSubdocument> results) { this.results = results; }
    public String getExecutedBy() { return executedBy; }
    public void setExecutedBy(String executedBy) { this.executedBy = executedBy; }
    public Instant getExecutedAt() { return executedAt; }
    public void setExecutedAt(Instant executedAt) { this.executedAt = executedAt; }

    public static class RunResultSubdocument {
        private String scenarioId;
        private String scenarioName;
        private boolean passed;
        private Boolean actualMatched;
        private Map<String, Object> expectedOutput;
        private Map<String, Object> actualOutput;
        private Map<String, String> fieldDiffs;
        private String errorMessage;

        public String getScenarioId() { return scenarioId; }
        public void setScenarioId(String scenarioId) { this.scenarioId = scenarioId; }
        public String getScenarioName() { return scenarioName; }
        public void setScenarioName(String scenarioName) { this.scenarioName = scenarioName; }
        public boolean isPassed() { return passed; }
        public void setPassed(boolean passed) { this.passed = passed; }
        public Boolean getActualMatched() { return actualMatched; }
        public void setActualMatched(Boolean actualMatched) { this.actualMatched = actualMatched; }
        public Map<String, Object> getExpectedOutput() { return expectedOutput; }
        public void setExpectedOutput(Map<String, Object> expectedOutput) { this.expectedOutput = expectedOutput; }
        public Map<String, Object> getActualOutput() { return actualOutput; }
        public void setActualOutput(Map<String, Object> actualOutput) { this.actualOutput = actualOutput; }
        public Map<String, String> getFieldDiffs() { return fieldDiffs; }
        public void setFieldDiffs(Map<String, String> fieldDiffs) { this.fieldDiffs = fieldDiffs; }
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    }
}
