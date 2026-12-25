package com.plataformadecisao.controlplane.experiment.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Comparações/divergências registradas no modo SHADOW em {@code shadow_comparisons} com TTL de 30 dias (RN-023).
 */
@Document(collection = "shadow_comparisons")
public class ShadowComparisonDocument {

    @Id
    private String id;
    private String experimentId;
    private String engineType;
    private String engineKey;
    private String decisionId;
    private int championVersion;
    private int challengerVersion;
    private boolean divergent;
    private Map<String, Object> championSummary;
    private Map<String, Object> challengerSummary;
    private List<String> diffFields;
    private double championTimeMs;
    private double challengerTimeMs;
    private Instant occurredAt;

    public ShadowComparisonDocument() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getExperimentId() { return experimentId; }
    public void setExperimentId(String experimentId) { this.experimentId = experimentId; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public String getDecisionId() { return decisionId; }
    public void setDecisionId(String decisionId) { this.decisionId = decisionId; }
    public int getChampionVersion() { return championVersion; }
    public void setChampionVersion(int championVersion) { this.championVersion = championVersion; }
    public int getChallengerVersion() { return challengerVersion; }
    public void setChallengerVersion(int challengerVersion) { this.challengerVersion = challengerVersion; }
    public boolean isDivergent() { return divergent; }
    public void setDivergent(boolean divergent) { this.divergent = divergent; }
    public Map<String, Object> getChampionSummary() { return championSummary; }
    public void setChampionSummary(Map<String, Object> championSummary) { this.championSummary = championSummary; }
    public Map<String, Object> getChallengerSummary() { return challengerSummary; }
    public void setChallengerSummary(Map<String, Object> challengerSummary) { this.challengerSummary = challengerSummary; }
    public List<String> getDiffFields() { return diffFields; }
    public void setDiffFields(List<String> diffFields) { this.diffFields = diffFields; }
    public double getChampionTimeMs() { return championTimeMs; }
    public void setChampionTimeMs(double championTimeMs) { this.championTimeMs = championTimeMs; }
    public double getChallengerTimeMs() { return challengerTimeMs; }
    public void setChallengerTimeMs(double challengerTimeMs) { this.challengerTimeMs = challengerTimeMs; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }
}
