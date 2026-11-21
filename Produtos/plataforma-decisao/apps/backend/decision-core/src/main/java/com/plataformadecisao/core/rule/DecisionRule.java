package com.plataformadecisao.core.rule;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Linha (regra) individual de uma Tabela de Decisão (RN-004, RN-005).
 */
public record DecisionRule(
    String id,
    int order,
    int priority,
    String description,
    boolean enabled,
    List<RuleCondition> conditions,
    Map<String, Object> outputs
) {

    public static final int MAX_CONDITIONS_PER_RULE = 20;
    public static final int MAX_DESCRIPTION_LENGTH = 255;

    public DecisionRule {
        if (id == null || id.isBlank()) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "rules.id",
                "O identificador da regra (id) é obrigatório."
            );
        }
        id = id.trim();

        if (order < 0) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "rules.order",
                "A ordem da regra deve ser maior ou igual a 0."
            );
        }

        if (priority < 0) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "rules.priority",
                "A prioridade da regra deve ser maior ou igual a 0."
            );
        }

        if (description != null) {
            String trimmedDesc = description.trim();
            if (trimmedDesc.length() > MAX_DESCRIPTION_LENGTH) {
                throw InvalidRuleDefinitionException.invalidRuleDefinition(
                    "rules.description",
                    "A descrição da regra deve ter no máximo %d caracteres.".formatted(MAX_DESCRIPTION_LENGTH)
                );
            }
            description = trimmedDesc.isEmpty() ? null : trimmedDesc;
        }

        if (conditions == null) {
            conditions = List.of();
        } else {
            if (conditions.size() > MAX_CONDITIONS_PER_RULE) {
                throw InvalidRuleDefinitionException.invalidRuleDefinition(
                    "rules.conditions",
                    "Cada regra permite no máximo %d condições.".formatted(MAX_CONDITIONS_PER_RULE)
                );
            }
            for (RuleCondition condition : conditions) {
                if (condition == null) {
                    throw InvalidRuleDefinitionException.invalidRuleDefinition(
                        "rules.conditions",
                        "A lista de condições não pode conter elementos nulos."
                    );
                }
            }
            conditions = List.copyOf(conditions);
        }

        if (outputs == null || outputs.isEmpty()) {
            throw InvalidRuleDefinitionException.invalidOutputValue(
                "rules.outputs",
                "Cada regra deve declarar ao menos 1 campo de saída válido (RN-004)."
            );
        }
        Map<String, Object> normalizedOutputs = new LinkedHashMap<>(outputs.size());
        for (Map.Entry<String, Object> entry : outputs.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank()) {
                throw InvalidRuleDefinitionException.invalidOutputValue(
                    "rules.outputs",
                    "O nome do campo de saída não pode ser vazio."
                );
            }
            if (entry.getValue() == null) {
                throw InvalidRuleDefinitionException.invalidOutputValue(
                    "rules.outputs." + key.trim(),
                    "O valor de saída para o campo '%s' não pode ser nulo.".formatted(key.trim())
                );
            }
            normalizedOutputs.put(key.trim(), entry.getValue());
        }
        outputs = Collections.unmodifiableMap(normalizedOutputs);
    }

    public boolean isFallback() {
        return conditions.isEmpty();
    }
}
