package com.plataformadecisao.controlplane.kiedmn.domain.model;

import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineConcurrencyException;
import com.plataformadecisao.core.engine.EngineKey;
import java.net.URI;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Agregado raiz que representa um Motor de Decisão DMN (Apache KIE) governado em domínio segregado (RN-013).
 */
public record KieEngine(
    String id,
    EngineKey engineKey,
    EngineType engineType,
    String name,
    String description,
    String modelNamespace,
    String modelName,
    Integer latestPublishedVersion,
    Long version,
    Instant createdAt,
    Instant updatedAt,
    EnginePolicies policies
) {

    public KieEngine(
        String id,
        EngineKey engineKey,
        EngineType engineType,
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Integer latestPublishedVersion,
        Long version,
        Instant createdAt,
        Instant updatedAt
    ) {
        this(id, engineKey, engineType, name, description, modelNamespace, modelName, latestPublishedVersion, version, createdAt, updatedAt, EnginePolicies.DEFAULT);
    }

    public static final int MIN_NAME_LENGTH = 3;
    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 500;
    public static final int MAX_NAMESPACE_LENGTH = 255;
    public static final int MIN_MODEL_NAME_LENGTH = 1;
    public static final int MAX_MODEL_NAME_LENGTH = 120;

    private static final Set<String> ALLOWED_NAMESPACE_SCHEMES = Set.of("http", "https", "urn");

    public KieEngine {
        if (id == null || id.isBlank()) {
            throw new InvalidKieEngineMetadataException("id", "Identificador interno do motor DMN é obrigatório.");
        }
        if (engineKey == null) {
            throw new InvalidKieEngineMetadataException("engineKey", "engineKey é obrigatório.");
        }
        if (engineType != EngineType.APACHE_KIE_DMN) {
            throw new InvalidKieEngineMetadataException(
                "engineType",
                "Tipo de motor inválido para o domínio DMN: esperado APACHE_KIE_DMN (RN-013)."
            );
        }
        name = normalizeName(name);
        description = normalizeDescription(description);
        modelNamespace = normalizeModelNamespace(modelNamespace);
        modelName = normalizeModelName(modelName);
        if (latestPublishedVersion != null && latestPublishedVersion < 1) {
            throw new InvalidKieEngineMetadataException(
                "latestPublishedVersion",
                "Versão publicada deve ser positiva quando informada."
            );
        }
        if (version != null && version < 0) {
            throw new InvalidKieEngineMetadataException("version", "Versão de controle não pode ser negativa.");
        }
        if (createdAt == null || updatedAt == null) {
            throw new InvalidKieEngineMetadataException("timestamps", "Datas de criação e atualização são obrigatórias.");
        }
        id = id.trim();
        policies = policies == null ? EnginePolicies.DEFAULT : policies;
    }

    public static KieEngine createNew(
        String id,
        EngineKey engineKey,
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Instant now
    ) {
        return new KieEngine(
            id,
            engineKey,
            EngineType.APACHE_KIE_DMN,
            name,
            description,
            modelNamespace,
            modelName,
            null,
            null,
            now,
            now,
            EnginePolicies.DEFAULT
        );
    }

    public KieEngine update(
        String newName,
        String newDescription,
        String newModelNamespace,
        String newModelName,
        Long expectedVersion,
        Instant now
    ) {
        return update(newName, newDescription, newModelNamespace, newModelName, this.policies, expectedVersion, now);
    }

    public KieEngine update(
        String newName,
        String newDescription,
        String newModelNamespace,
        String newModelName,
        EnginePolicies newPolicies,
        Long expectedVersion,
        Instant now
    ) {
        if (expectedVersion == null || expectedVersion < 0) {
            throw new InvalidKieEngineMetadataException("version", "Versão de controle otimista deve ser >= 0.");
        }
        if (!Objects.equals(this.version, expectedVersion)) {
            throw new KieEngineConcurrencyException(this.engineKey.value());
        }
        return new KieEngine(
            this.id,
            this.engineKey,
            this.engineType,
            newName,
            newDescription,
            newModelNamespace,
            newModelName,
            this.latestPublishedVersion,
            this.version,
            this.createdAt,
            now,
            newPolicies == null ? this.policies : newPolicies
        );
    }

    private static String normalizeName(String rawName) {
        if (rawName == null) {
            throw new InvalidKieEngineMetadataException("name", "Nome do motor DMN é obrigatório.");
        }
        String normalized = rawName.trim();
        if (normalized.length() < MIN_NAME_LENGTH || normalized.length() > MAX_NAME_LENGTH) {
            throw new InvalidKieEngineMetadataException(
                "name",
                "Nome do motor DMN deve possuir entre %d e %d caracteres.".formatted(MIN_NAME_LENGTH, MAX_NAME_LENGTH)
            );
        }
        return normalized;
    }

    private static String normalizeDescription(String rawDescription) {
        if (rawDescription == null) {
            return null;
        }
        String normalized = rawDescription.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > MAX_DESCRIPTION_LENGTH) {
            throw new InvalidKieEngineMetadataException(
                "description",
                "Descrição do motor DMN não pode exceder %d caracteres.".formatted(MAX_DESCRIPTION_LENGTH)
            );
        }
        return normalized;
    }

    private static String normalizeModelNamespace(String rawNamespace) {
        if (rawNamespace == null || rawNamespace.isBlank()) {
            throw new InvalidKieEngineMetadataException("modelNamespace", "Namespace do modelo DMN é obrigatório.");
        }
        String normalized = rawNamespace.trim();
        if (normalized.length() > MAX_NAMESPACE_LENGTH) {
            throw new InvalidKieEngineMetadataException(
                "modelNamespace",
                "Namespace do modelo DMN não pode exceder %d caracteres.".formatted(MAX_NAMESPACE_LENGTH)
            );
        }
        if (normalized.chars().anyMatch(Character::isWhitespace)) {
            throw new InvalidKieEngineMetadataException(
                "modelNamespace",
                "Namespace do modelo DMN não pode conter espaços em branco."
            );
        }
        final URI parsed;
        try {
            parsed = URI.create(normalized);
        } catch (IllegalArgumentException ex) {
            throw new InvalidKieEngineMetadataException(
                "modelNamespace",
                "Namespace do modelo DMN deve ser uma URI válida (http, https ou urn)."
            );
        }
        String scheme = parsed.getScheme() == null ? null : parsed.getScheme().toLowerCase(Locale.ROOT);
        if (scheme == null || !ALLOWED_NAMESPACE_SCHEMES.contains(scheme)) {
            throw new InvalidKieEngineMetadataException(
                "modelNamespace",
                "Namespace do modelo DMN deve utilizar esquema http, https ou urn."
            );
        }
        if (("http".equals(scheme) || "https".equals(scheme)) && (parsed.getHost() == null || parsed.getHost().isBlank())) {
            throw new InvalidKieEngineMetadataException(
                "modelNamespace",
                "Namespace HTTP/HTTPS do modelo DMN deve informar um host válido."
            );
        }
        if ("urn".equals(scheme) && (parsed.getSchemeSpecificPart() == null || parsed.getSchemeSpecificPart().isBlank())) {
            throw new InvalidKieEngineMetadataException(
                "modelNamespace",
                "Namespace URN do modelo DMN deve possuir identificador específico."
            );
        }
        return normalized;
    }

    private static String normalizeModelName(String rawModelName) {
        if (rawModelName == null || rawModelName.isBlank()) {
            throw new InvalidKieEngineMetadataException("modelName", "Nome do modelo DMN é obrigatório.");
        }
        String normalized = rawModelName.trim();
        if (normalized.length() < MIN_MODEL_NAME_LENGTH || normalized.length() > MAX_MODEL_NAME_LENGTH) {
            throw new InvalidKieEngineMetadataException(
                "modelName",
                "Nome do modelo DMN deve possuir entre %d e %d caracteres."
                    .formatted(MIN_MODEL_NAME_LENGTH, MAX_MODEL_NAME_LENGTH)
            );
        }
        return normalized;
    }
}
