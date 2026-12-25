package com.plataformadecisao.controlplane.experiment.adapter.out.persistence;

import com.plataformadecisao.controlplane.experiment.domain.model.ExperimentDispatch;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB na coleção {@code experiment_policies} (RN-023).
 * Índice único parcial ({@code status == "ACTIVE"}) é garantido por {@link ExperimentIndexConfig}.
 */
@Document(collection = "experiment_policies")
public class ExperimentDocument {

    @Id
    private String id;
    private String engineType;
    private String engineKey;
    private String mode;
    private String status;
    private int championVersion;
    private int challengerVersion;
    private int challengerPercentage;
    private String routingKeyField;
    private long policyVersion;
    private DispatchSubdocument dispatch;
    private String createdBy;
    private String approvedBy;
    private String promotedFromReason;
    private Integer promotedVersionNumber;
    private Instant createdAt;
    private Instant endedAt;

    @Version
    private Long version;

    public ExperimentDocument() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getEngineType() { return engineType; }
    public void setEngineType(String engineType) { this.engineType = engineType; }
    public String getEngineKey() { return engineKey; }
    public void setEngineKey(String engineKey) { this.engineKey = engineKey; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getChampionVersion() { return championVersion; }
    public void setChampionVersion(int championVersion) { this.championVersion = championVersion; }
    public int getChallengerVersion() { return challengerVersion; }
    public void setChallengerVersion(int challengerVersion) { this.challengerVersion = challengerVersion; }
    public int getChallengerPercentage() { return challengerPercentage; }
    public void setChallengerPercentage(int challengerPercentage) { this.challengerPercentage = challengerPercentage; }
    public String getRoutingKeyField() { return routingKeyField; }
    public void setRoutingKeyField(String routingKeyField) { this.routingKeyField = routingKeyField; }
    public long getPolicyVersion() { return policyVersion; }
    public void setPolicyVersion(long policyVersion) { this.policyVersion = policyVersion; }
    public DispatchSubdocument getDispatch() { return dispatch; }
    public void setDispatch(DispatchSubdocument dispatch) { this.dispatch = dispatch; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public String getApprovedBy() { return approvedBy; }
    public void setApprovedBy(String approvedBy) { this.approvedBy = approvedBy; }
    public String getPromotedFromReason() { return promotedFromReason; }
    public void setPromotedFromReason(String promotedFromReason) { this.promotedFromReason = promotedFromReason; }
    public Integer getPromotedVersionNumber() { return promotedVersionNumber; }
    public void setPromotedVersionNumber(Integer promotedVersionNumber) { this.promotedVersionNumber = promotedVersionNumber; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getEndedAt() { return endedAt; }
    public void setEndedAt(Instant endedAt) { this.endedAt = endedAt; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public static class DispatchSubdocument {
        private String eventId;
        private String status;
        private int attempts;
        private Instant lastAttemptAt;
        private Instant publishedAt;
        private String lastError;
        private Instant claimUntil;
        private String claimOwner;

        public DispatchSubdocument() {}

        public DispatchSubdocument(ExperimentDispatch d) {
            this.eventId = d.eventId();
            this.status = d.status();
            this.attempts = d.attempts();
            this.lastAttemptAt = d.lastAttemptAt();
            this.publishedAt = d.publishedAt();
            this.lastError = d.lastError();
        }

        public String getEventId() { return eventId; }
        public void setEventId(String eventId) { this.eventId = eventId; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public int getAttempts() { return attempts; }
        public void setAttempts(int attempts) { this.attempts = attempts; }
        public Instant getLastAttemptAt() { return lastAttemptAt; }
        public void setLastAttemptAt(Instant lastAttemptAt) { this.lastAttemptAt = lastAttemptAt; }
        public Instant getPublishedAt() { return publishedAt; }
        public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
        public String getLastError() { return lastError; }
        public void setLastError(String lastError) { this.lastError = lastError; }
        public Instant getClaimUntil() { return claimUntil; }
        public void setClaimUntil(Instant claimUntil) { this.claimUntil = claimUntil; }
        public String getClaimOwner() { return claimOwner; }
        public void setClaimOwner(String claimOwner) { this.claimOwner = claimOwner; }
    }
}
