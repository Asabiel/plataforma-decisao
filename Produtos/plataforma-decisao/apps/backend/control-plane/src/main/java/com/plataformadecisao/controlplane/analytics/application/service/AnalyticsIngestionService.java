package com.plataformadecisao.controlplane.analytics.application.service;

import com.plataformadecisao.controlplane.analytics.domain.port.AnalyticsRollupRepositoryPort;
import com.plataformadecisao.core.analytics.CardinalityCap;
import com.plataformadecisao.core.audit.DecisionAuditRecord;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Ingestão idempotente de eventos de {@code decisions.audit.v1} em rollups horários (US-026, RN-027).
 */
public class AnalyticsIngestionService {

    public static final Duration DEDUP_TTL = Duration.ofHours(24);
    public static final Duration ROLLUP_TTL = Duration.ofDays(180);

    private final AnalyticsRollupRepositoryPort rollupRepository;

    public AnalyticsIngestionService(AnalyticsRollupRepositoryPort rollupRepository) {
        this.rollupRepository = Objects.requireNonNull(rollupRepository, "rollupRepository é obrigatório");
    }

    public boolean ingest(DecisionAuditRecord record) {
        if (record == null || record.decisionId() == null || record.decisionId().isBlank()
                || record.engineType() == null || record.engineKey() == null) {
            return false;
        }
        Instant evaluatedAt = record.evaluatedAt() == null ? Instant.now() : record.evaluatedAt();
        Instant dedupExpiresAt = evaluatedAt.plus(DEDUP_TTL);
        if (!rollupRepository.tryMarkProcessed(record.decisionId(), dedupExpiresAt)) {
            return false;
        }

        Instant bucketStart = evaluatedAt.truncatedTo(ChronoUnit.HOURS);
        Instant rollupExpiresAt = bucketStart.plus(ROLLUP_TTL);
        String rollupId = buildRollupId(record.engineType(), record.engineKey(), record.ruleVersion(), bucketStart);

        boolean shadow = "SHADOW".equalsIgnoreCase(record.variant());
        String ruleId = resolveRuleId(record);

        Map<String, String> categoricalOutputs = new LinkedHashMap<>();
        if (!shadow && record.outputMasked() != null) {
            for (Map.Entry<String, Object> entry : record.outputMasked().entrySet()) {
                String field = entry.getKey();
                if (field == null || field.isBlank()) {
                    continue;
                }
                Object value = entry.getValue();
                if (value instanceof String || value instanceof Boolean || value instanceof Number) {
                    String rawValue = String.valueOf(value);
                    Map<String, Long> existingKeys = rollupRepository.findOutputDistributionKeys(rollupId, field);
                    String bucket = CardinalityCap.resolveBucket(existingKeys, rawValue);
                    categoricalOutputs.put(field, bucket);
                }
            }
        }

        rollupRepository.incrementRollup(
                rollupId,
                record.engineType(),
                record.engineKey(),
                record.ruleVersion(),
                bucketStart,
                shadow,
                record.matched(),
                record.hasErrors(),
                record.evaluationTimeMs(),
                ruleId,
                categoricalOutputs,
                rollupExpiresAt
        );
        return true;
    }

    public static String buildRollupId(String engineType, String engineKey, int ruleVersion, Instant bucketStart) {
        return engineType + ":" + engineKey + ":" + ruleVersion + ":" + bucketStart.truncatedTo(ChronoUnit.HOURS);
    }

    private static String resolveRuleId(DecisionAuditRecord record) {
        if (record.appliedRuleId() != null && !record.appliedRuleId().isBlank()) {
            return record.appliedRuleId().trim();
        }
        return record.matched() ? "__MATCHED__" : "__UNMATCHED__";
    }
}
