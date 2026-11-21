package com.plataformadecisao.core.rule;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Definição completa de uma Tabela de Decisão com Hit Policy, linhas ordenadas e saída padrão (ADR-0002).
 */
public record DecisionTableDefinition(
    HitPolicy hitPolicy,
    List<DecisionRule> rules,
    Map<String, Object> defaultOutput
) implements RuleDefinition {

    public static final int MAX_RULES = 500;

    public DecisionTableDefinition {
        if (hitPolicy == null) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "hitPolicy",
                "A política de resolução (hitPolicy) é obrigatória."
            );
        }

        if (rules == null) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "rules",
                "A lista de regras da tabela de decisão não pode ser nula."
            );
        }
        if (rules.size() > MAX_RULES) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "rules",
                "A tabela de decisão permite no máximo %d regras.".formatted(MAX_RULES)
            );
        }

        Set<String> seenIds = new HashSet<>(rules.size());
        int fallbackCount = 0;
        for (DecisionRule rule : rules) {
            if (rule == null) {
                throw InvalidRuleDefinitionException.invalidRuleDefinition(
                    "rules",
                    "A lista de regras não pode conter elementos nulos."
                );
            }
            if (!seenIds.add(rule.id())) {
                throw InvalidRuleDefinitionException.invalidRuleDefinition(
                    "rules.id",
                    "Identificador de regra duplicado na tabela: '%s'.".formatted(rule.id())
                );
            }
            if (rule.isFallback()) {
                fallbackCount++;
                if (fallbackCount > 1) {
                    throw InvalidRuleDefinitionException.invalidRuleDefinition(
                        "rules",
                        "A tabela de decisão permite no máximo 1 linha fallback sem condições (RN-004)."
                    );
                }
            }
        }
        rules = List.copyOf(rules);

        if (defaultOutput == null || defaultOutput.isEmpty()) {
            defaultOutput = Map.of();
        } else {
            Map<String, Object> normalizedDefault = new LinkedHashMap<>(defaultOutput.size());
            for (Map.Entry<String, Object> entry : defaultOutput.entrySet()) {
                String key = entry.getKey();
                if (key == null || key.isBlank()) {
                    throw InvalidRuleDefinitionException.invalidOutputValue(
                        "defaultOutput",
                        "O nome do campo em defaultOutput não pode ser vazio."
                    );
                }
                if (entry.getValue() == null) {
                    throw InvalidRuleDefinitionException.invalidOutputValue(
                        "defaultOutput." + key.trim(),
                        "O valor em defaultOutput para o campo '%s' não pode ser nulo.".formatted(key.trim())
                    );
                }
                normalizedDefault.put(key.trim(), entry.getValue());
            }
            defaultOutput = Collections.unmodifiableMap(normalizedDefault);
        }
    }

    @Override
    public String ruleType() {
        return RULE_TYPE_DECISION_TABLE;
    }
}
