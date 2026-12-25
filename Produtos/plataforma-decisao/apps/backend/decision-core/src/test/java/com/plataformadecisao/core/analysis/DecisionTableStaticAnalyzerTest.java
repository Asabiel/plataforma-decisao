package com.plataformadecisao.core.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DecisionTableStaticAnalyzerTest {

    private static final Instant NOW = Instant.parse("2026-12-24T21:00:00Z");

    private static EngineContract contract() {
        return new EngineContract(
            List.of(
                new InputFieldDefinition("score", FieldType.NUMBER, true, "Score"),
                new InputFieldDefinition("ativo", FieldType.BOOLEAN, true, "Ativo"),
                new InputFieldDefinition("uf", FieldType.STRING, false, "UF")
            ),
            List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "Decisão"))
        );
    }

    @Test
    void deveValidarInvariantesDeModelosDeAnalise() {
        assertThatThrownBy(() -> new RuleAnalysisFinding(AnalysisFindingType.GAP, AnalysisSeverity.ERROR, null, null, " ", null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StaticAnalysisSummary(-1, 0, NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StaticAnalysisSummary(0, -1, NOW))
            .isInstanceOf(IllegalArgumentException.class);

        StaticAnalysisReport empty = StaticAnalysisReport.of("NATIVE", null, NOW, null, null);
        assertThat(empty.errorCount()).isZero();
        assertThat(empty.warningCount()).isZero();
        assertThat(empty.hasErrors()).isFalse();
        assertThat(empty.findings()).isEmpty();
        assertThat(empty.limitedFields()).isEmpty();
        assertThat(empty.toSummary()).isEqualTo(new StaticAnalysisSummary(0, 0, NOW));
    }

    @Test
    void deveDetectarGapNumericoSemFallback() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_THAN, new BigDecimal("600"))),
                    Map.of("decisao", "NEGADO")),
                new DecisionRule("r2", 1, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("700"))),
                    Map.of("decisao", "APROVADO"))
            ),
            Map.of()
        );

        StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(contract(), table, 1, NOW);

        assertThat(report.hasErrors()).isTrue();
        assertThat(report.errorCount()).isEqualTo(1);
        assertThat(report.findings()).anyMatch(f ->
            f.findingType() == AnalysisFindingType.GAP
                && f.severity() == AnalysisSeverity.ERROR
                && "score".equals(f.fieldName())
                && f.message().contains("[600, 700)")
        );
    }

    @Test
    void deveNaoAcusarGapQuandoFaixasForemContiguasOuComFallback() {
        DecisionTableDefinition tableContiguous = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_THAN, 600)),
                    Map.of("decisao", "NEGADO")),
                new DecisionRule("r2", 1, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 600)),
                    Map.of("decisao", "APROVADO"))
            ),
            Map.of()
        );

        StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(contract(), tableContiguous, 1, NOW);
        assertThat(report.findings()).noneMatch(f -> f.findingType() == AnalysisFindingType.GAP);

        DecisionTableDefinition tablePointClosed = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 600)),
                    Map.of("decisao", "NEGADO")),
                new DecisionRule("r2", 1, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_THAN, 600)),
                    Map.of("decisao", "APROVADO"))
            ),
            Map.of()
        );
        assertThat(DecisionTableStaticAnalyzer.analyze(contract(), tablePointClosed, 1, NOW).findings())
            .noneMatch(f -> f.findingType() == AnalysisFindingType.GAP);

        DecisionTableDefinition tableWithOpenHole = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_THAN, 600)),
                    Map.of("decisao", "NEGADO")),
                new DecisionRule("r2", 1, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_THAN, 600)),
                    Map.of("decisao", "APROVADO"))
            ),
            Map.of()
        );
        assertThat(DecisionTableStaticAnalyzer.analyze(contract(), tableWithOpenHole, 1, NOW).findings())
            .anyMatch(f -> f.findingType() == AnalysisFindingType.GAP && f.message().contains("[600, 600]"));

        DecisionTableDefinition tableWithFallback = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 700)),
                    Map.of("decisao", "APROVADO")),
                new DecisionRule("fb", 1, 0, null, true, List.of(), Map.of("decisao", "NEGADO"))
            ),
            Map.of()
        );
        StaticAnalysisReport fbReport = DecisionTableStaticAnalyzer.analyze(contract(), tableWithFallback, 2, NOW);
        assertThat(fbReport.hasErrors()).isFalse();
    }

    @Test
    void deveDetectarGapBooleanoCobrirTrueFalseENotEquals() {
        DecisionTableDefinition eqTrue = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 0, null, true,
                List.of(new RuleCondition("ativo", ConditionOperator.EQUALS, true)),
                Map.of("decisao", "OK"))),
            Map.of()
        );
        assertThat(DecisionTableStaticAnalyzer.analyze(contract(), eqTrue, 1, NOW).findings())
            .anyMatch(f -> f.findingType() == AnalysisFindingType.GAP && f.message().contains("false"));

        DecisionTableDefinition eqFalse = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 0, null, true,
                List.of(new RuleCondition("ativo", ConditionOperator.EQUALS, false)),
                Map.of("decisao", "OK"))),
            Map.of()
        );
        assertThat(DecisionTableStaticAnalyzer.analyze(contract(), eqFalse, 1, NOW).findings())
            .anyMatch(f -> f.findingType() == AnalysisFindingType.GAP && f.message().contains("true"));

        DecisionTableDefinition coveredNotEq = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 0, null, true,
                    List.of(new RuleCondition("ativo", ConditionOperator.NOT_EQUALS, true)),
                    Map.of("decisao", "NO")),
                new DecisionRule("r2", 1, 0, null, true,
                    List.of(new RuleCondition("ativo", ConditionOperator.NOT_EQUALS, false)),
                    Map.of("decisao", "YES"))
            ),
            Map.of()
        );
        assertThat(DecisionTableStaticAnalyzer.analyze(contract(), coveredNotEq, 1, NOW).findings())
            .noneMatch(f -> f.findingType() == AnalysisFindingType.GAP);
    }

    @Test
    void deveDetectarOverlapConflitanteUnreachableERedundancia() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule("r1", 0, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 600)),
                    Map.of("decisao", "APROVADO")),
                new DecisionRule("r2", 1, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 700)),
                    Map.of("decisao", "REVISAO")),
                new DecisionRule("r3", 2, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 650)),
                    Map.of("decisao", "NEGADO")),
                new DecisionRule("r4", 3, 5, null, true,
                    List.of(new RuleCondition("uf", ConditionOperator.IN, List.of("SP", "SP"))),
                    Map.of("decisao", "NEGADO")),
                new DecisionRule("fb", 4, 20, null, true, List.of(), Map.of("decisao", "FALLBACK"))
            ),
            Map.of()
        );

        StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(contract(), table, 1, NOW);

        assertThat(report.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.UNREACHABLE_RULE && "r2".equals(f.targetId()));
        assertThat(report.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && f.severity() == AnalysisSeverity.ERROR && "r3".equals(f.targetId()));
        assertThat(report.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.REDUNDANT_CONDITION && "r4".equals(f.targetId()));
        assertThat(report.findings()).noneMatch(f -> "r1".equals(f.targetId()) && f.findingType() == AnalysisFindingType.UNREACHABLE_RULE);
        assertThat(report.toSummary().errorCount()).isEqualTo(report.errorCount());
    }

    @Test
    void deveTestarOverlapsDePrioridadesDistintasMesmaSaidaEFirsDisjuntoString() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 0, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 500)),
                    Map.of("decisao", "APROVADO")),
                new DecisionRule("r2", 1, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 700)),
                    Map.of("decisao", "REVISAO")),
                new DecisionRule("r3", 2, 10, null, true,
                    List.of(new RuleCondition("uf", ConditionOperator.EQUALS, "SP")),
                    Map.of("decisao", "OK")),
                new DecisionRule("r4", 3, 10, null, true,
                    List.of(new RuleCondition("uf", ConditionOperator.EQUALS, "RJ")),
                    Map.of("decisao", "OK2")),
                new DecisionRule("fb", 4, 0, null, true, List.of(), Map.of("decisao", "FALLBACK"))
            ),
            Map.of()
        );

        StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(contract(), table, 1, NOW);
        assertThat(report.hasErrors()).isFalse();
        assertThat(report.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && f.severity() == AnalysisSeverity.WARNING && "r2".equals(f.targetId()));
        assertThat(report.findings()).noneMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "r4".equals(f.targetId()) && f.message().contains("'r3'"));
    }

    @Test
    void deveNaoAcusarOverlapQuandoIntervalosNumericosOuBooleanosSaoDisjuntos() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule("r1", 0, 10, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 700),
                        new RuleCondition("ativo", ConditionOperator.EQUALS, true)
                    ),
                    Map.of("decisao", "VIP")),
                new DecisionRule("r2", 1, 10, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.LESS_THAN, 700),
                        new RuleCondition("ativo", ConditionOperator.NOT_EQUALS, true)
                    ),
                    Map.of("decisao", "BLOQUEADO")),
                new DecisionRule("r3", 2, 5, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.EQUALS, 500)),
                    Map.of("decisao", "EXATO")),
                new DecisionRule("r4", 3, 5, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.EQUALS, 501)),
                    Map.of("decisao", "EXATO2")),
                new DecisionRule("fb", 4, 0, null, true, List.of(), Map.of("decisao", "PADRAO"))
            ),
            Map.of()
        );

        StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(contract(), table, 1, NOW);
        assertThat(report.findings()).noneMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "r2".equals(f.targetId()));
        assertThat(report.findings()).noneMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "r4".equals(f.targetId()) && f.message().contains("'r3'"));
    }

    @Test
    void deveTestarNumericIntervalDiretamenteELimiteTruncamento() {
        var i1 = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), true, BigDecimal.valueOf(20), false);
        var i2 = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), false, BigDecimal.valueOf(20), false);
        var i3 = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(20), false, BigDecimal.valueOf(30), true);
        var i4 = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(20), true, BigDecimal.valueOf(30), true);
        var unbounded = new DecisionTableStaticAnalyzer.NumericInterval(null, false, null, false);
        var empty = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), false, BigDecimal.valueOf(10), false);

        assertThat(empty.isEmpty()).isTrue();
        assertThat(i1.isEmpty()).isFalse();
        assertThat(i1.contains(i2)).isTrue();
        assertThat(i2.contains(i1)).isFalse();
        assertThat(unbounded.contains(i1)).isTrue();
        assertThat(i1.contains(unbounded)).isFalse();
        assertThat(i1.touchesOrOverlaps(i3)).isFalse();
        assertThat(i1.touchesOrOverlaps(i4)).isTrue();
        assertThat(i1.intersects(i3)).isFalse();
        assertThat(i1.intersects(i2)).isTrue();
        assertThat(i1.mergeUpper(i4).upper()).isEqualByComparingTo(BigDecimal.valueOf(30));
        assertThat(unbounded.compareStart(i1)).isLessThan(0);
        assertThat(i1.compareStart(unbounded)).isGreaterThan(0);
        assertThat(i1.compareStart(i2)).isLessThan(0);

        List<DecisionRule> manyRules = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            manyRules.add(new DecisionRule("r" + i, i, 0, null, true,
                List.of(new RuleCondition("score", ConditionOperator.EQUALS, i)),
                Map.of("decisao", "D" + i)));
        }
        StaticAnalysisReport truncated = DecisionTableStaticAnalyzer.analyze(
            contract(),
            new DecisionTableDefinition(HitPolicy.FIRST, manyRules, Map.of()),
            1,
            NOW
        );
        assertThat(truncated.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.ANALYSIS_TRUNCATED);
    }

    @Test
    void deveDetectarCondicaoRedundanteComEqualsRepetidoELimitedFieldString() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 0, null, true,
                List.of(
                    new RuleCondition("uf", ConditionOperator.EQUALS, "SP"),
                    new RuleCondition("uf", ConditionOperator.EQUALS, "RJ")
                ),
                Map.of("decisao", "OK"))),
            Map.of()
        );

        StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(contract(), table, 1, NOW);
        assertThat(report.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.REDUNDANT_CONDITION);
        assertThat(report.limitedFields()).containsExactly("uf");
    }

    @Test
    void deveDetectarLacunaInferiorESuperiorEmIntervaloNumericoFechadoEAberto() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 0, null, true,
                List.of(
                    new RuleCondition("score", ConditionOperator.GREATER_THAN, 500),
                    new RuleCondition("score", ConditionOperator.LESS_THAN, 800)
                ),
                Map.of("decisao", "MEDIO"))),
            Map.of()
        );

        StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(contract(), table, 1, NOW);

        assertThat(report.findings()).filteredOn(f -> f.findingType() == AnalysisFindingType.GAP)
            .hasSize(2)
            .allMatch(f -> f.message().contains("ou iguais a"));
    }

    @Test
    void deveCobrirRamosDeIntervaloBooleanoSobreposicaoESubsunção() {
        var i10to20Closed = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), true, BigDecimal.valueOf(20), true);
        var i10to15Closed = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), true, BigDecimal.valueOf(15), true);
        var i10to20OpenUpper = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), true, BigDecimal.valueOf(20), false);
        var i25to30 = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(25), true, BigDecimal.valueOf(30), true);
        var iLeftUnbounded = new DecisionTableStaticAnalyzer.NumericInterval(null, false, BigDecimal.valueOf(20), true);
        var iRightUnbounded = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), true, null, false);
        var iUnbounded = new DecisionTableStaticAnalyzer.NumericInterval(null, false, null, false);

        assertThat(i10to20Closed.compareStart(i10to15Closed)).isZero();
        assertThat(iLeftUnbounded.compareStart(iUnbounded)).isZero();
        assertThat(iRightUnbounded.touchesOrOverlaps(i25to30)).isTrue();
        assertThat(i10to20Closed.mergeUpper(i10to15Closed)).isSameAs(i10to20Closed);
        assertThat(i10to20OpenUpper.mergeUpper(i10to20Closed).upperInclusive()).isTrue();
        assertThat(i10to20Closed.mergeUpper(iRightUnbounded).upper()).isNull();
        assertThat(i25to30.intersects(i10to20Closed)).isFalse();
        assertThat(i10to20Closed.intersects(i10to20Closed)).isTrue();
        assertThat(i10to20Closed.contains(i10to20OpenUpper)).isTrue();
        assertThat(i10to20OpenUpper.contains(i10to20Closed)).isFalse();
        assertThat(i10to20Closed.contains(iLeftUnbounded)).isFalse();
        assertThat(iLeftUnbounded.contains(i10to20Closed)).isTrue();
        assertThat(i10to20Closed.contains(iRightUnbounded)).isFalse();
        assertThat(iRightUnbounded.contains(i10to20Closed)).isTrue();
        assertThat(i10to20Closed.contains(i10to15Closed)).isTrue();
        assertThat(i10to15Closed.contains(i10to20Closed)).isFalse();

        // Booleano com overlap verdadeiro (ambas aceitam true) e disjunto (NOT_EQUALS true vs EQUALS true)
        DecisionTableDefinition boolOverlap = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule("b1", 0, 10, null, true,
                    List.of(new RuleCondition("ativo", ConditionOperator.EQUALS, true),
                        new RuleCondition("uf", ConditionOperator.EQUALS, "SP")),
                    Map.of("decisao", "A")),
                new DecisionRule("b2", 1, 10, null, true,
                    List.of(new RuleCondition("ativo", ConditionOperator.NOT_EQUALS, false)),
                    Map.of("decisao", "B")),
                new DecisionRule("b3", 2, 10, null, true,
                    List.of(new RuleCondition("ativo", ConditionOperator.NOT_EQUALS, true)),
                    Map.of("decisao", "C")),
                new DecisionRule("b4", 3, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 100),
                        new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 200)),
                    Map.of("decisao", "D")),
                new DecisionRule("b5", 4, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 150),
                        new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 250)),
                    Map.of("decisao", "D"))
            ),
            Map.of()
        );
        StaticAnalysisReport rep = DecisionTableStaticAnalyzer.analyze(contract(), boolOverlap, 1, NOW);
        assertThat(rep.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "b2".equals(f.targetId()) && f.severity() == AnalysisSeverity.ERROR);
        assertThat(rep.findings()).noneMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "b3".equals(f.targetId()) && f.message().contains("'b1'"));
        assertThat(rep.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "b5".equals(f.targetId()) && f.severity() == AnalysisSeverity.WARNING);

        // Exatamente 141 regras -> 141*140/2 = 9870 <= 10000 (não trunca); 142 -> 10011 > 10000 (trunca)
        List<DecisionRule> rules142 = new ArrayList<>();
        for (int i = 0; i < 142; i++) {
            rules142.add(new DecisionRule("t" + i, i, 0, null, true,
                List.of(new RuleCondition("score", ConditionOperator.EQUALS, i)),
                Map.of("decisao", "OK")));
        }
        assertThat(DecisionTableStaticAnalyzer.analyze(contract(), new DecisionTableDefinition(HitPolicy.FIRST, rules142, Map.of()), 1, NOW).findings())
            .anyMatch(f -> f.findingType() == AnalysisFindingType.ANALYSIS_TRUNCATED);
    }

    @Test
    void deveCobrirCombinacoesDeOperadoresNumericosInNumericoStringOverlapEPrioridade() {
        DecisionTableDefinition numericCombos = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule("n1", 5, 50, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.GREATER_THAN, 100),
                        new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 200),
                        new RuleCondition("score", ConditionOperator.LESS_THAN, 500),
                        new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 400)
                    ),
                    Map.of("decisao", "A")),
                new DecisionRule("n2", 0, 10, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 200),
                        new RuleCondition("score", ConditionOperator.GREATER_THAN, 200),
                        new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 400),
                        new RuleCondition("score", ConditionOperator.LESS_THAN, 400)
                    ),
                    Map.of("decisao", "B")),
                new DecisionRule("n3", 1, 10, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.EQUALS, 300),
                        new RuleCondition("score", ConditionOperator.GREATER_THAN, 200),
                        new RuleCondition("score", ConditionOperator.LESS_THAN, 400)
                    ),
                    Map.of("decisao", "C")),
                new DecisionRule("n4", 2, 10, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.GREATER_THAN, 500),
                        new RuleCondition("score", ConditionOperator.LESS_THAN, 400)
                    ),
                    Map.of("decisao", "IMPOSSIVEL")),
                new DecisionRule("n5", 3, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.NOT_EQUALS, 999)),
                    Map.of("decisao", "NEQ")),
                new DecisionRule("n6", 4, 10, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.IN, List.of(10, new BigDecimal("10.00")))),
                    Map.of("decisao", "DUP")),
                new DecisionRule("s1", 6, 10, null, true,
                    List.of(new RuleCondition("uf", ConditionOperator.EQUALS, "SP")),
                    Map.of("decisao", "SP1")),
                new DecisionRule("s2", 7, 10, null, true,
                    List.of(new RuleCondition("uf", ConditionOperator.EQUALS, "SP")),
                    Map.of("decisao", "SP2")),
                new DecisionRule("s3", 8, 10, null, true,
                    List.of(new RuleCondition("uf", ConditionOperator.CONTAINS, "S")),
                    Map.of("decisao", "CONTAINS_S")),
                new DecisionRule("fb", 9, 0, null, true, List.of(), Map.of("decisao", "FB"))
            ),
            Map.of()
        );

        StaticAnalysisReport rep = DecisionTableStaticAnalyzer.analyze(contract(), numericCombos, 1, NOW);

        assertThat(rep.warningCount()).isGreaterThanOrEqualTo(1);
        assertThat(rep.errorCount()).isGreaterThanOrEqualTo(1);
        assertThat(rep.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.REDUNDANT_CONDITION && "n6".equals(f.targetId()));
        assertThat(rep.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.UNREACHABLE_RULE && "n2".equals(f.targetId()));
        assertThat(rep.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.UNREACHABLE_RULE && "n3".equals(f.targetId()));
        assertThat(rep.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.UNREACHABLE_RULE && "s2".equals(f.targetId()));
        assertThat(rep.findings()).anyMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "s3".equals(f.targetId()));
    }

    @Test
    void deveOrdenarIntervalosNumericosEVerificarSobreposicaoEmCamposDisjuntos() {
        // Regras fora de ordem para matar remoção de sort() em checkNumericGaps
        DecisionTableDefinition unsorted = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("hi", 0, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 700)),
                    Map.of("decisao", "HI")),
                new DecisionRule("mid", 1, 0, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 600),
                        new RuleCondition("score", ConditionOperator.LESS_THAN, 700)
                    ),
                    Map.of("decisao", "MID")),
                new DecisionRule("lo", 2, 0, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_THAN, 600)),
                    Map.of("decisao", "LO"))
            ),
            Map.of()
        );
        assertThat(DecisionTableStaticAnalyzer.analyze(contract(), unsorted, 1, NOW).findings())
            .noneMatch(f -> f.findingType() == AnalysisFindingType.GAP);

        // Disjunção em uf + ordem EQUALS após GREATER_THAN/LESS_THAN + pontos abertos/fechados
        DecisionTableDefinition disjointAndEq = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule("d1", 0, 10, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.GREATER_THAN, 100),
                        new RuleCondition("score", ConditionOperator.EQUALS, 200),
                        new RuleCondition("uf", ConditionOperator.EQUALS, "SP")
                    ),
                    Map.of("decisao", "A")),
                new DecisionRule("d2", 1, 10, null, true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.LESS_THAN, 300),
                        new RuleCondition("score", ConditionOperator.EQUALS, 200),
                        new RuleCondition("uf", ConditionOperator.EQUALS, "RJ")
                    ),
                    Map.of("decisao", "B")),
                new DecisionRule("d3", 2, 5, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_THAN, 20)),
                    Map.of("decisao", "C")),
                new DecisionRule("d4", 3, 5, null, true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 20)),
                    Map.of("decisao", "D")),
                new DecisionRule("fb", 4, 0, null, true, List.of(), Map.of("decisao", "FB"))
            ),
            Map.of()
        );
        StaticAnalysisReport rep = DecisionTableStaticAnalyzer.analyze(contract(), disjointAndEq, 1, NOW);
        assertThat(rep.findings()).noneMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "d2".equals(f.targetId()));
        assertThat(rep.findings()).noneMatch(f -> f.findingType() == AnalysisFindingType.OVERLAP && "d4".equals(f.targetId()) && f.message().contains("'d3'"));

        var openAt20 = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), true, BigDecimal.valueOf(20), false);
        var closedAt20 = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(20), true, BigDecimal.valueOf(30), true);
        assertThat(closedAt20.intersects(openAt20)).isFalse();
        assertThat(openAt20.intersects(closedAt20)).isFalse();
        var closedUpper20 = new DecisionTableStaticAnalyzer.NumericInterval(BigDecimal.valueOf(10), true, BigDecimal.valueOf(20), true);
        assertThat(closedAt20.intersects(closedUpper20)).isTrue();
    }

    @Test
    void deveCobrirTodosOsOperadoresDeNumericIntervalFor() {
        var gtGe = DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.GREATER_THAN, 100),
            new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 200)
        )).orElseThrow();
        assertThat(gtGe.lower()).isEqualByComparingTo("200");
        assertThat(gtGe.lowerInclusive()).isTrue();
        assertThat(gtGe.upper()).isNull();

        var geGtSame = DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 200),
            new RuleCondition("score", ConditionOperator.GREATER_THAN, 200)
        )).orElseThrow();
        assertThat(geGtSame.lower()).isEqualByComparingTo("200");
        assertThat(geGtSame.lowerInclusive()).isFalse();

        var ltLe = DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.LESS_THAN, 500),
            new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 400)
        )).orElseThrow();
        assertThat(ltLe.upper()).isEqualByComparingTo("400");
        assertThat(ltLe.upperInclusive()).isTrue();
        assertThat(ltLe.lower()).isNull();

        var leLtSame = DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.LESS_OR_EQUAL, 400),
            new RuleCondition("score", ConditionOperator.LESS_THAN, 400)
        )).orElseThrow();
        assertThat(leLtSame.upper()).isEqualByComparingTo("400");
        assertThat(leLtSame.upperInclusive()).isFalse();

        var eqNarrow = DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.GREATER_THAN, 100),
            new RuleCondition("score", ConditionOperator.LESS_THAN, 500),
            new RuleCondition("score", ConditionOperator.EQUALS, 300)
        )).orElseThrow();
        assertThat(eqNarrow.lower()).isEqualByComparingTo("300");
        assertThat(eqNarrow.upper()).isEqualByComparingTo("300");
        assertThat(eqNarrow.lowerInclusive()).isTrue();
        assertThat(eqNarrow.upperInclusive()).isTrue();

        var eqKeepExisting = DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.EQUALS, 300),
            new RuleCondition("score", ConditionOperator.EQUALS, 300)
        )).orElseThrow();
        assertThat(eqKeepExisting.lower()).isEqualByComparingTo("300");
        assertThat(eqKeepExisting.upper()).isEqualByComparingTo("300");

        assertThat(DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.GREATER_THAN, 500),
            new RuleCondition("score", ConditionOperator.EQUALS, 400)
        ))).isEmpty();

        assertThat(DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.NOT_EQUALS, 100)
        ))).isEmpty();

        assertThat(DecisionTableStaticAnalyzer.numericIntervalFor(List.of(
            new RuleCondition("score", ConditionOperator.EQUALS, "nao-numerico")
        ))).isEmpty();
    }
}
