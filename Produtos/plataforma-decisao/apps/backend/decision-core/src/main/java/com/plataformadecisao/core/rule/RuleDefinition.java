package com.plataformadecisao.core.rule;

/**
 * Abstração selada para definições polimórficas de regras (ADR-0002).
 */
public sealed interface RuleDefinition permits DecisionTableDefinition {

    String RULE_TYPE_DECISION_TABLE = "DECISION_TABLE";

    String ruleType();
}
