package com.plataformadecisao.core.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.FieldType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DecisionTableDefinitionTest {

    @Test
    @DisplayName("CT-01 / CT-06: deve construir DecisionRule e DecisionTableDefinition válidos e normalizar campos")
    void shouldBuildValidRuleAndTable() {
        RuleCondition condition = new RuleCondition("  idade  ", ConditionOperator.GREATER_OR_EQUAL, 21);
        assertThat(condition.field()).isEqualTo("idade");

        DecisionRule conditionalRule = new DecisionRule(
            "  regra-1  ",
            0,
            100,
            "  Regra principal  ",
            true,
            List.of(condition),
            Map.of("  aprovado  ", true)
        );
        assertThat(conditionalRule.id()).isEqualTo("regra-1");
        assertThat(conditionalRule.description()).isEqualTo("Regra principal");
        assertThat(conditionalRule.isFallback()).isFalse();
        assertThat(conditionalRule.outputs()).containsEntry("aprovado", true);

        DecisionRule fallbackRule = new DecisionRule(
            "regra-fallback",
            1,
            0,
            "   ",
            true,
            null,
            Map.of("aprovado", false)
        );
        assertThat(fallbackRule.description()).isNull();
        assertThat(fallbackRule.isFallback()).isTrue();

        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(conditionalRule, fallbackRule),
            Map.of("  aprovado  ", false)
        );
        assertThat(table.ruleType()).isEqualTo(RuleDefinition.RULE_TYPE_DECISION_TABLE);
        assertThat(table.rules()).hasSize(2);
        assertThat(table.defaultOutput()).containsEntry("aprovado", false);

        DecisionTableDefinition emptyDefaultTable = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(conditionalRule),
            null
        );
        assertThat(emptyDefaultTable.defaultOutput()).isEmpty();
    }

    @Test
    @DisplayName("CT-04: deve verificar matriz de compatibilidade FieldType x ConditionOperator")
    void shouldVerifyOperatorCompatibilityMatrix() {
        assertThat(ConditionOperator.EQUALS.isCompatibleWith(null)).isFalse();

        assertThat(ConditionOperator.CONTAINS.isCompatibleWith(FieldType.STRING)).isTrue();
        assertThat(ConditionOperator.IN.isCompatibleWith(FieldType.STRING)).isTrue();
        assertThat(ConditionOperator.GREATER_THAN.isCompatibleWith(FieldType.STRING)).isFalse();

        assertThat(ConditionOperator.GREATER_OR_EQUAL.isCompatibleWith(FieldType.NUMBER)).isTrue();
        assertThat(ConditionOperator.LESS_OR_EQUAL.isCompatibleWith(FieldType.NUMBER)).isTrue();
        assertThat(ConditionOperator.IN.isCompatibleWith(FieldType.NUMBER)).isTrue();
        assertThat(ConditionOperator.CONTAINS.isCompatibleWith(FieldType.NUMBER)).isFalse();

        assertThat(ConditionOperator.EQUALS.isCompatibleWith(FieldType.BOOLEAN)).isTrue();
        assertThat(ConditionOperator.NOT_EQUALS.isCompatibleWith(FieldType.BOOLEAN)).isTrue();
        assertThat(ConditionOperator.IN.isCompatibleWith(FieldType.BOOLEAN)).isFalse();

        assertThat(ConditionOperator.CONTAINS.isCompatibleWith(FieldType.LIST)).isTrue();
        assertThat(ConditionOperator.EQUALS.isCompatibleWith(FieldType.LIST)).isTrue();
        assertThat(ConditionOperator.IN.isCompatibleWith(FieldType.LIST)).isFalse();
    }

    @Test
    @DisplayName("CT-06 / CT-08: deve rejeitar violações estruturais em RuleCondition, DecisionRule e DecisionTableDefinition")
    void shouldRejectStructuralViolations() {
        assertThatThrownBy(() -> new RuleCondition(" ", ConditionOperator.EQUALS, 1))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code", "field")
            .containsExactly(InvalidRuleDefinitionException.CODE_INVALID_RULE_DEFINITION, "rules.conditions.field");

        assertThatThrownBy(() -> new RuleCondition("idade", null, 1))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code", "field")
            .containsExactly(InvalidRuleDefinitionException.CODE_INVALID_RULE_DEFINITION, "rules.conditions.operator");

        assertThatThrownBy(() -> new RuleCondition("idade", ConditionOperator.EQUALS, null))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code", "field")
            .containsExactly(InvalidRuleDefinitionException.CODE_INVALID_CONDITION_VALUE, "rules.conditions.value");

        assertThatThrownBy(() -> new DecisionRule(" ", 0, 0, null, true, List.of(), Map.of("a", true)))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules.id");

        assertThatThrownBy(() -> new DecisionRule("r1", -1, 0, null, true, List.of(), Map.of("a", true)))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules.order");

        assertThatThrownBy(() -> new DecisionRule("r1", 0, -1, null, true, List.of(), Map.of("a", true)))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules.priority");

        String desc255 = "d".repeat(255);
        DecisionRule maxDescRule = new DecisionRule("r-255", 0, 0, desc255, true, List.of(), Map.of("a", true));
        assertThat(maxDescRule.description()).hasSize(255);

        assertThatThrownBy(() -> new DecisionRule("r1", 0, 0, "d".repeat(256), true, List.of(), Map.of("a", true)))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules.description");

        List<RuleCondition> cond20 = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            cond20.add(new RuleCondition("idade", ConditionOperator.EQUALS, i));
        }
        DecisionRule maxCondRule = new DecisionRule("r-20", 0, 0, null, true, cond20, Map.of("a", true));
        assertThat(maxCondRule.conditions()).hasSize(20);

        List<RuleCondition> cond21 = new ArrayList<>(cond20);
        cond21.add(new RuleCondition("idade", ConditionOperator.EQUALS, 21));
        assertThatThrownBy(() -> new DecisionRule("r1", 0, 0, null, true, cond21, Map.of("a", true)))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules.conditions");

        List<RuleCondition> condWithNull = new ArrayList<>();
        condWithNull.add(null);
        assertThatThrownBy(() -> new DecisionRule("r1", 0, 0, null, true, condWithNull, Map.of("a", true)))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules.conditions");

        assertThatThrownBy(() -> new DecisionRule("r1", 0, 0, null, true, List.of(), Map.of()))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code")
            .isEqualTo(InvalidRuleDefinitionException.CODE_INVALID_OUTPUT_VALUE);

        Map<String, Object> blankKeyOut = new HashMap<>();
        blankKeyOut.put("  ", true);
        assertThatThrownBy(() -> new DecisionRule("r1", 0, 0, null, true, List.of(), blankKeyOut))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code")
            .isEqualTo(InvalidRuleDefinitionException.CODE_INVALID_OUTPUT_VALUE);

        Map<String, Object> nullValOut = new HashMap<>();
        nullValOut.put("aprovado", null);
        assertThatThrownBy(() -> new DecisionRule("r1", 0, 0, null, true, List.of(), nullValOut))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules.outputs.aprovado");

        // Table validations
        assertThatThrownBy(() -> new DecisionTableDefinition(null, List.of(), Map.of()))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("hitPolicy");

        assertThatThrownBy(() -> new DecisionTableDefinition(HitPolicy.FIRST, null, Map.of()))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules");

        List<DecisionRule> rulesWithNull = new ArrayList<>();
        rulesWithNull.add(null);
        assertThatThrownBy(() -> new DecisionTableDefinition(HitPolicy.FIRST, rulesWithNull, Map.of()))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules");

        DecisionRule fb1 = new DecisionRule("fb-1", 0, 0, null, true, List.of(), Map.of("a", true));
        DecisionRule fb2 = new DecisionRule("fb-2", 1, 0, null, true, List.of(), Map.of("a", false));
        assertThatThrownBy(() -> new DecisionTableDefinition(HitPolicy.FIRST, List.of(fb1, fb2), Map.of()))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .hasMessageContaining("1 linha fallback");

        DecisionRule dup1 = new DecisionRule("dup", 0, 0, null, true, cond20, Map.of("a", true));
        DecisionRule dup2 = new DecisionRule("dup", 1, 0, null, true, cond20, Map.of("a", false));
        assertThatThrownBy(() -> new DecisionTableDefinition(HitPolicy.FIRST, List.of(dup1, dup2), Map.of()))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules.id");

        List<DecisionRule> rules500 = new ArrayList<>(500);
        for (int i = 0; i < 500; i++) {
            rules500.add(new DecisionRule("r-" + i, i, 0, null, true, cond20, Map.of("a", true)));
        }
        DecisionTableDefinition maxRulesTable = new DecisionTableDefinition(HitPolicy.FIRST, rules500, Map.of());
        assertThat(maxRulesTable.rules()).hasSize(500);

        List<DecisionRule> rules501 = new ArrayList<>(rules500);
        rules501.add(new DecisionRule("r-500", 500, 0, null, true, cond20, Map.of("a", true)));
        assertThatThrownBy(() -> new DecisionTableDefinition(HitPolicy.FIRST, rules501, Map.of()))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("rules");

        Map<String, Object> blankDefaultKey = new HashMap<>();
        blankDefaultKey.put(" ", true);
        assertThatThrownBy(() -> new DecisionTableDefinition(HitPolicy.FIRST, List.of(), blankDefaultKey))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("defaultOutput");

        Map<String, Object> nullDefaultVal = new HashMap<>();
        nullDefaultVal.put("aprovado", null);
        assertThatThrownBy(() -> new DecisionTableDefinition(HitPolicy.FIRST, List.of(), nullDefaultVal))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("defaultOutput.aprovado");
    }
}
