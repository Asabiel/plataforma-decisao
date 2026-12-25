package com.plataformadecisao.controlplane.analytics.application.service;

import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsRollup;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlert;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlertStatus;
import com.plataformadecisao.controlplane.analytics.domain.port.AnalyticsRollupRepositoryPort;
import com.plataformadecisao.controlplane.analytics.domain.port.DriftAlertRepositoryPort;
import com.plataformadecisao.controlplane.analytics.domain.port.EngineAnalyticsMetadataPort;
import com.plataformadecisao.core.analytics.DriftDeltaCalculator;
import com.plataformadecisao.core.analytics.DriftPolicy;
import com.plataformadecisao.core.analytics.DriftViolation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Avalia desvio de distribuição (decision drift) entre baseline e janela atual (US-026, RN-027).
 */
public class DriftDetectionService {

    private final AnalyticsRollupRepositoryPort rollupRepository;
    private final DriftAlertRepositoryPort driftAlertRepository;
    private final EngineAnalyticsMetadataPort metadataPort;
    private final Clock clock;

    public DriftDetectionService(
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

    public List<DriftAlert> evaluateEngine(EngineAnalyticsMetadataPort.EngineAnalyticsMetadata metadata) {
        DriftPolicy policy = metadata.driftPolicy();
        if (policy == null || !policy.enabled() || policy.primaryOutputField() == null) {
            return List.of();
        }
        String field = policy.primaryOutputField();
        Instant nowEnd = clock.instant().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(1));
        Instant currentStart = nowEnd.minus(Duration.ofHours(policy.currentWindowHours()));
        Instant baselineStart = currentStart.minus(Duration.ofHours(policy.baselineWindowHours()));

        Map<String, Long> baselineDist = aggregateDistribution(
                rollupRepository.findByEngineAndRange(metadata.engineType(), metadata.engineKey(), baselineStart, currentStart, null),
                field
        );
        Map<String, Long> currentDist = aggregateDistribution(
                rollupRepository.findByEngineAndRange(metadata.engineType(), metadata.engineKey(), currentStart, nowEnd, null),
                field
        );

        List<DriftViolation> violations = DriftDeltaCalculator.detect(baselineDist, currentDist, policy);
        List<DriftAlert> created = new ArrayList<>();
        for (DriftViolation v : violations) {
            if (!driftAlertRepository.existsOpenAlert(metadata.engineType(), metadata.engineKey(), field, v.fieldValue())) {
                DriftAlert alert = new DriftAlert(
                        UUID.randomUUID().toString(),
                        metadata.engineType(),
                        metadata.engineKey(),
                        field,
                        v.fieldValue(),
                        v.baselinePercent(),
                        v.currentPercent(),
                        v.deltaPercent(),
                        v.sampleCount(),
                        DriftAlertStatus.OPEN,
                        clock.instant(),
                        null,
                        null,
                        null
                );
                created.add(driftAlertRepository.save(alert));
            }
        }
        return List.copyOf(created);
    }

    public List<DriftAlert> evaluateAllEnabled() {
        List<DriftAlert> all = new ArrayList<>();
        for (EngineAnalyticsMetadataPort.EngineAnalyticsMetadata meta : metadataPort.findAllWithDriftEnabled()) {
            all.addAll(evaluateEngine(meta));
        }
        return List.copyOf(all);
    }

    private Map<String, Long> aggregateDistribution(List<AnalyticsRollup> rollups, String field) {
        Map<String, Long> dist = new LinkedHashMap<>();
        for (AnalyticsRollup r : rollups) {
            Map<String, Long> fieldMap = r.outputDistributions().get(field);
            if (fieldMap != null) {
                fieldMap.forEach((k, v) -> dist.merge(k, v, Long::sum));
            }
        }
        return dist;
    }
}
