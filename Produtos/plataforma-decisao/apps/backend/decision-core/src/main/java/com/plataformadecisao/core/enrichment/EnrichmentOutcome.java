package com.plataformadecisao.core.enrichment;

import java.util.List;
import java.util.Map;

/**
 * Resultado consolidado de enriquecimento pré-avaliação.
 */
public record EnrichmentOutcome(
        Map<String, Object> enrichedInput,
        List<String> warnings,
        boolean cacheHit,
        boolean fallbackApplied,
        String connectorKey
) {
    public EnrichmentOutcome {
        enrichedInput = enrichedInput == null ? Map.of() : Map.copyOf(enrichedInput);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
