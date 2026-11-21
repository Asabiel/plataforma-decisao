package com.plataformadecisao.core.rule;

import com.plataformadecisao.core.engine.FieldType;
import java.util.EnumSet;
import java.util.Set;

/**
 * Operadores relacionais e de coleção suportados nas condições da tabela de decisão (RN-012).
 */
public enum ConditionOperator {
    EQUALS,
    NOT_EQUALS,
    GREATER_THAN,
    GREATER_OR_EQUAL,
    LESS_THAN,
    LESS_OR_EQUAL,
    IN,
    CONTAINS;

    private static final Set<ConditionOperator> STRING_OPERATORS =
        EnumSet.of(EQUALS, NOT_EQUALS, CONTAINS, IN);
    private static final Set<ConditionOperator> NUMBER_OPERATORS =
        EnumSet.of(EQUALS, NOT_EQUALS, GREATER_THAN, GREATER_OR_EQUAL, LESS_THAN, LESS_OR_EQUAL, IN);
    private static final Set<ConditionOperator> BOOLEAN_OPERATORS =
        EnumSet.of(EQUALS, NOT_EQUALS);
    private static final Set<ConditionOperator> LIST_OPERATORS =
        EnumSet.of(CONTAINS, EQUALS, NOT_EQUALS);

    public boolean isCompatibleWith(FieldType fieldType) {
        if (fieldType == null) {
            return false;
        }
        return switch (fieldType) {
            case STRING -> STRING_OPERATORS.contains(this);
            case NUMBER -> NUMBER_OPERATORS.contains(this);
            case BOOLEAN -> BOOLEAN_OPERATORS.contains(this);
            case LIST -> LIST_OPERATORS.contains(this);
        };
    }
}
