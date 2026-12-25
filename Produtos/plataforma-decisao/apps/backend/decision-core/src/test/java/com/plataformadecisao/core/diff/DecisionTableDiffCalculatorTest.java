package com.plataformadecisao.core.diff;

import static org.assertj.core.api.Assertions.assertThat;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DecisionTableDiffCalculatorTest {

    private static EngineContract baseContract() {
        return new EngineContract(
            List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "Score")),
            List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Status"))
        );
    }

    @Test
    void deveRetornarSemDiferencasQuandoValoresDecimaisForemEquivalentes() {
        EngineContract c = baseContract();
        DecisionTableDefinition t1 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 10, "Regra", true,
                List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("700"))),
                Map.of("aprovado", true))),
            Map.of("aprovado", false)
        );
        DecisionTableDefinition t2 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 10, "Regra", true,
                List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("700.00"))),
                Map.of("aprovado", true))),
            Map.of("aprovado", false)
        );

        VersionDiffResult result = DecisionTableDiffCalculator.compare(c, t1, c, t2);

        assertThat(result.hasDifferences()).isFalse();
        assertThat(result.hitPolicyChanged()).isFalse();
        assertThat(result.defaultOutputChanged()).isFalse();
        assertThat(result.ruleDiffs()).singleElement()
            .satisfies(rd -> assertThat(rd.changeType()).isEqualTo(DiffChangeType.UNCHANGED));
    }

    @Test
    void deveClassificarAdicoesRemocoesEModificacoesDeContratoERegras() {
        EngineContract before = baseContract();
        EngineContract after = new EngineContract(
            List.of(
                new InputFieldDefinition("score", FieldType.NUMBER, false, "Score opcional"),
                new InputFieldDefinition("vip", FieldType.BOOLEAN, false, "VIP")
            ),
            List.of(
                new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Status"),
                new OutputFieldDefinition("motivo", FieldType.STRING, "Motivo")
            )
        );

        DecisionTableDefinition t1 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 10, "A", true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 700)),
                    Map.of("aprovado", true)),
                new DecisionRule("r2", 1, 5, "B", true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_THAN, 500)),
                    Map.of("aprovado", false))
            ),
            Map.of("aprovado", false)
        );
        DecisionTableDefinition t2 = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule("r1", 1, 20, "A ajustada", false,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 650)),
                    Map.of("aprovado", true, "motivo", "OK")),
                new DecisionRule("r3", 0, 50, "VIP", true,
                    List.of(new RuleCondition("vip", ConditionOperator.EQUALS, true)),
                    Map.of("aprovado", true))
            ),
            Map.of("aprovado", false, "motivo", "DEFAULT")
        );

        VersionDiffResult result = DecisionTableDiffCalculator.compare(before, t1, after, t2);

        assertThat(result.hasDifferences()).isTrue();
        assertThat(result.hitPolicyChanged()).isTrue();
        assertThat(result.beforeHitPolicy()).isEqualTo(HitPolicy.FIRST);
        assertThat(result.afterHitPolicy()).isEqualTo(HitPolicy.PRIORITY);
        assertThat(result.defaultOutputChanged()).isTrue();
        assertThat(result.beforeDefaultOutput()).containsEntry("aprovado", false);
        assertThat(result.afterDefaultOutput()).containsEntry("motivo", "DEFAULT");
        assertThat(result.contractDiffs()).extracting(ContractFieldDiff::fieldName, ContractFieldDiff::changeType)
            .contains(
                org.assertj.core.groups.Tuple.tuple("score", DiffChangeType.MODIFIED),
                org.assertj.core.groups.Tuple.tuple("vip", DiffChangeType.ADDED),
                org.assertj.core.groups.Tuple.tuple("motivo", DiffChangeType.ADDED)
            );
        assertThat(result.contractDiffs()).filteredOn(d -> d.fieldName().equals("score")).singleElement()
            .satisfies(d -> {
                assertThat(d.changedAttributes()).containsExactlyInAnyOrder("required", "description");
                assertThat(d.beforeSummary()).isEqualTo("NUMBER (obrigatório)");
                assertThat(d.afterSummary()).isEqualTo("NUMBER (opcional)");
            });
        assertThat(result.ruleDiffs()).extracting(RuleRowDiff::ruleId, RuleRowDiff::changeType)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("r1", DiffChangeType.MODIFIED),
                org.assertj.core.groups.Tuple.tuple("r2", DiffChangeType.REMOVED),
                org.assertj.core.groups.Tuple.tuple("r3", DiffChangeType.ADDED)
            );
        RuleRowDiff r1 = result.ruleDiffs().stream().filter(r -> r.ruleId().equals("r1")).findFirst().orElseThrow();
        assertThat(r1.changedAttributes()).containsExactlyInAnyOrder("order", "priority", "enabled", "description", "conditions", "outputs");
        assertThat(r1.beforeRule()).isNotNull();
        assertThat(r1.afterRule()).isNotNull();
    }

    @Test
    void deveDetectarRemocaoDeCampoNoContratoEAlteracaoEmLista() {
        EngineContract before = new EngineContract(
            List.of(
                new InputFieldDefinition("score", FieldType.NUMBER, true, null),
                new InputFieldDefinition("uf", FieldType.STRING, false, null)
            ),
            List.of(new OutputFieldDefinition("tier", FieldType.STRING, null))
        );
        EngineContract after = new EngineContract(
            List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, null)),
            List.of(new OutputFieldDefinition("tier", FieldType.NUMBER, "Alterado"))
        );

        DecisionTableDefinition t1 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 1, null, true,
                List.of(new RuleCondition("uf", ConditionOperator.IN, List.of("SP", "RJ"))),
                Map.of("tier", "A"))),
            Map.of()
        );
        DecisionTableDefinition t2 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 1, null, true,
                List.of(new RuleCondition("uf", ConditionOperator.IN, List.of("SP", "MG"))),
                Map.of("tier", "A"))),
            Map.of()
        );

        VersionDiffResult result = DecisionTableDiffCalculator.compare(before, t1, after, t2);
        assertThat(result.contractDiffs()).extracting(ContractFieldDiff::fieldName, ContractFieldDiff::changeType)
            .contains(
                org.assertj.core.groups.Tuple.tuple("uf", DiffChangeType.REMOVED),
                org.assertj.core.groups.Tuple.tuple("tier", DiffChangeType.MODIFIED)
            );
        assertThat(result.contractDiffs()).filteredOn(d -> d.fieldName().equals("tier")).singleElement()
            .satisfies(d -> assertThat(d.changedAttributes()).containsExactlyInAnyOrder("type", "description"));
        assertThat(result.contractDiffs()).filteredOn(d -> d.fieldName().equals("uf")).singleElement()
            .satisfies(d -> assertThat(d.changedAttributes()).containsExactly("removed"));
        assertThat(result.ruleDiffs()).singleElement()
            .satisfies(rd -> assertThat(rd.changedAttributes()).containsExactly("conditions"));
    }

    @Test
    void deveDetectarDiferencasEmTamanhoDeCondicoesEChavesDeMapas() {
        EngineContract c = baseContract();
        DecisionTableDefinition t1 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 1, null, true,
                List.of(new RuleCondition("score", ConditionOperator.GREATER_THAN, 100)),
                Map.of("aprovado", true))),
            Map.of("aprovado", false)
        );
        DecisionTableDefinition t2 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 1, null, true,
                List.of(
                    new RuleCondition("score", ConditionOperator.GREATER_THAN, 100),
                    new RuleCondition("score", ConditionOperator.LESS_THAN, 900)
                ),
                Map.of("aprovado", false))),
            Map.of()
        );

        VersionDiffResult result = DecisionTableDiffCalculator.compare(c, t1, c, t2);
        assertThat(result.hasDifferences()).isTrue();
        assertThat(result.defaultOutputChanged()).isTrue();
        assertThat(result.ruleDiffs().getFirst().changedAttributes()).containsExactlyInAnyOrder("conditions", "outputs");
        assertThat(DecisionTableDiffCalculator.mapsEqual(Map.of("a", 1), Map.of("b", 1))).isFalse();
        assertThat(DecisionTableDiffCalculator.mapsEqual(Map.of("a", 1), Map.of("a", 1, "b", 2))).isFalse();
        assertThat(result.contractDiffs()).anySatisfy(cd -> {
            assertThat(cd.fieldName()).isEqualTo("score");
            assertThat(cd.beforeSummary()).isEqualTo("NUMBER (obrigatório)");
            assertThat(cd.afterSummary()).isEqualTo("NUMBER (obrigatório)");
        });

        VersionDiffResult nullsSafe = new VersionDiffResult(false, false, HitPolicy.FIRST, HitPolicy.FIRST, false, null, null, null, null);
        assertThat(nullsSafe.beforeDefaultOutput()).isEmpty();
        assertThat(nullsSafe.afterDefaultOutput()).isEmpty();
        assertThat(nullsSafe.contractDiffs()).isEmpty();
        assertThat(nullsSafe.ruleDiffs()).isEmpty();
    }

    @Test
    void deveDetectarAlteracaoDeOperadorEListaComTamanhosDiferentes() {
        EngineContract c = new EngineContract(
            List.of(new InputFieldDefinition("uf", FieldType.STRING, false, "UF")),
            List.of(new OutputFieldDefinition("tier", FieldType.STRING, "Tier"))
        );
        DecisionTableDefinition t1 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 1, "Desc", true,
                List.of(new RuleCondition("uf", ConditionOperator.IN, List.of("SP", "RJ"))),
                Map.of("tier", "A"))),
            Map.of()
        );
        DecisionTableDefinition t2 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 1, "Desc", true,
                List.of(new RuleCondition("uf", ConditionOperator.IN, List.of("SP"))),
                Map.of("tier", "A"))),
            Map.of()
        );
        DecisionTableDefinition t3 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 1, "Desc", true,
                List.of(new RuleCondition("uf", ConditionOperator.EQUALS, "SP")),
                Map.of("tier", "A"))),
            Map.of()
        );
        DecisionTableDefinition t4 = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 1, "Desc", true,
                List.of(new RuleCondition("uf", ConditionOperator.CONTAINS, "S")),
                Map.of("tier", "A"))),
            Map.of()
        );

        assertThat(DecisionTableDiffCalculator.compare(c, t1, c, t2).hasDifferences()).isTrue();
        assertThat(DecisionTableDiffCalculator.compare(c, t3, c, t4).hasDifferences()).isTrue();
        assertThat(DecisionTableDiffCalculator.compare(c, t1, c, t1).hasDifferences()).isFalse();
        assertThat(DecisionTableDiffCalculator.compare(c, t1, c, t1).contractDiffs())
            .allMatch(cd -> cd.changeType() == DiffChangeType.UNCHANGED && "STRING (opcional)".equals(cd.beforeSummary()) || "STRING".equals(cd.beforeSummary()));
    }
}
