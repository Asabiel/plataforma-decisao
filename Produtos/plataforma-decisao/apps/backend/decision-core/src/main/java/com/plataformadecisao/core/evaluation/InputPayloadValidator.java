package com.plataformadecisao.core.evaluation;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.rule.NumericValues;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Validador e normalizador estrito do payload de entrada frente ao {@link EngineContract} (RN-004, RN-012).
 */
public final class InputPayloadValidator {

    private InputPayloadValidator() {
    }

    public static Map<String, Object> validateAndNormalize(
        Map<String, Object> rawInput,
        EngineContract contract
    ) {
        Objects.requireNonNull(contract, "O contrato do motor é obrigatório.");

        if (rawInput == null) {
            throw new InvalidEvaluationInputException(
                "O payload de entrada (input) é obrigatório.",
                List.of(new InputViolation("input", "O objeto input é obrigatório."))
            );
        }

        List<InputViolation> violations = new ArrayList<>();
        Map<String, Object> normalized = new LinkedHashMap<>();

        for (InputFieldDefinition fieldDef : contract.inputFields()) {
            String name = fieldDef.name();
            Object rawValue = rawInput.get(name);

            if (rawValue == null) {
                if (fieldDef.required()) {
                    violations.add(new InputViolation(
                        name,
                        "O campo obrigatório '%s' está ausente ou nulo.".formatted(name)
                    ));
                }
                continue;
            }

            normalizeFieldValue(name, fieldDef.type(), rawValue, violations)
                .ifPresent(value -> normalized.put(name, value));
        }

        if (!violations.isEmpty()) {
            throw new InvalidEvaluationInputException(
                "O payload de entrada não atende ao contrato do motor.",
                violations
            );
        }

        return Collections.unmodifiableMap(normalized);
    }

    private static Optional<Object> normalizeFieldValue(
        String fieldName,
        FieldType expectedType,
        Object rawValue,
        List<InputViolation> violations
    ) {
        return switch (expectedType) {
            case STRING -> {
                if (rawValue instanceof String str) {
                    yield Optional.of(str);
                }
                violations.add(typeViolation(fieldName, expectedType));
                yield Optional.empty();
            }
            case NUMBER -> {
                Optional<BigDecimal> number = NumericValues.toFiniteBigDecimal(rawValue);
                if (number.isEmpty()) {
                    violations.add(typeViolation(fieldName, expectedType));
                }
                yield number.map(Object.class::cast);
            }
            case BOOLEAN -> {
                if (rawValue instanceof Boolean bool) {
                    yield Optional.of(bool);
                }
                violations.add(typeViolation(fieldName, expectedType));
                yield Optional.empty();
            }
            case LIST -> normalizeListValue(fieldName, rawValue, violations);
        };
    }

    private static Optional<Object> normalizeListValue(
        String fieldName,
        Object rawValue,
        List<InputViolation> violations
    ) {
        if (!(rawValue instanceof Collection<?> items)) {
            violations.add(typeViolation(fieldName, FieldType.LIST));
            return Optional.empty();
        }

        List<Object> normalizedItems = new ArrayList<>(items.size());
        for (Object item : items) {
            if (item instanceof String || item instanceof Boolean) {
                normalizedItems.add(item);
            } else {
                Optional<BigDecimal> number = NumericValues.toFiniteBigDecimal(item);
                if (number.isEmpty()) {
                    violations.add(new InputViolation(
                        fieldName,
                        "O campo '%s' do tipo LIST deve conter apenas valores escalares válidos (String, Number finito ou Boolean)."
                            .formatted(fieldName)
                    ));
                    return Optional.empty();
                }
                normalizedItems.add(number.get());
            }
        }
        return Optional.of(Collections.unmodifiableList(normalizedItems));
    }

    private static InputViolation typeViolation(String fieldName, FieldType expectedType) {
        return new InputViolation(
            fieldName,
            "Valor inválido para o campo '%s': esperado tipo '%s'.".formatted(fieldName, expectedType)
        );
    }
}
