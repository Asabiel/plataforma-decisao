package com.plataformadecisao.controlplane.kiedmn.application.service;

import com.plataformadecisao.controlplane.analytics.application.service.AnalyticsQueryService;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineAlreadyExistsException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEnginePage;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.UpdateKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Serviço de aplicação responsável pelos casos de uso segregados de motores Apache KIE DMN (RN-013).
 */
public class KieEngineManagementService implements
    CreateKieEngineUseCase,
    ListKieEnginesUseCase,
    GetKieEngineUseCase,
    UpdateKieEngineUseCase {

    private final KieEngineRepositoryPort repositoryPort;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public KieEngineManagementService(
        KieEngineRepositoryPort repositoryPort,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.repositoryPort = Objects.requireNonNull(repositoryPort, "repositoryPort é obrigatório.");
        this.clock = Objects.requireNonNull(clock, "clock é obrigatório.");
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator é obrigatório.");
    }

    @Override
    public KieEngine create(CreateKieEngineCommand command) {
        if (command == null) {
            throw new InvalidKieEngineMetadataException("command", "Dados para criação do motor DMN são obrigatórios.");
        }
        if (repositoryPort.existsByEngineKey(command.engineKey())) {
            throw new KieEngineAlreadyExistsException(command.engineKey().value());
        }
        KieEngine newEngine = KieEngine.createNew(
            idGenerator.get(),
            command.engineKey(),
            command.name(),
            command.description(),
            command.modelNamespace(),
            command.modelName(),
            clock.instant()
        );
        return repositoryPort.save(newEngine);
    }

    @Override
    public KieEnginePage list(ListKieEnginesQuery query) {
        if (query == null) {
            throw new InvalidKieEngineMetadataException("query", "Parâmetros de listagem são obrigatórios.");
        }
        return repositoryPort.findAll(query);
    }

    @Override
    public KieEngine getByKey(EngineKey engineKey) {
        if (engineKey == null) {
            throw new InvalidKieEngineMetadataException("engineKey", "engineKey é obrigatório.");
        }
        return repositoryPort.findByEngineKey(engineKey)
            .orElseThrow(() -> new KieEngineNotFoundException(engineKey.value()));
    }

    @Override
    public KieEngine update(UpdateKieEngineCommand command) {
        if (command == null) {
            throw new InvalidKieEngineMetadataException(
                "command",
                "Dados para atualização do motor DMN são obrigatórios."
            );
        }
        KieEngine current = getByKey(command.engineKey());
        KieEngine updated = current.update(
            command.name(),
            command.description(),
            command.modelNamespace(),
            command.modelName(),
            command.policies(),
            command.expectedVersion(),
            clock.instant()
        );
        Set<String> piiFields = new LinkedHashSet<>(updated.policies().auditPolicy().maskedFields());
        AnalyticsQueryService.validateDriftPolicy(updated.policies().driftPolicy(), piiFields);
        return repositoryPort.save(updated);
    }
}
