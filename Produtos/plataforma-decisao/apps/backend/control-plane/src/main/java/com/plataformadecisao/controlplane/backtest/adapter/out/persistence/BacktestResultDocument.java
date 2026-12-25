package com.plataformadecisao.controlplane.backtest.adapter.out.persistence;

import java.time.Instant;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "backtest_results")
public class BacktestResultDocument {

    @Id
    private String id;
    private String jobId;
    private long rowIndex;
    private Map<String, Object> inputMasked;
    private Map<String, Object> baselineOutput;
    private Map<String, Object> candidateOutput;
    private boolean changed;
    private String errorMessage;
    private String fromValue;
    private String toValue;
    private Instant expiresAt;

    public BacktestResultDocument() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getJobId() { return jobId; }
    public void setJobId(String jobId) { this.jobId = jobId; }
    public long getRowIndex() { return rowIndex; }
    public void setRowIndex(long rowIndex) { this.rowIndex = rowIndex; }
    public Map<String, Object> getInputMasked() { return inputMasked; }
    public void setInputMasked(Map<String, Object> inputMasked) { this.inputMasked = inputMasked; }
    public Map<String, Object> getBaselineOutput() { return baselineOutput; }
    public void setBaselineOutput(Map<String, Object> baselineOutput) { this.baselineOutput = baselineOutput; }
    public Map<String, Object> getCandidateOutput() { return candidateOutput; }
    public void setCandidateOutput(Map<String, Object> candidateOutput) { this.candidateOutput = candidateOutput; }
    public boolean isChanged() { return changed; }
    public void setChanged(boolean changed) { this.changed = changed; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public String getFromValue() { return fromValue; }
    public void setFromValue(String fromValue) { this.fromValue = fromValue; }
    public String getToValue() { return toValue; }
    public void setToValue(String toValue) { this.toValue = toValue; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
}
