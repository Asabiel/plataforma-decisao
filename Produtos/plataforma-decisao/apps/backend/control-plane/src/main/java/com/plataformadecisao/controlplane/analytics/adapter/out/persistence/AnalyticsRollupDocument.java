package com.plataformadecisao.controlplane.analytics.adapter.out.persistence;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

@Document(collection = "decision_analytics_rollups")
@CompoundIndex(name = "idx_analytics_rollups_engine_bucket", def = "{'engineType': 1, 'engineKey': 1, 'bucketStart': -1}")
public class AnalyticsRollupDocument {

    @Id
    private String id;
    private String engineType;
    private String engineKey;
    private int ruleVersion;
    private Instant bucketStart;
    private long totalCount;
    private long shadowCount;
    private long matchedCount;
    private long unmatchedCount;
    private long errorCount;
    private double latencySumMs;
    private Map<String, Long> ruleHitCounts;
    private Map<String, Map<String, Long>> outputDistributions;

    @Indexed(name = "idx_analytics_rollups_ttl", expireAfter = "0s")
    private Instant expiresAt;

    public AnalyticsRollupDocument() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public int getRuleVersion() { return ruleVersion; }
    public void setRuleVersion(int ruleVersion) { this.ruleVersion = ruleVersion; }
    public Instant getBucketStart() { return bucketStart; }
    public void setBucketStart(Instant bucketStart) { this.bucketStart = bucketStart; }
    public long getTotalCount() { return totalCount; }
    public void setTotalCount(long totalCount) { this.totalCount = totalCount; }
    public long getShadowCount() { return shadowCount; }
    public void setShadowCount(long shadowCount) { this.shadowCount = shadowCount; }
    public long getMatchedCount() { return matchedCount; }
    public void setMatchedCount(long matchedCount) { this.matchedCount = matchedCount; }
    public long getUnmatchedCount() { return unmatchedCount; }
    public void setUnmatchedCount(long unmatchedCount) { this.unmatchedCount = unmatchedCount; }
    public long getErrorCount() { return errorCount; }
    public void setErrorCount(long errorCount) { this.errorCount = errorCount; }
    public double getLatencySumMs() { return latencySumMs; }
    public void setLatencySumMs(double latencySumMs) { this.latencySumMs = latencySumMs; }
    public Map<String, Long> getRuleHitCounts() { return ruleHitCounts; }
    public void setRuleHitCounts(Map<String, Long> ruleHitCounts) { this.ruleHitCounts = ruleHitCounts; }
    public Map<String, Map<String, Long>> getOutputDistributions() { return outputDistributions; }
    public void setOutputDistributions(Map<String, Map<String, Long>> outputDistributions) { this.outputDistributions = outputDistributions; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
}
