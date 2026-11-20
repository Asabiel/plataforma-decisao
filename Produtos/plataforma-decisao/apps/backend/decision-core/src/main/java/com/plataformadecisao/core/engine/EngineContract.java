package com.plataformadecisao.core.engine;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * Contrato tipado de entrada e saída de um motor de decisão (RN-002).
 */
public record EngineContract(
    List<InputFieldDefinition> inputFields,
    List<OutputFieldDefinition> outputFields
) {

    public static final int MIN_FIELDS = 1;
    public static final int MAX_FIELDS = 50;

    public EngineContract {
        inputFields = validateFields(inputFields, InputFieldDefinition::name, "inputFields");
        outputFields = validateFields(outputFields, OutputFieldDefinition::name, "outputFields");
    }

    private static <T> List<T> validateFields(
        List<T> fields,
        Function<T, String> nameExtractor,
        String fieldPath
    ) {
        if (fields == null || fields.size() < MIN_FIELDS) {
            throw InvalidEngineContractException.contractSizeViolation(
                fieldPath,
                "Contrato deve declarar ao menos %d campo em %s (RN-002).".formatted(MIN_FIELDS, fieldPath)
            );
        }
        if (fields.size() > MAX_FIELDS) {
            throw InvalidEngineContractException.contractSizeViolation(
                fieldPath,
                "Contrato permite no máximo %d campos em %s (RN-002).".formatted(MAX_FIELDS, fieldPath)
            );
        }

        Set<String> seenNames = new HashSet<>(fields.size());
        for (T field : fields) {
            if (field == null) {
                throw InvalidEngineContractException.invalidField(fieldPath, "Definição de campo não pode ser nula.");
            }
            String fieldName = nameExtractor.apply(field);
            String normalizedKey = fieldName.toLowerCase(Locale.ROOT);
            if (!seenNames.add(normalizedKey)) {
                throw InvalidEngineContractException.duplicateField(
                    fieldPath,
                    "Campo duplicado '%s' em %s (comparação case-insensitive).".formatted(fieldName, fieldPath)
                );
            }
        }
        return List.copyOf(fields);
    }
}
