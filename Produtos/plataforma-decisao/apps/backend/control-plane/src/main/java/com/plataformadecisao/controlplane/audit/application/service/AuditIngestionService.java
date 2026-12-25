package com.plataformadecisao.controlplane.audit.application.service;

import com.plataformadecisao.controlplane.audit.domain.model.DecisionAuditEntry;
import com.plataformadecisao.controlplane.audit.domain.port.out.AuditMetricsPort;
import com.plataformadecisao.controlplane.audit.domain.port.out.DecisionAuditRepositoryPort;
import com.plataformadecisao.controlplane.audit.domain.port.out.EngineAuditRetentionPort;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Ingestão idempotente de eventos de auditoria com cálculo de expiração TTL por motor (US-024, RN-025).
 */
public class AuditIngestionService {

    private final DecisionAuditRepositoryPort repository;
    private final EngineAuditRetentionPort retentionPort;
    private final AuditMetricsPort metricsPort;

    public AuditIngestionService(
        DecisionAuditRepositoryPort repository,
        EngineAuditRetentionPort retentionPort,
        AuditMetricsPort metricsPort
    ) {
        this.repository = Objects.requireNonNull(repository);
        this.retentionPort = Objects.requireNonNull(retentionPort);
        this.metricsPort = metricsPort == null ? AuditMetricsPort.NOOP : metricsPort;
    }

    public boolean ingest(DecisionAuditRecord record) {
        Objects.requireNonNull(record, "DecisionAuditRecord é obrigatório.");
        int retentionDays = Math.max(1, retentionPort.resolveRetentionDays(record.engineType(), record.engineKey()));
        Instant expiresAt = record.evaluatedAt().plus(Duration.ofDays(retentionDays));
        DecisionAuditEntry entry = new DecisionAuditEntry(
            record.decisionId(),
            record.correlationId(),
            record.engineType(),
            record.engineKey(),
            record.ruleVersion(),
            record.variant(),
            record.instanceId(),
            record.matched(),
            record.appliedRuleId(),
            record.hasErrors(),
            record.evaluationTimeMs(),
            record.inputMasked(),
            record.outputMasked(),
            record.trace(),
            record.evaluatedAt(),
            expiresAt
        );
        boolean inserted = repository.saveIfAbsent(entry);
        metricsPort.recordIngested(record.engineType(), inserted ? "INSERTED" : "DUPLICATE");
        return inserted;
    }
}
