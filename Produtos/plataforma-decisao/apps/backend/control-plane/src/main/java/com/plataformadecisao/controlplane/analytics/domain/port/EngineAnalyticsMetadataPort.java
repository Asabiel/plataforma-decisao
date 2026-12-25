package com.plataformadecisao.controlplane.analytics.domain.port;

import com.plataformadecisao.core.analytics.DriftPolicy;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface EngineAnalyticsMetadataPort {

    record EngineAnalyticsMetadata(
            String engineType,
            String engineKey,
            DriftPolicy driftPolicy,
            double auditSampleRate,
            Set<String> piiOutputFields
    ) {}

    record PublishedRuleRef(
            String ruleId,
            String ruleName,
            boolean enabled
    ) {}

    Optional<EngineAnalyticsMetadata> findMetadata(String engineType, String engineKey);

    List<EngineAnalyticsMetadata> findAllWithDriftEnabled();

    List<PublishedRuleRef> findLatestPublishedRules(String engineType, String engineKey);
}
