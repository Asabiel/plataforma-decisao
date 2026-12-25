package com.plataformadecisao.core.ml;

import java.util.List;
import java.util.Objects;

/**
 * Metadados imutáveis extraídos de um artefato PMML ou ONNX validado (US-028, RN-029).
 */
public record MlModelMetadata(
    String modelKey,
    int versionNumber,
    MlModelFormat format,
    String checksumSha256,
    long sizeBytes,
    List<MlFieldSchema> inputSchema,
    List<MlFieldSchema> outputSchema,
    String algorithmName
) {

    public MlModelMetadata {
        Objects.requireNonNull(format, "format não pode ser nulo");
        if (checksumSha256 == null || checksumSha256.isBlank()) {
            throw new IllegalArgumentException("checksumSha256 não pode ser vazio.");
        }
        if (sizeBytes < 0) {
            throw new IllegalArgumentException("sizeBytes não pode ser negativo.");
        }
        inputSchema = inputSchema == null ? List.of() : List.copyOf(inputSchema);
        outputSchema = outputSchema == null ? List.of() : List.copyOf(outputSchema);
        algorithmName = (algorithmName == null || algorithmName.isBlank()) ? "unknown" : algorithmName;
    }
}
