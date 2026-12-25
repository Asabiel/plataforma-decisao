package com.plataformadecisao.controlplane.engine.application.service;

import com.plataformadecisao.controlplane.analytics.application.service.AnalyticsQueryService;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineAlreadyExistsException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePage;
import com.plataformadecisao.controlplane.engine.domain.port.in.CreateEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.GetEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.UpdateEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineContractCompatibilityPort;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Serviço de aplicação responsável pelos casos de uso de gerenciamento de motores de decisão.
 */
public class EngineManagementService implements
    CreateEngineUseCase,
    ListEnginesUseCase,
    GetEngineUseCase,
    UpdateEngineUseCase {

    private final EngineRepositoryPort repositoryPort;
    private final EngineContractCompatibilityPort contractCompatibilityPort;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public EngineManagementService(
        EngineRepositoryPort repositoryPort,
        EngineContractCompatibilityPort contractCompatibilityPort,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.repositoryPort = Objects.requireNonNull(repositoryPort, "repositoryPort é obrigatório.");
        this.contractCompatibilityPort = Objects.requireNonNull(
            contractCompatibilityPort,
            "contractCompatibilityPort é obrigatório."
        );
        this.clock = Objects.requireNonNull(clock, "clock é obrigatório.");
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator é obrigatório.");
    }

    @Override
    public DecisionEngine create(CreateEngineCommand command) {
        if (command == null) {
            throw new InvalidEngineMetadataException("command", "Dados para criação do motor são obrigatórios.");
        }
        if (repositoryPort.existsByEngineKey(command.engineKey())) {
            throw new EngineAlreadyExistsException(command.engineKey().value());
        }
        DecisionEngine newEngine = DecisionEngine.createNew(
            idGenerator.get(),
            command.engineKey(),
            command.name(),
            command.description(),
            command.contract(),
            clock.instant()
        );
        return repositoryPort.save(newEngine);
    }

    @Override
    public EnginePage list(ListEnginesQuery query) {
        if (query == null) {
            throw new InvalidEngineMetadataException("query", "Parâmetros de listagem são obrigatórios.");
        }
        return repositoryPort.findAll(query);
    }

    @Override
    public DecisionEngine getByKey(EngineKey engineKey) {
        if (engineKey == null) {
            throw new InvalidEngineMetadataException("engineKey", "engineKey é obrigatório.");
        }
        return repositoryPort.findByEngineKey(engineKey)
            .orElseThrow(() -> new EngineNotFoundException(engineKey.value()));
    }

    @Override
    public DecisionEngine update(UpdateEngineCommand command) {
        if (command == null) {
            throw new InvalidEngineMetadataException("command", "Dados para atualização do motor são obrigatórios.");
        }
        DecisionEngine current = getByKey(command.engineKey());
        DecisionEngine updated = current.update(
            command.name(),
            command.description(),
            command.contract(),
            command.policies(),
            command.expectedVersion(),
            clock.instant()
        );
        Set<String> piiFields = new LinkedHashSet<>(updated.policies().auditPolicy().maskedFields());
        for (OutputFieldDefinition outputField : updated.contract().outputFields()) {
            if (outputField.pii()) {
                piiFields.add(outputField.name());
            }
        }
        AnalyticsQueryService.validateDriftPolicy(updated.policies().driftPolicy(), piiFields);
        contractCompatibilityPort.ensureCompatibleWithActiveDraft(
            current.engineKey(),
            current.contract(),
            updated.contract()
        );
        return repositoryPort.save(updated);
    }
}
