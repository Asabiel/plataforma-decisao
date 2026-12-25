package com.plataformadecisao.kieruntime.evaluation.domain.model;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Metadados imutáveis de um snapshot DMN já validado e pré-compilado em memória (RN-015).
 */
public record CompiledKieSnapshotMetadata(
    EngineKey engineKey,
    String engineType,
    int versionNumber,
    String checksumSha256,
    String modelNamespace,
    String modelName,
    List<String> decisionNames,
    double compilationTimeMs,
    Instant loadedAt,
    AuditPolicy auditPolicy
) {

    public CompiledKieSnapshotMetadata(
        EngineKey engineKey,
        String engineType,
        int versionNumber,
        String checksumSha256,
        String modelNamespace,
        String modelName,
        List<String> decisionNames,
        double compilationTimeMs,
        Instant loadedAt
    ) {
        this(engineKey, engineType, versionNumber, checksumSha256, modelNamespace, modelName,
            decisionNames, compilationTimeMs, loadedAt, AuditPolicy.DEFAULT);
    }

    public CompiledKieSnapshotMetadata {
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (engineType == null || engineType.isBlank()) {
            engineType = KieRuntimeIdentity.ENGINE_TYPE;
        }
        if (versionNumber < 1) {
            throw new IllegalArgumentException("versionNumber deve ser >= 1.");
        }
        if (checksumSha256 == null || checksumSha256.isBlank()) {
            throw new IllegalArgumentException("checksumSha256 é obrigatório.");
        }
        if (modelNamespace == null || modelNamespace.isBlank()) {
            throw new IllegalArgumentException("modelNamespace é obrigatório.");
        }
        if (modelName == null || modelName.isBlank()) {
            throw new IllegalArgumentException("modelName é obrigatório.");
        }
        decisionNames = decisionNames == null ? List.of() : List.copyOf(decisionNames);
        if (compilationTimeMs < 0.0) {
            throw new IllegalArgumentException("compilationTimeMs não pode ser negativo.");
        }
        Objects.requireNonNull(loadedAt, "loadedAt é obrigatório.");
        auditPolicy = auditPolicy == null ? AuditPolicy.DEFAULT : auditPolicy;
    }
}
