package com.plataformadecisao.controlplane.engine.domain.model;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Agregado raiz que representa um Motor de Decisão governado pelo Control Plane.
 */
public record DecisionEngine(
    String id,
    EngineKey engineKey,
    String name,
    String description,
    EngineContract contract,
    Integer latestPublishedVersion,
    Long version,
    Instant createdAt,
    Instant updatedAt,
    EnginePolicies policies
) {

    public DecisionEngine(
        String id,
        EngineKey engineKey,
        String name,
        String description,
        EngineContract contract,
        Integer latestPublishedVersion,
        Long version,
        Instant createdAt,
        Instant updatedAt
    ) {
        this(id, engineKey, name, description, contract, latestPublishedVersion, version, createdAt, updatedAt, EnginePolicies.DEFAULT);
    }

    public static final int MIN_NAME_LENGTH = 3;
    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 500;

    public DecisionEngine {
        if (id == null || id.isBlank()) {
            throw new InvalidEngineMetadataException("id", "Identificador interno do motor é obrigatório.");
        }
        if (engineKey == null) {
            throw new InvalidEngineMetadataException("engineKey", "engineKey é obrigatório.");
        }
        name = normalizeName(name);
        description = normalizeDescription(description);
        if (contract == null) {
            throw new InvalidEngineMetadataException("contract", "Contrato do motor é obrigatório.");
        }
        if (latestPublishedVersion != null && latestPublishedVersion < 1) {
            throw new InvalidEngineMetadataException(
                "latestPublishedVersion",
                "Versão publicada deve ser positiva quando informada."
            );
        }
        if (version != null && version < 0) {
            throw new InvalidEngineMetadataException("version", "Versão de controle não pode ser negativa.");
        }
        if (createdAt == null || updatedAt == null) {
            throw new InvalidEngineMetadataException("timestamps", "Datas de criação e atualização são obrigatórias.");
        }
        id = id.trim();
        policies = policies == null ? EnginePolicies.DEFAULT : policies;
    }

    public static DecisionEngine createNew(
        String id,
        EngineKey engineKey,
        String name,
        String description,
        EngineContract contract,
        Instant now
    ) {
        return new DecisionEngine(id, engineKey, name, description, contract, null, null, now, now, EnginePolicies.DEFAULT);
    }

    public DecisionEngine update(
        String newName,
        String newDescription,
        EngineContract newContract,
        Long expectedVersion,
        Instant now
    ) {
        return update(newName, newDescription, newContract, this.policies, expectedVersion, now);
    }

    public DecisionEngine update(
        String newName,
        String newDescription,
        EngineContract newContract,
        EnginePolicies newPolicies,
        Long expectedVersion,
        Instant now
    ) {
        if (expectedVersion == null || expectedVersion < 0) {
            throw new InvalidEngineMetadataException("version", "Versão de controle otimista deve ser >= 0.");
        }
        if (!Objects.equals(this.version, expectedVersion)) {
            throw new EngineConcurrencyException(this.engineKey.value());
        }
        return new DecisionEngine(
            this.id,
            this.engineKey,
            newName,
            newDescription,
            newContract,
            this.latestPublishedVersion,
            this.version,
            this.createdAt,
            now,
            newPolicies == null ? this.policies : newPolicies
        );
    }

    public boolean hasValidContractForPublication() {
        return contract.inputFields().size() >= EngineContract.MIN_FIELDS
            && contract.outputFields().size() >= EngineContract.MIN_FIELDS;
    }

    private static String normalizeName(String rawName) {
        if (rawName == null) {
            throw new InvalidEngineMetadataException("name", "Nome do motor é obrigatório.");
        }
        String normalized = rawName.trim();
        if (normalized.length() < MIN_NAME_LENGTH || normalized.length() > MAX_NAME_LENGTH) {
            throw new InvalidEngineMetadataException(
                "name",
                "Nome do motor deve possuir entre %d e %d caracteres.".formatted(MIN_NAME_LENGTH, MAX_NAME_LENGTH)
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
            throw new InvalidEngineMetadataException(
                "description",
                "Descrição do motor não pode exceder %d caracteres.".formatted(MAX_DESCRIPTION_LENGTH)
            );
        }
        return normalized;
    }
}
