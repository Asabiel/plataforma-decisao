package com.plataformadecisao.controlplane.connector.application.service;

import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorRepositoryPort;
import com.plataformadecisao.core.enrichment.ConnectorBinding;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public class ConnectorBindingService {

    private final ConnectorRepositoryPort repository;

    public ConnectorBindingService(ConnectorRepositoryPort repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public List<ConnectorBinding> getBindings(String engineType, String engineKey) {
        if (!repository.engineExists(engineType, engineKey)) {
            throw new ConnectorExceptions.InvalidBindingException("Motor não encontrado: " + engineType + ":" + engineKey);
        }
        return repository.getEngineBindings(engineType, engineKey);
    }

    public List<ConnectorBinding> replaceBindings(String engineType, String engineKey, List<ConnectorBinding> bindings) {
        if (!repository.engineExists(engineType, engineKey)) {
            throw new ConnectorExceptions.InvalidBindingException("Motor não encontrado: " + engineType + ":" + engineKey);
        }
        List<ConnectorBinding> safeBindings = bindings == null ? List.of() : bindings;
        Set<String> nativeInputs = "NATIVE".equalsIgnoreCase(engineType)
                ? repository.findNativeInputFieldNames(engineKey)
                : Set.of();
        for (ConnectorBinding binding : safeBindings) {
            if (!repository.existsByKey(binding.connectorKey())) {
                throw new ConnectorExceptions.InvalidBindingException(
                        "Conector não encontrado para vínculo: " + binding.connectorKey());
            }
            if (binding.fieldMappings().isEmpty()) {
                throw new ConnectorExceptions.InvalidBindingException(
                        "Vínculo do conector '" + binding.connectorKey() + "' deve mapear ao menos um campo.");
            }
            if ("NATIVE".equalsIgnoreCase(engineType) && !nativeInputs.isEmpty()) {
                for (String targetField : binding.fieldMappings().values()) {
                    if (!nativeInputs.contains(targetField)) {
                        throw new ConnectorExceptions.InvalidBindingException(
                                "Campo de destino '" + targetField + "' não pertence ao contrato de entrada do motor '" + engineKey + "' (RN-003).");
                    }
                }
            }
        }
        List<ConnectorBinding> sorted = safeBindings.stream()
                .sorted(Comparator.comparingInt(ConnectorBinding::order).thenComparing(ConnectorBinding::connectorKey))
                .toList();
        repository.saveEngineBindings(engineType, engineKey, sorted);
        return sorted;
    }
}
