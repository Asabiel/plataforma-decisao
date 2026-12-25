package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.AuditPolicySubdocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnDraftDocument.ModelSummarySubdocument;
import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB imutável na coleção {@code kie_snapshots} (US-012, RN-006, ADR-0002).
 */
@Document(collection = "kie_snapshots")
@CompoundIndexes({
    @CompoundIndex(
        name = "idx_kie_snapshots_tenant_engine_version_unique",
        def = "{'tenantId': 1, 'engineKey': 1, 'versionNumber': 1}",
        unique = true
    ),
    @CompoundIndex(
        name = "idx_kie_snapshots_tenant_engine_version_desc",
        def = "{'tenantId': 1, 'engineKey': 1, 'versionNumber': -1}"
    ),
    @CompoundIndex(
        name = "idx_kie_snapshots_outbox_pending_claim",
        def = "{'publicationDispatch.status': 1, 'publicationDispatch.claimUntil': 1, 'publicationDispatch.lastAttemptAt': 1}"
    )
})
public class KieDmnSnapshotDocument {

    @Id
    private String id;
    private String tenantId = "default";
    private String engineKey;
    private Integer versionNumber;
    private String dmnXml;
    private ModelSummarySubdocument modelSummary;
    private int xmlSizeBytes;
    private String checksumSha256;
    private String releaseNotes;
    private Instant publishedAt;
    private String publishedBy;
    private PublicationDispatchSubdocument publicationDispatch;
    private Integer rollbackOfVersion;
    private String rollbackReason;
    private StaticAnalysisSummary staticAnalysisSummary;
    private String approvedBy;
    private AuditPolicySubdocument auditPolicy;
    private String promotedFromExperimentId;

    public KieDmnSnapshotDocument() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public String getEngineKey() {
        return engineKey;
    }

    public void setEngineKey(String engineKey) {
        this.engineKey = engineKey;
    }

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(Integer versionNumber) {
        this.versionNumber = versionNumber;
    }

    public String getDmnXml() {
        return dmnXml;
    }

    public void setDmnXml(String dmnXml) {
        this.dmnXml = dmnXml;
    }

    public ModelSummarySubdocument getModelSummary() {
        return modelSummary;
    }

    public void setModelSummary(ModelSummarySubdocument modelSummary) {
        this.modelSummary = modelSummary;
    }

    public int getXmlSizeBytes() {
        return xmlSizeBytes;
    }

    public void setXmlSizeBytes(int xmlSizeBytes) {
        this.xmlSizeBytes = xmlSizeBytes;
    }

    public String getChecksumSha256() {
        return checksumSha256;
    }

    public void setChecksumSha256(String checksumSha256) {
        this.checksumSha256 = checksumSha256;
    }

    public String getReleaseNotes() {
        return releaseNotes;
    }

    public void setReleaseNotes(String releaseNotes) {
        this.releaseNotes = releaseNotes;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }

    public String getPublishedBy() {
        return publishedBy;
    }

    public void setPublishedBy(String publishedBy) {
        this.publishedBy = publishedBy;
    }

    public PublicationDispatchSubdocument getPublicationDispatch() {
        return publicationDispatch;
    }

    public void setPublicationDispatch(PublicationDispatchSubdocument publicationDispatch) {
        this.publicationDispatch = publicationDispatch;
    }

    public Integer getRollbackOfVersion() { return rollbackOfVersion; }
    public void setRollbackOfVersion(Integer rollbackOfVersion) { this.rollbackOfVersion = rollbackOfVersion; }
    public String getRollbackReason() { return rollbackReason; }
    public void setRollbackReason(String rollbackReason) { this.rollbackReason = rollbackReason; }
    public StaticAnalysisSummary getStaticAnalysisSummary() { return staticAnalysisSummary; }
    public void setStaticAnalysisSummary(StaticAnalysisSummary staticAnalysisSummary) { this.staticAnalysisSummary = staticAnalysisSummary; }
    public String getApprovedBy() { return approvedBy; }
    public void setApprovedBy(String approvedBy) { this.approvedBy = approvedBy; }
    public AuditPolicySubdocument getAuditPolicy() { return auditPolicy; }
    public void setAuditPolicy(AuditPolicySubdocument auditPolicy) { this.auditPolicy = auditPolicy; }
    public String getPromotedFromExperimentId() { return promotedFromExperimentId; }
    public void setPromotedFromExperimentId(String promotedFromExperimentId) { this.promotedFromExperimentId = promotedFromExperimentId; }

    public static class PublicationDispatchSubdocument {

        private String eventId;
        private String status;
        private int attempts;
        private Instant lastAttemptAt;
        private Instant publishedToKafkaAt;
        private String lastError;
        private Instant claimUntil;
        private String claimOwner;

        public PublicationDispatchSubdocument() {
        }

        public PublicationDispatchSubdocument(
            String eventId,
            String status,
            int attempts,
            Instant lastAttemptAt,
            Instant publishedToKafkaAt,
            String lastError
        ) {
            this.eventId = eventId;
            this.status = status;
            this.attempts = attempts;
            this.lastAttemptAt = lastAttemptAt;
            this.publishedToKafkaAt = publishedToKafkaAt;
            this.lastError = lastError;
        }

        public String getEventId() {
            return eventId;
        }

        public void setEventId(String eventId) {
            this.eventId = eventId;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public int getAttempts() {
            return attempts;
        }

        public void setAttempts(int attempts) {
            this.attempts = attempts;
        }

        public Instant getLastAttemptAt() {
            return lastAttemptAt;
        }

        public void setLastAttemptAt(Instant lastAttemptAt) {
            this.lastAttemptAt = lastAttemptAt;
        }

        public Instant getPublishedToKafkaAt() {
            return publishedToKafkaAt;
        }

        public void setPublishedToKafkaAt(Instant publishedToKafkaAt) {
            this.publishedToKafkaAt = publishedToKafkaAt;
        }

        public String getLastError() {
            return lastError;
        }

        public void setLastError(String lastError) {
            this.lastError = lastError;
        }

        public Instant getClaimUntil() {
            return claimUntil;
        }

        public void setClaimUntil(Instant claimUntil) {
            this.claimUntil = claimUntil;
        }

        public String getClaimOwner() {
            return claimOwner;
        }

        public void setClaimOwner(String claimOwner) {
            this.claimOwner = claimOwner;
        }
    }
}
