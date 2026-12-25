package com.plataformadecisao.controlplane.experiment.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ShadowComparison(
    String id,
    String experimentId,
    String engineType,
    String engineKey,
    String decisionId,
    int championVersion,
    int challengerVersion,
    boolean divergent,
    Map<String, Object> championSummary,
    Map<String, Object> challengerSummary,
    List<String> diffFields,
    double championTimeMs,
    double challengerTimeMs,
    Instant occurredAt
) {
    public ShadowComparison {
        championSummary = championSummary == null ? Map.of() : championSummary;
        challengerSummary = challengerSummary == null ? Map.of() : challengerSummary;
        diffFields = diffFields == null ? List.of() : List.copyOf(diffFields);
    }
}
