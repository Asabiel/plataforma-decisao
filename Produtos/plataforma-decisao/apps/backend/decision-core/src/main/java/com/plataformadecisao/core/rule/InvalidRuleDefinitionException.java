package com.plataformadecisao.core.rule;

/**
 * Exceção de domínio lançada quando a definição de uma regra ou tabela de decisão viola invariantes
 * estruturais ou de contrato (RN-003, RN-004, RN-005, RN-012).
 */
public class InvalidRuleDefinitionException extends RuntimeException {

    public static final String CODE_UNKNOWN_CONTRACT_FIELD = "RN-003";
    public static final String CODE_INVALID_OPERATOR_FOR_TYPE = "INVALID_OPERATOR_FOR_TYPE";
    public static final String CODE_INVALID_CONDITION_VALUE = "INVALID_CONDITION_VALUE";
    public static final String CODE_INVALID_OUTPUT_VALUE = "INVALID_OUTPUT_VALUE";
    public static final String CODE_INVALID_RULE_DEFINITION = "INVALID_RULE_DEFINITION";

    private final String code;
    private final String field;

    public InvalidRuleDefinitionException(String code, String field, String message) {
        super(message);
        this.code = code;
        this.field = field;
    }

    public static InvalidRuleDefinitionException unknownContractField(String field, String message) {
        return new InvalidRuleDefinitionException(CODE_UNKNOWN_CONTRACT_FIELD, field, message);
    }

    public static InvalidRuleDefinitionException invalidOperatorForType(String field, String message) {
        return new InvalidRuleDefinitionException(CODE_INVALID_OPERATOR_FOR_TYPE, field, message);
    }

    public static InvalidRuleDefinitionException invalidConditionValue(String field, String message) {
        return new InvalidRuleDefinitionException(CODE_INVALID_CONDITION_VALUE, field, message);
    }

    public static InvalidRuleDefinitionException invalidOutputValue(String field, String message) {
        return new InvalidRuleDefinitionException(CODE_INVALID_OUTPUT_VALUE, field, message);
    }

    public static InvalidRuleDefinitionException invalidRuleDefinition(String field, String message) {
        return new InvalidRuleDefinitionException(CODE_INVALID_RULE_DEFINITION, field, message);
    }

    public String getCode() {
        return code;
    }

    public String getField() {
        return field;
    }
}
