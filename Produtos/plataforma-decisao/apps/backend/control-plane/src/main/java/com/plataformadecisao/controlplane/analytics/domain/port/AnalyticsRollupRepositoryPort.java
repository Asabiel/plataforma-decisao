package com.plataformadecisao.controlplane.analytics.domain.port;

import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsRollup;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface AnalyticsRollupRepositoryPort {

    boolean tryMarkProcessed(String decisionId, Instant expiresAt);

    void incrementRollup(
            String rollupId,
            String engineType,
            String engineKey,
            int ruleVersion,
            Instant bucketStart,
            boolean shadow,
            boolean matched,
            boolean hasErrors,
            double latencyMs,
            String ruleId,
            Map<String, String> categoricalOutputs,
            Instant expiresAt
    );

    List<AnalyticsRollup> findByEngineAndRange(
            String engineType,
            String engineKey,
            Instant fromInclusive,
            Instant toExclusive,
            Integer ruleVersion
    );

    Optional<Instant> findLastMatchedAt(String engineType, String engineKey, String ruleId);

    Map<String, Long> findOutputDistributionKeys(String rollupId, String fieldName);
}
