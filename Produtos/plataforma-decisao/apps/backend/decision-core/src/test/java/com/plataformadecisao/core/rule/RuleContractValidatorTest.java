package com.plataformadecisao.core.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RuleContractValidatorTest {

    private static final EngineContract SAMPLE_CONTRACT = new EngineContract(
        List.of(
            new InputFieldDefinition("idade", FieldType.NUMBER, true, "Idade"),
            new InputFieldDefinition("rendaMensal", FieldType.NUMBER, true, "Renda"),
            new InputFieldDefinition("uf", FieldType.STRING, true, "UF"),
            new InputFieldDefinition("clienteVip", FieldType.BOOLEAN, false, "VIP"),
            new InputFieldDefinition("tags", FieldType.LIST, false, "Tags")
        ),
        List.of(
            new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Aprovado"),
            new OutputFieldDefinition("limiteSugerido", FieldType.NUMBER, "Limite"),
            new OutputFieldDefinition("motivo", FieldType.STRING, "Motivo"),
            new OutputFieldDefinition("beneficios", FieldType.LIST, "Benefícios")
        )
    );

    @Test
    @DisplayName("CT-01 / CT-02: deve validar e normalizar números para BigDecimal, listas e ordem sequencial")
    void shouldValidateAndNormalizeValidDecisionTable() {
        DecisionRule r1 = new DecisionRule(
            "regra-vip",
            99,
            100,
            "Regra VIP",
            true,
            List.of(
                new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 21),
                new RuleCondition("rendaMensal", ConditionOperator.GREATER_THAN, 3000.50d),
                new RuleCondition("uf", ConditionOperator.IN, List.of("SP", "RJ")),
                new RuleCondition("clienteVip", ConditionOperator.EQUALS, true),
                new RuleCondition("tags", ConditionOperator.CONTAINS, "OURO"),
                new RuleCondition("tags", ConditionOperator.EQUALS, List.of(10, 20L))
            ),
            Map.of(
                "aprovado", true,
                "limiteSugerido", new BigInteger("15000"),
                "motivo", "APROVADO_VIP",
                "beneficios", List.of("ISENCAO", "CASHBACK")
            )
        );
        DecisionRule r2 = new DecisionRule(
            "regra-float",
            50,
            10,
            null,
            true,
            List.of(new RuleCondition("idade", ConditionOperator.IN, List.of(18.5f, new BigDecimal("25.00")))),
            Map.of("aprovado", false, "limiteSugerido", (short) 0)
        );

        DecisionTableDefinition raw = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(r1, r2),
            Map.of("aprovado", false, "limiteSugerido", 0)
        );

        DecisionTableDefinition normalized = RuleContractValidator.validateAndNormalize(raw, SAMPLE_CONTRACT);

        assertThat(normalized.rules().get(0).order()).isEqualTo(0);
        assertThat(normalized.rules().get(1).order()).isEqualTo(1);
        assertThat(normalized.rules().get(0).conditions().get(0).value()).isEqualTo(BigDecimal.valueOf(21L));
        assertThat(normalized.rules().get(0).conditions().get(1).value()).isEqualTo(BigDecimal.valueOf(3000.50d));
        assertThat(normalized.rules().get(0).outputs().get("limiteSugerido")).isEqualTo(new BigDecimal("15000"));
        assertThat(normalized.defaultOutput().get("limiteSugerido")).isEqualTo(BigDecimal.valueOf(0L));

        assertThat(RuleContractValidator.extractReferencedInputFields(normalized))
            .containsExactly("idade", "rendaMensal", "uf", "clienteVip", "tags");
        assertThat(RuleContractValidator.extractReferencedOutputFields(normalized))
            .containsExactlyInAnyOrder("aprovado", "limiteSugerido", "motivo", "beneficios");
        assertThat(RuleContractValidator.extractReferencedInputFields(null)).isEmpty();
        assertThat(RuleContractValidator.extractReferencedOutputFields(null)).isEmpty();
    }

    @Test
    @DisplayName("CT-03: deve recusar referências a campos de entrada ou saída inexistentes no contrato (RN-003)")
    void shouldRejectUnknownContractFields() {
        DecisionRule badCondRule = new DecisionRule(
            "r1", 0, 0, null, true,
            List.of(new RuleCondition("scoreSerasa", ConditionOperator.GREATER_THAN, 700)),
            Map.of("aprovado", true)
        );
        DecisionTableDefinition t1 = new DecisionTableDefinition(HitPolicy.FIRST, List.of(badCondRule), Map.of());

        assertThatThrownBy(() -> RuleContractValidator.validateAndNormalize(t1, SAMPLE_CONTRACT))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code", "field")
            .containsExactly(InvalidRuleDefinitionException.CODE_UNKNOWN_CONTRACT_FIELD, "rules.conditions.field");

        DecisionRule badOutRule = new DecisionRule(
            "r1", 0, 0, null, true,
            List.of(),
            Map.of("taxaJuros", 1.99)
        );
        DecisionTableDefinition t2 = new DecisionTableDefinition(HitPolicy.FIRST, List.of(badOutRule), Map.of());

        assertThatThrownBy(() -> RuleContractValidator.validateAndNormalize(t2, SAMPLE_CONTRACT))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code", "field")
            .containsExactly(InvalidRuleDefinitionException.CODE_UNKNOWN_CONTRACT_FIELD, "rules.outputs.taxaJuros");

        DecisionRule okRule = new DecisionRule("r1", 0, 0, null, true, List.of(), Map.of("aprovado", true));
        DecisionTableDefinition t3 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(okRule),
            Map.of("prazoMeses", 36)
        );

        assertThatThrownBy(() -> RuleContractValidator.validateAndNormalize(t3, SAMPLE_CONTRACT))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code", "field")
            .containsExactly(InvalidRuleDefinitionException.CODE_UNKNOWN_CONTRACT_FIELD, "defaultOutput.prazoMeses");
    }

    @Test
    @DisplayName("CT-04 / CT-05 / CT-08: deve recusar operadores ou valores incompatíveis com FieldType e limites de IN")
    void shouldRejectIncompatibleOperatorsAndValues() {
        assertThatThrownBy(() -> RuleContractValidator.validateAndNormalize(null, SAMPLE_CONTRACT))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("ruleDefinition");

        DecisionTableDefinition emptyTable = new DecisionTableDefinition(HitPolicy.FIRST, List.of(), Map.of());
        assertThatThrownBy(() -> RuleContractValidator.validateAndNormalize(emptyTable, null))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("field")
            .isEqualTo("contract");

        // Operador incompatível (CT-04)
        DecisionRule invalidOp = new DecisionRule(
            "r1", 0, 0, null, true,
            List.of(new RuleCondition("clienteVip", ConditionOperator.GREATER_THAN, true)),
            Map.of("aprovado", true)
        );
        assertThatThrownBy(() -> RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(HitPolicy.FIRST, List.of(invalidOp), Map.of()),
            SAMPLE_CONTRACT
        ))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code")
            .isEqualTo(InvalidRuleDefinitionException.CODE_INVALID_OPERATOR_FOR_TYPE);

        // Valores de condição inválidos (CT-05)
        assertInvalidCondition("idade", ConditionOperator.EQUALS, "abc");
        assertInvalidCondition("idade", ConditionOperator.EQUALS, Double.NaN);
        assertInvalidCondition("idade", ConditionOperator.EQUALS, Double.POSITIVE_INFINITY);
        assertInvalidCondition("idade", ConditionOperator.EQUALS, Float.NaN);
        assertInvalidCondition("idade", ConditionOperator.EQUALS, Float.NEGATIVE_INFINITY);
        assertInvalidCondition("uf", ConditionOperator.EQUALS, 123);
        assertInvalidCondition("clienteVip", ConditionOperator.EQUALS, "true");
        assertInvalidCondition("uf", ConditionOperator.IN, List.of());
        assertInvalidCondition("uf", ConditionOperator.IN, "SP");
        assertInvalidCondition("tags", ConditionOperator.CONTAINS, List.of("A"));
        assertInvalidCondition("tags", ConditionOperator.EQUALS, "OURO");
        assertInvalidCondition("tags", ConditionOperator.EQUALS, List.of("OURO", 123));

        // Limite de 100 itens em IN (CT-08)
        List<String> in100 = new ArrayList<>(100);
        for (int i = 0; i < 100; i++) {
            in100.add("UF-" + i);
        }
        DecisionRule ruleIn100 = new DecisionRule(
            "r100", 0, 0, null, true,
            List.of(new RuleCondition("uf", ConditionOperator.IN, in100)),
            Map.of("aprovado", true)
        );
        DecisionTableDefinition valid100 = RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(HitPolicy.FIRST, List.of(ruleIn100), Map.of()),
            SAMPLE_CONTRACT
        );
        assertThat((List<?>) valid100.rules().get(0).conditions().get(0).value()).hasSize(100);

        List<String> in101 = new ArrayList<>(in100);
        in101.add("UF-100");
        assertInvalidCondition("uf", ConditionOperator.IN, in101);

        // Valor de saída incompatível (CT-05)
        DecisionRule badOutType = new DecisionRule(
            "r-out", 0, 0, null, true,
            List.of(),
            Map.of("aprovado", 123)
        );
        assertThatThrownBy(() -> RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(HitPolicy.FIRST, List.of(badOutType), Map.of()),
            SAMPLE_CONTRACT
        ))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code", "field")
            .containsExactly(InvalidRuleDefinitionException.CODE_INVALID_OUTPUT_VALUE, "rules.outputs.aprovado");
    }

    private void assertInvalidCondition(String field, ConditionOperator operator, Object value) {
        DecisionRule rule = new DecisionRule(
            "r1", 0, 0, null, true,
            List.of(new RuleCondition(field, operator, value)),
            Map.of("aprovado", true)
        );
        DecisionTableDefinition table = new DecisionTableDefinition(HitPolicy.FIRST, List.of(rule), Map.of());
        assertThatThrownBy(() -> RuleContractValidator.validateAndNormalize(table, SAMPLE_CONTRACT))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code")
            .isEqualTo(InvalidRuleDefinitionException.CODE_INVALID_CONDITION_VALUE);
    }
}
