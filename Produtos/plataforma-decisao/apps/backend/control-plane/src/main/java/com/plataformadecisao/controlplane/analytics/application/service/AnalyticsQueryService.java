package com.plataformadecisao.controlplane.analytics.application.service;

import com.plataformadecisao.controlplane.analytics.domain.exception.AnalyticsExceptions;
import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsRollup;
import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsSummary;
import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsWindow;
import com.plataformadecisao.controlplane.analytics.domain.model.DeadRuleInfo;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlert;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlertStatus;
import com.plataformadecisao.controlplane.analytics.domain.model.RuleHitRate;
import com.plataformadecisao.controlplane.analytics.domain.port.AnalyticsRollupRepositoryPort;
import com.plataformadecisao.controlplane.analytics.domain.port.DriftAlertRepositoryPort;
import com.plataformadecisao.controlplane.analytics.domain.port.EngineAnalyticsMetadataPort;
import com.plataformadecisao.core.analytics.CardinalityCap;
import com.plataformadecisao.core.analytics.DriftPolicy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Consultas de summary, hit-rate por regra, regras mortas e gestão de alertas de drift (US-026).
 */
public class AnalyticsQueryService {

    private final AnalyticsRollupRepositoryPort rollupRepository;
    private final DriftAlertRepositoryPort driftAlertRepository;
    private final EngineAnalyticsMetadataPort metadataPort;
    private final Clock clock;

    public AnalyticsQueryService(
            AnalyticsRollupRepositoryPort rollupRepository,
            DriftAlertRepositoryPort driftAlertRepository,
            EngineAnalyticsMetadataPort metadataPort,
            Clock clock
    ) {
        this.rollupRepository = Objects.requireNonNull(rollupRepository);
        this.driftAlertRepository = Objects.requireNonNull(driftAlertRepository);
        this.metadataPort = Objects.requireNonNull(metadataPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public AnalyticsSummary getSummary(String engineType, String engineKey, String rawWindow, Integer ruleVersion) {
        AnalyticsWindow window = parseWindow(rawWindow);
        EngineAnalyticsMetadataPort.EngineAnalyticsMetadata meta = metadataPort.findMetadata(engineType, engineKey)
                .orElseThrow(() -> new AnalyticsExceptions.InvalidAnalyticsQueryException(
                        "Motor não encontrado para analytics: " + engineType + ":" + engineKey));

        Instant to = clock.instant().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(1));
        Instant from = to.minus(window.getDuration());
        List<AnalyticsRollup> rollups = rollupRepository.findByEngineAndRange(engineType, engineKey, from, to, ruleVersion);

        long total = 0L;
        long shadow = 0L;
        long matched = 0L;
        long unmatched = 0L;
        long errors = 0L;
        double latencySum = 0.0;
        String primaryField = resolvePrimaryOutputField(meta.driftPolicy(), rollups);
        Map<String, Long> distribution = new LinkedHashMap<>();

        for (AnalyticsRollup r : rollups) {
            total += r.totalCount();
            shadow += r.shadowCount();
            matched += r.matchedCount();
            unmatched += r.unmatchedCount();
            errors += r.errorCount();
            latencySum += r.latencySumMs();
            if (primaryField != null) {
                Map<String, Long> fieldDist = r.outputDistributions().get(primaryField);
                if (fieldDist != null) {
                    fieldDist.forEach((k, v) -> distribution.merge(k, v, Long::sum));
                }
            }
        }

        double matchRate = total == 0 ? 0.0 : round2((matched * 100.0) / total);
        double errorRate = total == 0 ? 0.0 : round2((errors * 100.0) / total);
        double avgLatency = total == 0 ? 0.0 : round2(latencySum / total);
        boolean sampled = meta.auditSampleRate() < 1.0;

        return new AnalyticsSummary(
                engineType,
                engineKey,
                window.getCode(),
                ruleVersion,
                total,
                shadow,
                matched,
                unmatched,
                errors,
                matchRate,
                errorRate,
                avgLatency,
                sampled,
                primaryField,
                CardinalityCap.consolidate(distribution)
        );
    }

    public List<RuleHitRate> getRuleHitRates(String engineType, String engineKey, String rawWindow, Integer ruleVersion) {
        AnalyticsWindow window = parseWindow(rawWindow);
        Instant to = clock.instant().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(1));
        Instant from = to.minus(window.getDuration());
        List<AnalyticsRollup> rollups = rollupRepository.findByEngineAndRange(engineType, engineKey, from, to, ruleVersion);

        long total = 0L;
        Map<String, Long> hits = new LinkedHashMap<>();
        for (AnalyticsRollup r : rollups) {
            total += r.totalCount();
            r.ruleHitCounts().forEach((ruleId, count) -> hits.merge(ruleId, count, Long::sum));
        }

        // Ensure enabled published rules appear even with 0 hits
        for (EngineAnalyticsMetadataPort.PublishedRuleRef ref : metadataPort.findLatestPublishedRules(engineType, engineKey)) {
            if (ref.enabled()) {
                hits.putIfAbsent(ref.ruleId(), 0L);
            }
        }

        final long denom = total;
        List<RuleHitRate> rates = new ArrayList<>();
        for (Map.Entry<String, Long> entry : hits.entrySet()) {
            long count = entry.getValue();
            double pct = denom == 0 ? 0.0 : round2((count * 100.0) / denom);
            rates.add(new RuleHitRate(entry.getKey(), count, pct, count == 0L));
        }
        rates.sort(Comparator.comparingLong(RuleHitRate::hitCount).reversed()
                .thenComparing(RuleHitRate::ruleId));
        return List.copyOf(rates);
    }

    public List<DeadRuleInfo> getDeadRules(String engineType, String engineKey, Integer daysOverride) {
        EngineAnalyticsMetadataPort.EngineAnalyticsMetadata meta = metadataPort.findMetadata(engineType, engineKey)
                .orElseThrow(() -> new AnalyticsExceptions.InvalidAnalyticsQueryException(
                        "Motor não encontrado para analytics: " + engineType + ":" + engineKey));

        int days = daysOverride != null ? daysOverride : meta.driftPolicy().deadRuleWindowDays();
        if (days < 1 || days > 365) {
            throw new AnalyticsExceptions.InvalidAnalyticsQueryException("Parâmetro days deve estar entre 1 e 365.");
        }

        Instant to = clock.instant().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(1));
        Instant from = to.minus(Duration.ofDays(days));
        List<AnalyticsRollup> rollups = rollupRepository.findByEngineAndRange(engineType, engineKey, from, to, null);

        Map<String, Long> hits = new LinkedHashMap<>();
        for (AnalyticsRollup r : rollups) {
            r.ruleHitCounts().forEach((ruleId, count) -> hits.merge(ruleId, count, Long::sum));
        }

        List<DeadRuleInfo> deadRules = new ArrayList<>();
        for (EngineAnalyticsMetadataPort.PublishedRuleRef ref : metadataPort.findLatestPublishedRules(engineType, engineKey)) {
            if (!ref.enabled()) {
                continue;
            }
            if (hits.getOrDefault(ref.ruleId(), 0L) == 0L) {
                Instant lastMatched = rollupRepository.findLastMatchedAt(engineType, engineKey, ref.ruleId()).orElse(null);
                deadRules.add(new DeadRuleInfo(ref.ruleId(), ref.ruleName(), true, days, lastMatched));
            }
        }
        return List.copyOf(deadRules);
    }

    public List<DriftAlert> listDriftAlerts(String engineType, String engineKey, DriftAlertStatus status, int page, int size) {
        return driftAlertRepository.findByEngine(engineType, engineKey, status, Math.max(0, page), Math.max(1, Math.min(size, 100)));
    }

    public long countDriftAlerts(String engineType, String engineKey, DriftAlertStatus status) {
        return driftAlertRepository.countByEngine(engineType, engineKey, status);
    }

    public DriftAlert acknowledgeAlert(String engineType, String engineKey, String alertId, String actor, String note) {
        DriftAlert alert = driftAlertRepository.findByIdAndEngine(alertId, engineType, engineKey)
                .orElseThrow(() -> new AnalyticsExceptions.DriftAlertNotFoundException("Alerta de drift não encontrado: " + alertId));
        if (alert.status() != DriftAlertStatus.OPEN) {
            throw new AnalyticsExceptions.DriftAlertInvalidStateException("Somente alertas OPEN podem ser reconhecidos.");
        }
        DriftAlert updated = new DriftAlert(
                alert.id(),
                alert.engineType(),
                alert.engineKey(),
                alert.metricName(),
                alert.fieldValue(),
                alert.baselinePercent(),
                alert.currentPercent(),
                alert.deltaPercent(),
                alert.sampleCount(),
                DriftAlertStatus.ACKNOWLEDGED,
                alert.detectedAt(),
                actor == null || actor.isBlank() ? "system" : actor.trim(),
                clock.instant(),
                note
        );
        return driftAlertRepository.save(updated);
    }

    public static void validateDriftPolicy(DriftPolicy policy, java.util.Set<String> piiOutputFields) {
        if (policy == null) {
            return;
        }
        if (policy.primaryOutputField() != null && piiOutputFields != null) {
            for (String pii : piiOutputFields) {
                if (pii != null && pii.equalsIgnoreCase(policy.primaryOutputField())) {
                    throw new AnalyticsExceptions.InvalidDriftPolicyException(
                            "primaryOutputField não pode referenciar campo marcado como PII: " + policy.primaryOutputField());
                }
            }
        }
    }

    private AnalyticsWindow parseWindow(String rawWindow) {
        try {
            return AnalyticsWindow.parse(rawWindow);
        } catch (IllegalArgumentException ex) {
            throw new AnalyticsExceptions.InvalidAnalyticsQueryException(ex.getMessage());
        }
    }

    private String resolvePrimaryOutputField(DriftPolicy policy, List<AnalyticsRollup> rollups) {
        if (policy != null && policy.primaryOutputField() != null) {
            return policy.primaryOutputField();
        }
        for (AnalyticsRollup r : rollups) {
            if (!r.outputDistributions().isEmpty()) {
                return r.outputDistributions().keySet().iterator().next();
            }
        }
        return null;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
