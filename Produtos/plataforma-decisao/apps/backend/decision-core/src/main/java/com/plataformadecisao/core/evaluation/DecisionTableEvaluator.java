package com.plataformadecisao.core.evaluation;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.NumericValues;
import com.plataformadecisao.core.rule.RuleCondition;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Avaliador puro e determinístico de Tabelas de Decisão (ADR-0001, ADR-0002, RN-004, RN-005, RN-009, RN-012).
 */
public class DecisionTableEvaluator implements RuleEvaluator {

    @Override
    public EvaluationResult evaluate(
        RuleDefinition definition,
        EngineContract contract,
        Map<String, Object> rawInput
    ) {
        Objects.requireNonNull(definition, "A definição da regra é obrigatória.");
        Objects.requireNonNull(contract, "O contrato do motor é obrigatório.");

        Map<String, Object> normalizedInput = InputPayloadValidator.validateAndNormalize(rawInput, contract);
        Map<String, FieldType> inputTypes = indexInputTypes(contract);
        long startNanos = System.nanoTime();

        return switch (definition) {
            case DecisionTableDefinition table -> evaluateDecisionTable(table, inputTypes, normalizedInput, startNanos);
        };
    }

    private EvaluationResult evaluateDecisionTable(
        DecisionTableDefinition table,
        Map<String, FieldType> inputTypes,
        Map<String, Object> normalizedInput,
        long startNanos
    ) {
        List<DecisionRule> rules = table.rules();
        RuleEvaluationTrace[] traces = new RuleEvaluationTrace[rules.size()];

        DecisionRule winningConditional = null;
        int winningIndex = -1;
        DecisionRule enabledFallback = null;
        int fallbackIndex = -1;

        for (int i = 0; i < rules.size(); i++) {
            DecisionRule rule = rules.get(i);
            if (!rule.enabled()) {
                traces[i] = new RuleEvaluationTrace(
                    rule.id(),
                    rule.order(),
                    rule.priority(),
                    rule.description(),
                    RuleEvaluationStatus.SKIPPED_DISABLED,
                    rule.isFallback(),
                    List.of()
                );
                continue;
            }

            if (rule.isFallback()) {
                enabledFallback = rule;
                fallbackIndex = i;
                continue;
            }

            if (table.hitPolicy() == HitPolicy.FIRST && winningConditional != null) {
                traces[i] = new RuleEvaluationTrace(
                    rule.id(),
                    rule.order(),
                    rule.priority(),
                    rule.description(),
                    RuleEvaluationStatus.SKIPPED_AFTER_FIRST,
                    false,
                    List.of()
                );
                continue;
            }

            List<ConditionEvaluationTrace> conditionResults = evaluateConditions(
                rule.conditions(),
                inputTypes,
                normalizedInput
            );
            boolean allSatisfied = conditionResults.stream().allMatch(ConditionEvaluationTrace::satisfied);

            if (allSatisfied) {
                traces[i] = new RuleEvaluationTrace(
                    rule.id(),
                    rule.order(),
                    rule.priority(),
                    rule.description(),
                    RuleEvaluationStatus.MATCHED,
                    false,
                    conditionResults
                );
                if (winningConditional == null
                    || (table.hitPolicy() == HitPolicy.PRIORITY && rule.priority() > winningConditional.priority())) {
                    winningConditional = rule;
                    winningIndex = i;
                }
            } else {
                traces[i] = new RuleEvaluationTrace(
                    rule.id(),
                    rule.order(),
                    rule.priority(),
                    rule.description(),
                    RuleEvaluationStatus.NOT_MATCHED,
                    false,
                    conditionResults
                );
            }
        }

        if (enabledFallback != null) {
            RuleEvaluationStatus fallbackStatus;
            if (winningConditional == null) {
                fallbackStatus = RuleEvaluationStatus.MATCHED;
            } else if (table.hitPolicy() == HitPolicy.FIRST && fallbackIndex > winningIndex) {
                fallbackStatus = RuleEvaluationStatus.SKIPPED_AFTER_FIRST;
            } else {
                fallbackStatus = RuleEvaluationStatus.NOT_MATCHED;
            }
            traces[fallbackIndex] = new RuleEvaluationTrace(
                enabledFallback.id(),
                enabledFallback.order(),
                enabledFallback.priority(),
                enabledFallback.description(),
                fallbackStatus,
                true,
                List.of()
            );
        }

        long durationMicros = Math.max(0L, (System.nanoTime() - startNanos) / 1_000L);
        List<RuleEvaluationTrace> evaluatedRules = List.of(traces);

        if (winningConditional != null) {
            return new EvaluationResult(
                true,
                false,
                winningConditional.id(),
                winningConditional.description(),
                winningConditional.outputs(),
                evaluatedRules,
                durationMicros
            );
        }

        if (enabledFallback != null) {
            return new EvaluationResult(
                true,
                true,
                enabledFallback.id(),
                enabledFallback.description(),
                enabledFallback.outputs(),
                evaluatedRules,
                durationMicros
            );
        }

        return new EvaluationResult(
            false,
            false,
            null,
            null,
            table.defaultOutput(),
            evaluatedRules,
            durationMicros
        );
    }

    private List<ConditionEvaluationTrace> evaluateConditions(
        List<RuleCondition> conditions,
        Map<String, FieldType> inputTypes,
        Map<String, Object> normalizedInput
    ) {
        List<ConditionEvaluationTrace> results = new ArrayList<>(conditions.size());
        for (RuleCondition condition : conditions) {
            Object actualValue = normalizedInput.get(condition.field());
            FieldType fieldType = inputTypes.get(condition.field());
            boolean satisfied = actualValue != null
                && fieldType != null
                && evaluateOperator(fieldType, condition.operator(), condition.value(), actualValue);

            results.add(new ConditionEvaluationTrace(
                condition.field(),
                condition.operator(),
                condition.value(),
                actualValue,
                satisfied
            ));
        }
        return results;
    }

    private static boolean evaluateOperator(
        FieldType fieldType,
        ConditionOperator operator,
        Object expectedValue,
        Object actualValue
    ) {
        return switch (fieldType) {
            case STRING -> evaluateString((String) actualValue, operator, expectedValue);
            case NUMBER -> evaluateNumber((BigDecimal) actualValue, operator, expectedValue);
            case BOOLEAN -> evaluateBoolean((Boolean) actualValue, operator, expectedValue);
            case LIST -> evaluateList((Collection<?>) actualValue, operator, expectedValue);
        };
    }

    private static boolean evaluateString(String actual, ConditionOperator operator, Object expected) {
        return switch (operator) {
            case EQUALS -> actual.equals(expected);
            case NOT_EQUALS -> !actual.equals(expected);
            case CONTAINS -> actual.contains((String) expected);
            case IN -> ((Collection<?>) expected).contains(actual);
            default -> false;
        };
    }

    private static boolean evaluateNumber(BigDecimal actual, ConditionOperator operator, Object expected) {
        if (operator == ConditionOperator.IN) {
            return ((Collection<?>) expected).stream()
                .anyMatch(item -> NumericValues.scalarEquals(actual, item));
        }
        BigDecimal expectedBd = NumericValues.toFiniteBigDecimal(expected).orElse(null);
        if (expectedBd == null) {
            return false;
        }
        int cmp = actual.compareTo(expectedBd);
        return switch (operator) {
            case EQUALS -> cmp == 0;
            case NOT_EQUALS -> cmp != 0;
            case GREATER_THAN -> cmp > 0;
            case GREATER_OR_EQUAL -> cmp >= 0;
            case LESS_THAN -> cmp < 0;
            case LESS_OR_EQUAL -> cmp <= 0;
            default -> false;
        };
    }

    private static boolean evaluateBoolean(Boolean actual, ConditionOperator operator, Object expected) {
        return switch (operator) {
            case EQUALS -> Objects.equals(actual, expected);
            case NOT_EQUALS -> !Objects.equals(actual, expected);
            default -> false;
        };
    }

    private static boolean evaluateList(Collection<?> actual, ConditionOperator operator, Object expected) {
        return switch (operator) {
            case CONTAINS -> actual.stream().anyMatch(item -> NumericValues.scalarEquals(item, expected));
            case EQUALS -> collectionsEqual(actual, (Collection<?>) expected);
            case NOT_EQUALS -> !collectionsEqual(actual, (Collection<?>) expected);
            default -> false;
        };
    }

    private static boolean collectionsEqual(Collection<?> left, Collection<?> right) {
        if (left == null || right == null || left.size() != right.size()) {
            return false;
        }
        Iterator<?> leftIt = left.iterator();
        Iterator<?> rightIt = right.iterator();
        while (leftIt.hasNext()) {
            if (!NumericValues.scalarEquals(leftIt.next(), rightIt.next())) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, FieldType> indexInputTypes(EngineContract contract) {
        Map<String, FieldType> map = new LinkedHashMap<>(contract.inputFields().size());
        for (InputFieldDefinition field : contract.inputFields()) {
            map.put(field.name(), field.type());
        }
        return map;
    }
}
