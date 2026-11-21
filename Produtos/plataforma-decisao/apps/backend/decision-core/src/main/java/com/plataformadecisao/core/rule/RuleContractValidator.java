package com.plataformadecisao.core.rule;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validador e normalizador semântico puro de Tabelas de Decisão frente ao {@link EngineContract}
 * (RN-003, RN-004, RN-005, RN-012).
 */
public final class RuleContractValidator {

    public static final int MAX_IN_ITEMS = 100;

    private RuleContractValidator() {
    }

    public static DecisionTableDefinition validateAndNormalize(
        DecisionTableDefinition table,
        EngineContract contract
    ) {
        if (table == null) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "ruleDefinition",
                "A definição da tabela de decisão é obrigatória."
            );
        }
        if (contract == null) {
            throw InvalidRuleDefinitionException.invalidRuleDefinition(
                "contract",
                "O contrato do motor é obrigatório para validar as regras."
            );
        }

        Map<String, InputFieldDefinition> inputsByName = new LinkedHashMap<>(contract.inputFields().size());
        for (InputFieldDefinition input : contract.inputFields()) {
            inputsByName.put(input.name(), input);
        }

        Map<String, OutputFieldDefinition> outputsByName = new LinkedHashMap<>(contract.outputFields().size());
        for (OutputFieldDefinition output : contract.outputFields()) {
            outputsByName.put(output.name(), output);
        }

        List<DecisionRule> normalizedRules = new ArrayList<>(table.rules().size());
        for (int index = 0; index < table.rules().size(); index++) {
            DecisionRule rule = table.rules().get(index);
            List<RuleCondition> normalizedConditions = new ArrayList<>(rule.conditions().size());

            for (RuleCondition condition : rule.conditions()) {
                InputFieldDefinition inputDef = inputsByName.get(condition.field());
                if (inputDef == null) {
                    throw InvalidRuleDefinitionException.unknownContractField(
                        "rules.conditions.field",
                        "O campo de entrada '%s' não está declarado no contrato do motor (RN-003)."
                            .formatted(condition.field())
                    );
                }

                if (!condition.operator().isCompatibleWith(inputDef.type())) {
                    throw InvalidRuleDefinitionException.invalidOperatorForType(
                        "rules.conditions.operator",
                        "O operador '%s' é incompatível com o campo '%s' do tipo '%s' (RN-012)."
                            .formatted(condition.operator(), condition.field(), inputDef.type())
                    );
                }

                Object normalizedVal = validateAndNormalizeConditionValue(
                    condition.field(),
                    inputDef.type(),
                    condition.operator(),
                    condition.value()
                );
                normalizedConditions.add(new RuleCondition(condition.field(), condition.operator(), normalizedVal));
            }

            Map<String, Object> normalizedOutputs = validateAndNormalizeOutputs(
                rule.outputs(),
                outputsByName,
                "rules.outputs"
            );

            normalizedRules.add(new DecisionRule(
                rule.id(),
                index,
                rule.priority(),
                rule.description(),
                rule.enabled(),
                normalizedConditions,
                normalizedOutputs
            ));
        }

        Map<String, Object> normalizedDefaultOutput = table.defaultOutput().isEmpty()
            ? Map.of()
            : validateAndNormalizeOutputs(table.defaultOutput(), outputsByName, "defaultOutput");

        return new DecisionTableDefinition(table.hitPolicy(), normalizedRules, normalizedDefaultOutput);
    }

    public static Set<String> extractReferencedInputFields(DecisionTableDefinition table) {
        if (table == null) {
            return Set.of();
        }
        Set<String> fields = new LinkedHashSet<>();
        for (DecisionRule rule : table.rules()) {
            for (RuleCondition condition : rule.conditions()) {
                fields.add(condition.field());
            }
        }
        return Collections.unmodifiableSet(fields);
    }

    public static Set<String> extractReferencedOutputFields(DecisionTableDefinition table) {
        if (table == null) {
            return Set.of();
        }
        Set<String> fields = new LinkedHashSet<>();
        for (DecisionRule rule : table.rules()) {
            fields.addAll(rule.outputs().keySet());
        }
        fields.addAll(table.defaultOutput().keySet());
        return Collections.unmodifiableSet(fields);
    }

    private static Object validateAndNormalizeConditionValue(
        String fieldName,
        FieldType fieldType,
        ConditionOperator operator,
        Object rawValue
    ) {
        String fieldPath = "rules.conditions.value";
        if (operator == ConditionOperator.IN) {
            if (!(rawValue instanceof Collection<?> items) || items.isEmpty()) {
                throw InvalidRuleDefinitionException.invalidConditionValue(
                    fieldPath,
                    "O operador IN para o campo '%s' exige uma lista não vazia de valores (RN-012)."
                        .formatted(fieldName)
                );
            }
            if (items.size() > MAX_IN_ITEMS) {
                throw InvalidRuleDefinitionException.invalidConditionValue(
                    fieldPath,
                    "O operador IN para o campo '%s' permite no máximo %d itens."
                        .formatted(fieldName, MAX_IN_ITEMS)
                );
            }
            List<Object> normalizedList = new ArrayList<>(items.size());
            for (Object item : items) {
                normalizedList.add(validateScalarForType(fieldName, fieldType, item, fieldPath, true));
            }
            return List.copyOf(normalizedList);
        }

        if (fieldType == FieldType.LIST) {
            if (operator == ConditionOperator.CONTAINS) {
                return validateAnyScalar(fieldName, rawValue, fieldPath, true);
            }
            return validateHomogeneousScalarList(fieldName, rawValue, fieldPath, true);
        }

        return validateScalarForType(fieldName, fieldType, rawValue, fieldPath, true);
    }

    private static Map<String, Object> validateAndNormalizeOutputs(
        Map<String, Object> rawOutputs,
        Map<String, OutputFieldDefinition> outputsByName,
        String basePath
    ) {
        Map<String, Object> normalized = new LinkedHashMap<>(rawOutputs.size());
        for (Map.Entry<String, Object> entry : rawOutputs.entrySet()) {
            String fieldName = entry.getKey();
            OutputFieldDefinition outputDef = outputsByName.get(fieldName);
            if (outputDef == null) {
                throw InvalidRuleDefinitionException.unknownContractField(
                    basePath + "." + fieldName,
                    "O campo de saída '%s' não está declarado no contrato do motor (RN-003)."
                        .formatted(fieldName)
                );
            }
            String fieldPath = basePath + "." + fieldName;
            Object normalizedValue = outputDef.type() == FieldType.LIST
                ? validateHomogeneousScalarList(fieldName, entry.getValue(), fieldPath, false)
                : validateScalarForType(fieldName, outputDef.type(), entry.getValue(), fieldPath, false);
            normalized.put(fieldName, normalizedValue);
        }
        return Collections.unmodifiableMap(normalized);
    }

    private static Object validateScalarForType(
        String fieldName,
        FieldType fieldType,
        Object rawValue,
        String fieldPath,
        boolean conditionContext
    ) {
        return switch (fieldType) {
            case STRING -> {
                if (rawValue instanceof String str) {
                    yield str;
                }
                throw valueMismatch(fieldPath, fieldName, fieldType, conditionContext);
            }
            case NUMBER -> toCanonicalBigDecimal(rawValue, fieldPath, fieldName, fieldType, conditionContext);
            case BOOLEAN -> {
                if (rawValue instanceof Boolean bool) {
                    yield bool;
                }
                throw valueMismatch(fieldPath, fieldName, fieldType, conditionContext);
            }
            case LIST -> throw valueMismatch(fieldPath, fieldName, fieldType, conditionContext);
        };
    }

    private static Object validateAnyScalar(
        String fieldName,
        Object rawValue,
        String fieldPath,
        boolean conditionContext
    ) {
        if (rawValue instanceof String || rawValue instanceof Boolean) {
            return rawValue;
        }
        if (rawValue instanceof Number) {
            return toCanonicalBigDecimal(rawValue, fieldPath, fieldName, FieldType.LIST, conditionContext);
        }
        throw valueMismatch(fieldPath, fieldName, FieldType.LIST, conditionContext);
    }

    private static List<Object> validateHomogeneousScalarList(
        String fieldName,
        Object rawValue,
        String fieldPath,
        boolean conditionContext
    ) {
        if (!(rawValue instanceof Collection<?> items)) {
            throw valueMismatch(fieldPath, fieldName, FieldType.LIST, conditionContext);
        }
        List<Object> normalized = new ArrayList<>(items.size());
        Class<?> elementCategory = null;
        for (Object item : items) {
            Object norm = validateAnyScalar(fieldName, item, fieldPath, conditionContext);
            Class<?> currentCategory = norm instanceof BigDecimal ? BigDecimal.class : norm.getClass();
            if (elementCategory == null) {
                elementCategory = currentCategory;
            } else if (!elementCategory.equals(currentCategory)) {
                throw valueMismatch(fieldPath, fieldName, FieldType.LIST, conditionContext);
            }
            normalized.add(norm);
        }
        return List.copyOf(normalized);
    }

    private static BigDecimal toCanonicalBigDecimal(
        Object rawValue,
        String fieldPath,
        String fieldName,
        FieldType fieldType,
        boolean conditionContext
    ) {
        if (rawValue instanceof BigDecimal bd) {
            return bd;
        }
        if (rawValue instanceof BigInteger bi) {
            return new BigDecimal(bi);
        }
        if (rawValue instanceof Integer || rawValue instanceof Long
            || rawValue instanceof Short || rawValue instanceof Byte) {
            return BigDecimal.valueOf(((Number) rawValue).longValue());
        }
        if (rawValue instanceof Double d) {
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                throw valueMismatch(fieldPath, fieldName, fieldType, conditionContext);
            }
            return BigDecimal.valueOf(d);
        }
        if (rawValue instanceof Float f) {
            if (Float.isNaN(f) || Float.isInfinite(f)) {
                throw valueMismatch(fieldPath, fieldName, fieldType, conditionContext);
            }
            return new BigDecimal(Float.toString(f));
        }
        throw valueMismatch(fieldPath, fieldName, fieldType, conditionContext);
    }

    private static InvalidRuleDefinitionException valueMismatch(
        String fieldPath,
        String fieldName,
        FieldType fieldType,
        boolean conditionContext
    ) {
        String message = "Valor incompatível com o campo '%s' do tipo '%s' (RN-012)."
            .formatted(fieldName, fieldType);
        return conditionContext
            ? InvalidRuleDefinitionException.invalidConditionValue(fieldPath, message)
            : InvalidRuleDefinitionException.invalidOutputValue(fieldPath, message);
    }
}
