package com.plataformadecisao.core.ml;

import java.util.Map;
import java.util.Objects;

/**
 * Registro de rastreabilidade de um modelo ML executado durante a avaliação (US-028, RN-029).
 */
public record AppliedModelInfo(
    String modelKey,
    int modelVersion,
    MlModelFormat format,
    long latencyMs,
    Map<String, Object> predictedOutputs,
    boolean fallbackUsed
) {

    public AppliedModelInfo {
        Objects.requireNonNull(modelKey, "modelKey não pode ser nulo");
        Objects.requireNonNull(format, "format não pode ser nulo");
        predictedOutputs = predictedOutputs == null ? Map.of() : Map.copyOf(predictedOutputs);
    }
}
