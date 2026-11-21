package com.plataformadecisao.core.rule;

/**
 * Condição individual dentro de uma linha da tabela de decisão (RN-004, RN-012).
 */
public record RuleCondition(
    String field,
    ConditionOperator operator,
    Object value
) {

    public RuleCondition {
        if (field == null || field.isBlank()) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "rules.conditions.field",
                "O nome do campo da condição é obrigatório."
            );
        }
        field = field.trim();

        if (operator == null) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "rules.conditions.operator",
                "O operador da condição é obrigatório."
            );
        }

        if (value == null) {
            throw InvalidRuleDefinitionException.invalidConditionValue(
                "rules.conditions.value",
                "O valor da condição para o campo '%s' não pode ser nulo.".formatted(field)
            );
        }
    }
}
