package com.plataformadecisao.core.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

class BacktestCoreTest {

    @Test
    void deveAgregarMatrizTransicaoDistribuicoesELatencias() {
        BacktestImpactAggregator aggregator = new BacktestImpactAggregator();
        aggregator.recordSuccess("APROVADO", "APROVADO", false, 1.0, 2.0);
        aggregator.recordSuccess("APROVADO", "REVISAO", true, 3.0, 4.0);
        aggregator.recordSuccess("NEGADO", "NEGADO", false, 5.0, 6.0);
        aggregator.recordSuccess(null, "", true, 7.0, 8.0);
        aggregator.recordError();

        BacktestImpactSummary summary = aggregator.buildSummary();
        assertThat(summary.totalRows()).isEqualTo(5);
        assertThat(summary.unchangedRows()).isEqualTo(2);
        assertThat(summary.changedRows()).isEqualTo(2);
        assertThat(summary.changedPercentage()).isEqualTo(50.0);
        assertThat(summary.errorRows()).isEqualTo(1);
        assertThat(summary.baselineDistribution()).containsEntry("APROVADO", 2L).containsEntry("NULL", 1L);
        assertThat(summary.candidateDistribution()).containsEntry("REVISAO", 1L).containsEntry("EMPTY", 1L);
        assertThat(summary.transitionMatrix()).contains(
            new TransitionMatrixEntry("APROVADO", "REVISAO", 1L),
            new TransitionMatrixEntry("NULL", "EMPTY", 1L)
        );
        assertThat(summary.avgBaselineMs()).isEqualTo(4.0);
        assertThat(summary.avgCandidateMs()).isEqualTo(5.0);
        assertThat(summary.p95BaselineMs()).isEqualTo(7.0);
        assertThat(summary.p95CandidateMs()).isEqualTo(8.0);

        // Crescimento do buffer de latência acima de 128 amostras + p95 exato
        BacktestImpactAggregator many = new BacktestImpactAggregator();
        for (int i = 1; i <= 200; i++) {
            many.recordSuccess("A", i <= 50 ? "B" : "A", i <= 50, i, i * 2.0);
        }
        BacktestImpactSummary manySummary = many.buildSummary();
        assertThat(manySummary.totalRows()).isEqualTo(200);
        assertThat(manySummary.changedPercentage()).isEqualTo(25.0);
        assertThat(manySummary.p95BaselineMs()).isEqualTo(190.0);
        assertThat(manySummary.p95CandidateMs()).isEqualTo(380.0);

        assertThat(new TransitionMatrixEntry("A", "B", 0).count()).isZero();
        assertThatThrownBy(() -> new TransitionMatrixEntry("A", "B", -1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveSanitizarCsvInjectionEPreservacaoDePiiNosCamposDeContrato() {
        assertThat(BacktestImpactAggregator.sanitizeCsvCell("=cmd|'/C calc'")).isEqualTo("'=cmd|'/C calc'");
        assertThat(BacktestImpactAggregator.sanitizeCsvCell("+123")).isEqualTo("'+123");
        assertThat(BacktestImpactAggregator.sanitizeCsvCell("-123")).isEqualTo("'-123");
        assertThat(BacktestImpactAggregator.sanitizeCsvCell("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        assertThat(BacktestImpactAggregator.sanitizeCsvCell("a,b\"c")).isEqualTo("\"a,b\"\"c\"");
        assertThat(BacktestImpactAggregator.sanitizeCsvCell("APROVADO")).isEqualTo("APROVADO");
        assertThat(BacktestImpactAggregator.sanitizeCsvCell(null)).isEmpty();

        InputFieldDefinition legacyIn = new InputFieldDefinition("score", FieldType.NUMBER, true, "Score");
        InputFieldDefinition piiIn = new InputFieldDefinition("cpf", FieldType.STRING, true, "CPF", true);
        OutputFieldDefinition legacyOut = new OutputFieldDefinition("decisao", FieldType.STRING, "Decisão");
        OutputFieldDefinition piiOut = new OutputFieldDefinition("token", FieldType.STRING, "Token", true);
        assertThat(legacyIn.pii()).isFalse();
        assertThat(piiIn.pii()).isTrue();
        assertThat(legacyOut.pii()).isFalse();
        assertThat(piiOut.pii()).isTrue();

        BacktestImpactSummary empty = new BacktestImpactAggregator().buildSummary();
        assertThat(empty.changedPercentage()).isEqualTo(0.0);
        assertThat(empty.p95BaselineMs()).isEqualTo(0.0);
        assertThat(new BacktestImpactSummary(0, 0, 0, 0, 0, null, null, List.of(), 0, 0, 0, 0).baselineDistribution()).isEmpty();
    }
}
