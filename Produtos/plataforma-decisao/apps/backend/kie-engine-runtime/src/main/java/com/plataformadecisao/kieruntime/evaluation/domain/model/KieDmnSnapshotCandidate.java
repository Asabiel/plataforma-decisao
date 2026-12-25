package com.plataformadecisao.kieruntime.evaluation.domain.model;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Snapshot DMN recebido via bootstrap HTTP ou evento Kafka, ainda pendente de verificação SHA-256 e pré-compilação.
 */
public record KieDmnSnapshotCandidate(
    String eventId,
    EngineKey engineKey,
    int versionNumber,
    String dmnXml,
    String checksumSha256,
    Instant publishedAt,
    AuditPolicy auditPolicy
) {

    public KieDmnSnapshotCandidate(
        String eventId,
        EngineKey engineKey,
        int versionNumber,
        String dmnXml,
        String checksumSha256,
        Instant publishedAt
    ) {
        this(eventId, engineKey, versionNumber, dmnXml, checksumSha256, publishedAt, AuditPolicy.DEFAULT);
    }

    public KieDmnSnapshotCandidate {
        if (eventId != null && eventId.isBlank()) {
            eventId = null;
        }
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (versionNumber < 1) {
            throw new IllegalArgumentException("versionNumber deve ser >= 1.");
        }
        if (dmnXml == null || dmnXml.isBlank()) {
            throw new IllegalArgumentException("dmnXml é obrigatório.");
        }
        if (checksumSha256 == null || checksumSha256.isBlank()) {
            throw new IllegalArgumentException("checksumSha256 é obrigatório.");
        }
        checksumSha256 = checksumSha256.trim();
        auditPolicy = auditPolicy == null ? AuditPolicy.DEFAULT : auditPolicy;
    }
}
