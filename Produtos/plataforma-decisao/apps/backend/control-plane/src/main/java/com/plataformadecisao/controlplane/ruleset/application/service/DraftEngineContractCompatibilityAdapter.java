package com.plataformadecisao.controlplane.ruleset.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException;
import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException.Violation;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineContractCompatibilityPort;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.RuleContractValidator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Implementa a verificação de compatibilidade entre alterações no contrato do motor e o rascunho ativo (RN-011).
 */
public class DraftEngineContractCompatibilityAdapter implements EngineContractCompatibilityPort {

    private final RuleDraftRepositoryPort draftRepository;

    public DraftEngineContractCompatibilityAdapter(RuleDraftRepositoryPort draftRepository) {
        this.draftRepository = Objects.requireNonNull(draftRepository);
    }

    @Override
    public void ensureCompatibleWithActiveDraft(
        EngineKey engineKey,
        EngineContract currentContract,
        EngineContract proposedContract
    ) {
        Optional<RuleDraft> activeDraftOpt = draftRepository.findByEngineKey(engineKey);
        if (activeDraftOpt.isEmpty()) {
            return;
        }

        DecisionTableDefinition table = activeDraftOpt.get().ruleDefinition();
        Map<String, FieldType> currentInputs = indexInputs(currentContract);
        Map<String, FieldType> proposedInputs = indexInputs(proposedContract);
        Map<String, FieldType> currentOutputs = indexOutputs(currentContract);
        Map<String, FieldType> proposedOutputs = indexOutputs(proposedContract);

        List<Violation> violations = new ArrayList<>();

        Set<String> referencedInputs = RuleContractValidator.extractReferencedInputFields(table);
        for (String inputField : referencedInputs) {
            FieldType proposedType = proposedInputs.get(inputField);
            FieldType currentType = currentInputs.get(inputField);
            if (proposedType == null) {
                violations.add(new Violation(
                    "inputFields." + inputField,
                    "O campo de entrada '%s' não pode ser removido pois está em uso no rascunho ativo (RN-011)."
                        .formatted(inputField)
                ));
            } else if (currentType != null && currentType != proposedType) {
                violations.add(new Violation(
                    "inputFields." + inputField,
                    "O tipo do campo de entrada '%s' não pode ser alterado de '%s' para '%s' pois está em uso no rascunho ativo (RN-011)."
                        .formatted(inputField, currentType, proposedType)
                ));
            }
        }

        Set<String> referencedOutputs = RuleContractValidator.extractReferencedOutputFields(table);
        for (String outputField : referencedOutputs) {
            FieldType proposedType = proposedOutputs.get(outputField);
            FieldType currentType = currentOutputs.get(outputField);
            if (proposedType == null) {
                violations.add(new Violation(
                    "outputFields." + outputField,
                    "O campo de saída '%s' não pode ser removido pois está em uso no rascunho ativo (RN-011)."
                        .formatted(outputField)
                ));
            } else if (currentType != null && currentType != proposedType) {
                violations.add(new Violation(
                    "outputFields." + outputField,
                    "O tipo do campo de saída '%s' não pode ser alterado de '%s' para '%s' pois está em uso no rascunho ativo (RN-011)."
                        .formatted(outputField, currentType, proposedType)
                ));
            }
        }

        if (!violations.isEmpty()) {
            throw new IncompatibleContractChangeException(engineKey.value(), violations);
        }
    }

    private static Map<String, FieldType> indexInputs(EngineContract contract) {
        Map<String, FieldType> map = new LinkedHashMap<>(contract.inputFields().size());
        for (InputFieldDefinition field : contract.inputFields()) {
            map.put(field.name(), field.type());
        }
        return map;
    }

    private static Map<String, FieldType> indexOutputs(EngineContract contract) {
        Map<String, FieldType> map = new LinkedHashMap<>(contract.outputFields().size());
        for (OutputFieldDefinition field : contract.outputFields()) {
            map.put(field.name(), field.type());
        }
        return map;
    }
}
