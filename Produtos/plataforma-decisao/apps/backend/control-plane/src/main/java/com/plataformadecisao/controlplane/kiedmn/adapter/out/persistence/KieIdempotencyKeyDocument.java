package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB com expiração TTL de 24h na coleção segregada {@code kie_idempotency_keys} (RN-013).
 */
@Document(collection = "kie_idempotency_keys")
public class KieIdempotencyKeyDocument {

    @Id
    private String id;
    private String requestHash;
    private String snapshotId;
    private Integer versionNumber;

    @Indexed(name = "idx_kie_idempotency_keys_ttl_24h", expireAfter = "24h")
    private Instant createdAt;

    public KieIdempotencyKeyDocument() {
    }

    public KieIdempotencyKeyDocument(
        String id,
        String requestHash,
        String snapshotId,
        Integer versionNumber,
        Instant createdAt
    ) {
        this.id = id;
        this.requestHash = requestHash;
        this.snapshotId = snapshotId;
        this.versionNumber = versionNumber;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public void setRequestHash(String requestHash) {
        this.requestHash = requestHash;
    }

    public String getSnapshotId() {
        return snapshotId;
    }

    public void setSnapshotId(String snapshotId) {
        this.snapshotId = snapshotId;
    }

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(Integer versionNumber) {
        this.versionNumber = versionNumber;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
