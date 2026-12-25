package com.plataformadecisao.controlplane.publication.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.AuditPolicySubdocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.InputFieldSubdocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument.OutputFieldSubdocument;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftDocument.DecisionRuleSubdocument;
import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB imutável na coleção {@code rule_snapshots} (RN-006, ADR-0002).
 */
@Document(collection = "rule_snapshots")
@CompoundIndexes({
    @CompoundIndex(
        name = "idx_rule_snapshots_tenant_engine_version_unique",
        def = "{'tenantId': 1, 'engineKey': 1, 'versionNumber': 1}",
        unique = true
    ),
    @CompoundIndex(
        name = "idx_rule_snapshots_tenant_engine_version_desc",
        def = "{'tenantId': 1, 'engineKey': 1, 'versionNumber': -1}"
    ),
    @CompoundIndex(
        name = "idx_rule_snapshots_outbox_pending_claim",
        def = "{'publicationDispatch.status': 1, 'publicationDispatch.claimUntil': 1, 'publicationDispatch.lastAttemptAt': 1}"
    )
})
public class RuleSnapshotDocument {

    @Id
    private String id;
    private String tenantId = "default";
    private String engineKey;
    private Integer versionNumber;
    private ContractSnapshotSubdocument contractSnapshot;
    private String ruleType;
    private String hitPolicy;
    private List<DecisionRuleSubdocument> rules;
    private Map<String, Object> defaultOutput;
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

    public RuleSnapshotDocument() {
    }

    public RuleSnapshotDocument(
        String id,
        String engineKey,
        Integer versionNumber,
        ContractSnapshotSubdocument contractSnapshot,
        String ruleType,
        String hitPolicy,
        List<DecisionRuleSubdocument> rules,
        Map<String, Object> defaultOutput,
        String checksumSha256,
        String releaseNotes,
        Instant publishedAt,
        String publishedBy,
        PublicationDispatchSubdocument publicationDispatch
    ) {
        this.id = id;
        this.engineKey = engineKey;
        this.versionNumber = versionNumber;
        this.contractSnapshot = contractSnapshot;
        this.ruleType = ruleType;
        this.hitPolicy = hitPolicy;
        this.rules = rules;
        this.defaultOutput = defaultOutput;
        this.checksumSha256 = checksumSha256;
        this.releaseNotes = releaseNotes;
        this.publishedAt = publishedAt;
        this.publishedBy = publishedBy;
        this.publicationDispatch = publicationDispatch;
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

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(Integer versionNumber) {
        this.versionNumber = versionNumber;
    }

    public ContractSnapshotSubdocument getContractSnapshot() {
        return contractSnapshot;
    }

    public void setContractSnapshot(ContractSnapshotSubdocument contractSnapshot) {
        this.contractSnapshot = contractSnapshot;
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

    public Integer getRollbackOfVersion() {
        return rollbackOfVersion;
    }

    public void setRollbackOfVersion(Integer rollbackOfVersion) {
        this.rollbackOfVersion = rollbackOfVersion;
    }

    public String getRollbackReason() {
        return rollbackReason;
    }

    public void setRollbackReason(String rollbackReason) {
        this.rollbackReason = rollbackReason;
    }

    public StaticAnalysisSummary getStaticAnalysisSummary() {
        return staticAnalysisSummary;
    }

    public void setStaticAnalysisSummary(StaticAnalysisSummary staticAnalysisSummary) {
        this.staticAnalysisSummary = staticAnalysisSummary;
    }

    public String getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(String approvedBy) {
        this.approvedBy = approvedBy;
    }

    public AuditPolicySubdocument getAuditPolicy() {
        return auditPolicy;
    }

    public void setAuditPolicy(AuditPolicySubdocument auditPolicy) {
        this.auditPolicy = auditPolicy;
    }

    public String getPromotedFromExperimentId() {
        return promotedFromExperimentId;
    }

    public void setPromotedFromExperimentId(String promotedFromExperimentId) {
        this.promotedFromExperimentId = promotedFromExperimentId;
    }

    public static class ContractSnapshotSubdocument {

        private List<InputFieldSubdocument> inputFields;
        private List<OutputFieldSubdocument> outputFields;

        public ContractSnapshotSubdocument() {
        }

        public ContractSnapshotSubdocument(
            List<InputFieldSubdocument> inputFields,
            List<OutputFieldSubdocument> outputFields
        ) {
            this.inputFields = inputFields;
            this.outputFields = outputFields;
        }

        public List<InputFieldSubdocument> getInputFields() {
            return inputFields;
        }

        public void setInputFields(List<InputFieldSubdocument> inputFields) {
            this.inputFields = inputFields;
        }

        public List<OutputFieldSubdocument> getOutputFields() {
            return outputFields;
        }

        public void setOutputFields(List<OutputFieldSubdocument> outputFields) {
            this.outputFields = outputFields;
        }
    }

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
