package com.plataformadecisao.core.evaluation;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import com.plataformadecisao.core.rule.RuleContractValidator;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DecisionTableEvaluatorTest {

    private static final EngineContract CONTRACT = new EngineContract(
        List.of(
            new InputFieldDefinition("idade", FieldType.NUMBER, true, null),
            new InputFieldDefinition("rendaMensal", FieldType.NUMBER, true, null),
            new InputFieldDefinition("uf", FieldType.STRING, true, null),
            new InputFieldDefinition("clienteVip", FieldType.BOOLEAN, false, null),
            new InputFieldDefinition("tags", FieldType.LIST, false, null)
        ),
        List.of(
            new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, null),
            new OutputFieldDefinition("motivo", FieldType.STRING, null)
        )
    );

    private final DecisionTableEvaluator evaluator = new DecisionTableEvaluator();

    @Test
    void deveAvaliarTodosOperadoresDeStringNumberBooleanEListComComparacaoBigDecimal() {
        DecisionTableDefinition rawTable = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule(
                    "regra-completa",
                    0,
                    100,
                    "Todas as tipagens",
                    true,
                    List.of(
                        new RuleCondition("idade", ConditionOperator.GREATER_THAN, 18),
                        new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 21),
                        new RuleCondition("idade", ConditionOperator.LESS_THAN, 65),
                        new RuleCondition("idade", ConditionOperator.LESS_OR_EQUAL, 28),
                        new RuleCondition("rendaMensal", ConditionOperator.EQUALS, new BigDecimal("3000.5")),
                        new RuleCondition("rendaMensal", ConditionOperator.NOT_EQUALS, new BigDecimal("2000.0")),
                        new RuleCondition("rendaMensal", ConditionOperator.IN, List.of(1000, new BigDecimal("3000.50"))),
                        new RuleCondition("uf", ConditionOperator.EQUALS, "SP"),
                        new RuleCondition("uf", ConditionOperator.NOT_EQUALS, "RJ"),
                        new RuleCondition("uf", ConditionOperator.CONTAINS, "S"),
                        new RuleCondition("uf", ConditionOperator.IN, List.of("SP", "MG")),
                        new RuleCondition("clienteVip", ConditionOperator.EQUALS, true),
                        new RuleCondition("clienteVip", ConditionOperator.NOT_EQUALS, false),
                        new RuleCondition("tags", ConditionOperator.CONTAINS, "OURO"),
                        new RuleCondition("tags", ConditionOperator.EQUALS, List.of("OURO", "DIAMANTE")),
                        new RuleCondition("tags", ConditionOperator.NOT_EQUALS, List.of("PRATA"))
                    ),
                    Map.of("aprovado", true, "motivo", "APROVADO")
                )
            ),
            Map.of("aprovado", false, "motivo", "DEFAULT")
        );

        DecisionTableDefinition table = RuleContractValidator.validateAndNormalize(rawTable, CONTRACT);
        EvaluationResult result = evaluator.evaluate(
            table,
            CONTRACT,
            Map.of(
                "idade", 28,
                "rendaMensal", new BigDecimal("3000.50"),
                "uf", "SP",
                "clienteVip", true,
                "tags", List.of("OURO", "DIAMANTE")
            )
        );

        assertThat(result.matched()).isTrue();
        assertThat(result.fallbackApplied()).isFalse();
        assertThat(result.appliedRuleId()).isEqualTo("regra-completa");
        assertThat(result.appliedRuleDescription()).isEqualTo("Todas as tipagens");
        assertThat(result.output()).containsEntry("aprovado", true).containsEntry("motivo", "APROVADO");
        assertThat(result.evaluatedRules()).singleElement().satisfies(trace -> {
            assertThat(trace.status()).isEqualTo(RuleEvaluationStatus.MATCHED);
            assertThat(trace.conditionResults()).hasSize(16);
            assertThat(trace.conditionResults()).allMatch(ConditionEvaluationTrace::satisfied);
        });
    }

    @Test
    void rn004_deveAvaliarCampoOpcionalAusenteComoFalseInclusiveNotEqualsERegistrarTraceAndCompleto() {
        DecisionTableDefinition table = RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(
                HitPolicy.PRIORITY,
                List.of(
                    new DecisionRule(
                        "regra-and",
                        0,
                        10,
                        null,
                        true,
                        List.of(
                            new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18),
                            new RuleCondition("clienteVip", ConditionOperator.NOT_EQUALS, true)
                        ),
                        Map.of("aprovado", true)
                    )
                ),
                Map.of("aprovado", false, "motivo", "SEM_MATCH")
            ),
            CONTRACT
        );

        EvaluationResult result = evaluator.evaluate(
            table,
            CONTRACT,
            Map.of("idade", 25, "rendaMensal", 5000, "uf", "MG")
        );

        assertThat(result.matched()).isFalse();
        assertThat(result.output()).containsEntry("aprovado", false).containsEntry("motivo", "SEM_MATCH");
        assertThat(result.evaluatedRules().getFirst().status()).isEqualTo(RuleEvaluationStatus.NOT_MATCHED);
        assertThat(result.evaluatedRules().getFirst().conditionResults())
            .extracting(ConditionEvaluationTrace::satisfied)
            .containsExactly(true, false);
    }

    @Test
    void rn005_deveRespeitarHitPolicyFirstPriorityDesempatePorOrdemERegrasDesabilitadas() {
        DecisionTableDefinition baseRules = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 10, null, false, List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18)), Map.of("motivo", "R1")),
                new DecisionRule("r2", 1, 100, null, true, List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18)), Map.of("motivo", "R2")),
                new DecisionRule("r3", 2, 100, null, true, List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18)), Map.of("motivo", "R3")),
                new DecisionRule("fallback", 3, 1, null, true, List.of(), Map.of("motivo", "FALLBACK"))
            ),
            Map.of()
        );
        DecisionTableDefinition firstTable = RuleContractValidator.validateAndNormalize(baseRules, CONTRACT);
        Map<String, Object> input = Map.of("idade", 30, "rendaMensal", 4000, "uf", "SP");

        EvaluationResult firstResult = evaluator.evaluate(firstTable, CONTRACT, input);
        assertThat(firstResult.appliedRuleId()).isEqualTo("r2");
        assertThat(firstResult.evaluatedRules())
            .extracting(RuleEvaluationTrace::status)
            .containsExactly(
                RuleEvaluationStatus.SKIPPED_DISABLED,
                RuleEvaluationStatus.MATCHED,
                RuleEvaluationStatus.SKIPPED_AFTER_FIRST,
                RuleEvaluationStatus.SKIPPED_AFTER_FIRST
            );

        DecisionTableDefinition priorityTable = RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(
                HitPolicy.PRIORITY,
                List.of(
                    new DecisionRule("r1", 0, 50, null, true, List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18)), Map.of("motivo", "R1")),
                    new DecisionRule("fallback", 1, 999, null, true, List.of(), Map.of("motivo", "FALLBACK")),
                    new DecisionRule("r2", 2, 100, null, true, List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18)), Map.of("motivo", "R2")),
                    new DecisionRule("r3", 3, 100, null, true, List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18)), Map.of("motivo", "R3"))
                ),
                Map.of()
            ),
            CONTRACT
        );

        EvaluationResult priorityResult = evaluator.evaluate(priorityTable, CONTRACT, input);
        assertThat(priorityResult.appliedRuleId()).isEqualTo("r2");
        assertThat(priorityResult.fallbackApplied()).isFalse();
        assertThat(priorityResult.evaluatedRules())
            .extracting(RuleEvaluationTrace::status)
            .containsExactly(
                RuleEvaluationStatus.MATCHED,
                RuleEvaluationStatus.NOT_MATCHED,
                RuleEvaluationStatus.MATCHED,
                RuleEvaluationStatus.MATCHED
            );
    }

    @Test
    void deveAcionarFallbackQuandoNenhumaCondicionalCasarERetornarDefaultQuandoTabelaSemFallbackOuVazia() {
        DecisionTableDefinition withFallback = RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(
                HitPolicy.PRIORITY,
                List.of(
                    new DecisionRule("r1", 0, 100, null, true, List.of(new RuleCondition("idade", ConditionOperator.GREATER_THAN, 90)), Map.of("aprovado", true)),
                    new DecisionRule("fallback", 1, 0, "Padrao", true, List.of(), Map.of("aprovado", false, "motivo", "FALLBACK"))
                ),
                Map.of("aprovado", false, "motivo", "DEFAULT")
            ),
            CONTRACT
        );

        Map<String, Object> input = Map.of("idade", 25, "rendaMensal", 3000, "uf", "RJ");
        EvaluationResult fallbackResult = evaluator.evaluate(withFallback, CONTRACT, input);

        assertThat(fallbackResult.matched()).isTrue();
        assertThat(fallbackResult.fallbackApplied()).isTrue();
        assertThat(fallbackResult.appliedRuleId()).isEqualTo("fallback");
        assertThat(fallbackResult.appliedRuleDescription()).isEqualTo("Padrao");
        assertThat(fallbackResult.output()).containsEntry("motivo", "FALLBACK");

        // Fallback desabilitado + defaultOutput -> RN-009
        DecisionTableDefinition emptyOrDisabled = RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(
                HitPolicy.FIRST,
                List.of(
                    new DecisionRule("fallback", 0, 0, null, false, List.of(), Map.of("aprovado", false))
                ),
                Map.of("aprovado", false, "motivo", "SEM_REGRA")
            ),
            CONTRACT
        );

        EvaluationResult noMatchResult = evaluator.evaluate(emptyOrDisabled, CONTRACT, input);
        assertThat(noMatchResult.matched()).isFalse();
        assertThat(noMatchResult.fallbackApplied()).isFalse();
        assertThat(noMatchResult.appliedRuleId()).isNull();
        assertThat(noMatchResult.output()).containsEntry("motivo", "SEM_REGRA");
    }

    @Test
    void deveAvaliarFalhasNosOperadoresDeStringListENumber() {
        DecisionTableDefinition table = RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(
                HitPolicy.PRIORITY,
                List.of(
                    new DecisionRule(
                        "r-falha-op",
                        0,
                        10,
                        null,
                        true,
                        List.of(
                            new RuleCondition("uf", ConditionOperator.CONTAINS, "ZZ"),
                            new RuleCondition("uf", ConditionOperator.IN, List.of("BA", "CE")),
                            new RuleCondition("rendaMensal", ConditionOperator.GREATER_THAN, 10000),
                            new RuleCondition("rendaMensal", ConditionOperator.IN, List.of(10, 20)),
                            new RuleCondition("tags", ConditionOperator.EQUALS, List.of("A", "B")),
                            new RuleCondition("tags", ConditionOperator.CONTAINS, "INEXISTENTE")
                        ),
                        Map.of("aprovado", false)
                    )
                ),
                Map.of()
            ),
            CONTRACT
        );

        EvaluationResult result = evaluator.evaluate(
            table,
            CONTRACT,
            Map.of("idade", 25, "rendaMensal", 3000, "uf", "SP", "tags", List.of("A"))
        );

        assertThat(result.matched()).isFalse();
        assertThat(result.evaluatedRules().getFirst().conditionResults())
            .extracting(ConditionEvaluationTrace::satisfied)
            .containsOnly(false);

        // Valida equivalência numérica BigDecimal em listas (CONTAINS e EQUALS com escalas diferentes)
        DecisionTableDefinition listNumTable = RuleContractValidator.validateAndNormalize(
            new DecisionTableDefinition(
                HitPolicy.FIRST,
                List.of(
                    new DecisionRule(
                        "r-lista-num",
                        0,
                        10,
                        null,
                        true,
                        List.of(
                            new RuleCondition("tags", ConditionOperator.CONTAINS, new BigDecimal("100.00")),
                            new RuleCondition("tags", ConditionOperator.EQUALS, List.of(100, 200))
                        ),
                        Map.of("aprovado", true)
                    )
                ),
                Map.of()
            ),
            CONTRACT
        );
        EvaluationResult listNumResult = evaluator.evaluate(
            listNumTable,
            CONTRACT,
            Map.of("idade", 25, "rendaMensal", 3000, "uf", "SP", "tags", List.of(new BigDecimal("100.00"), 200))
        );
        assertThat(listNumResult.matched()).isTrue();
    }
}
