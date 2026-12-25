package com.plataformadecisao.controlplane.analytics.domain.model;

import java.time.Instant;

public record DriftAlert(
        String id,
        String engineType,
        String engineKey,
        String metricName,
        String fieldValue,
        double baselinePercent,
        double currentPercent,
        double deltaPercent,
        long sampleCount,
        DriftAlertStatus status,
        Instant detectedAt,
        String acknowledgedBy,
        Instant acknowledgedAt,
        String note
) {}
