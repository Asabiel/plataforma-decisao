package com.plataformadecisao.controlplane.analytics.adapter.out.persistence;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "drift_alerts")
@CompoundIndex(name = "idx_drift_alerts_engine_status", def = "{'engineType': 1, 'engineKey': 1, 'status': 1, 'detectedAt': -1}")
public class DriftAlertDocument {

    @Id
    private String id;
    private String engineType;
    private String engineKey;
    private String metricName;
    private String fieldValue;
    private double baselinePercent;
    private double currentPercent;
    private double deltaPercent;
    private long sampleCount;
    private String status;
    private Instant detectedAt;
    private String acknowledgedBy;
    private Instant acknowledgedAt;
    private String note;

    public DriftAlertDocument() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public String getMetricName() { return metricName; }
    public void setMetricName(String metricName) { this.metricName = metricName; }
    public String getFieldValue() { return fieldValue; }
    public void setFieldValue(String fieldValue) { this.fieldValue = fieldValue; }
    public double getBaselinePercent() { return baselinePercent; }
    public void setBaselinePercent(double baselinePercent) { this.baselinePercent = baselinePercent; }
    public double getCurrentPercent() { return currentPercent; }
    public void setCurrentPercent(double currentPercent) { this.currentPercent = currentPercent; }
    public double getDeltaPercent() { return deltaPercent; }
    public void setDeltaPercent(double deltaPercent) { this.deltaPercent = deltaPercent; }
    public long getSampleCount() { return sampleCount; }
    public void setSampleCount(long sampleCount) { this.sampleCount = sampleCount; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getDetectedAt() { return detectedAt; }
    public void setDetectedAt(Instant detectedAt) { this.detectedAt = detectedAt; }
    public String getAcknowledgedBy() { return acknowledgedBy; }
    public void setAcknowledgedBy(String acknowledgedBy) { this.acknowledgedBy = acknowledgedBy; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
