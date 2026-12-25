package com.plataformadecisao.controlplane.analytics.adapter.out.persistence;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "analytics_processed_events")
public class AnalyticsProcessedEventDocument {

    @Id
    private String decisionId;

    @Indexed(name = "idx_analytics_processed_ttl", expireAfter = "0s")
    private Instant expiresAt;

    public AnalyticsProcessedEventDocument() {}

    public AnalyticsProcessedEventDocument(String decisionId, Instant expiresAt) {
        this.decisionId = decisionId;
        this.expiresAt = expiresAt;
    }

    public String getDecisionId() { return decisionId; }
    public void setDecisionId(String decisionId) { this.decisionId = decisionId; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
}
