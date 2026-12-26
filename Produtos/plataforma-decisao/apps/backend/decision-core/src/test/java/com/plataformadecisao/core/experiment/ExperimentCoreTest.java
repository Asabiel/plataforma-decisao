package com.plataformadecisao.core.experiment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ExperimentCoreTest {

    @Test
    void deveValidarInvariantesDeExperimentPolicy() {
        ExperimentPolicy shadow = new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SHADOW, 1, 2, 0, " clienteId ", 1L, ExperimentStatus.ACTIVE
        );
        assertThat(shadow.routingKeyField()).isEqualTo("clienteId");

        assertThatThrownBy(() -> new ExperimentPolicy(
            " ", "NATIVE", "credito", ExperimentMode.SHADOW, 1, 2, 0, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", " ", "credito", ExperimentMode.SHADOW, 1, 2, 0, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", "NATIVE", " ", ExperimentMode.SHADOW, 1, 2, 0, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SHADOW, 1, 1, 0, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SHADOW, 1, 2, 10, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 0, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 100, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SPLIT, 0, 2, 50, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 0, 50, null, 1L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 50, null, 0L, ExperimentStatus.ACTIVE
        )).isInstanceOf(IllegalArgumentException.class);

        ExperimentPolicy splitMin = new ExperimentPolicy(
            "exp-min", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 1, " ", 1L, ExperimentStatus.ACTIVE
        );
        assertThat(splitMin.routingKeyField()).isNull();
        ExperimentPolicy splitMax = new ExperimentPolicy(
            "exp-max", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 99, null, 1L, ExperimentStatus.ACTIVE
        );
        assertThat(splitMax.challengerPercentage()).isEqualTo(99);

        ExperimentPolicy stoppedSplit = new ExperimentPolicy(
            "exp-stop", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 0, null, 2L, ExperimentStatus.STOPPED
        );
        assertThat(stoppedSplit.challengerPercentage()).isZero();

        ExperimentPolicy promotedSplit = new ExperimentPolicy(
            "exp-prom", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 0, null, 2L, ExperimentStatus.PROMOTED
        );
        assertThat(promotedSplit.challengerPercentage()).isZero();
    }

    @Test
    void deveRotearDeterministicamentePorRoutingKeyENaoDesviarEmShadow() {
        ExperimentPolicy shadow = new ExperimentPolicy(
            "exp-s", "NATIVE", "credito", ExperimentMode.SHADOW, 1, 2, 0, "clienteId", 1L, ExperimentStatus.ACTIVE
        );
        assertThat(DeterministicTrafficSplitter.selectVariant(shadow, "c-1", Map.of(), "corr-1"))
            .isEqualTo(DecisionVariant.CHAMPION);

        ExperimentPolicy stopped = new ExperimentPolicy(
            "exp-st", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 99, "clienteId", 1L, ExperimentStatus.STOPPED
        );
        assertThat(DeterministicTrafficSplitter.selectVariant(stopped, "c-1", Map.of(), "corr-1"))
            .isEqualTo(DecisionVariant.CHAMPION);

        ExperimentPolicy split = new ExperimentPolicy(
            "exp-1", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 50, "clienteId", 1L, ExperimentStatus.ACTIVE
        );
        DecisionVariant first = DeterministicTrafficSplitter.selectVariant(split, "cliente-42", Map.of(), null);
        DecisionVariant second = DeterministicTrafficSplitter.selectVariant(split, "cliente-42", Map.of(), null);
        assertThat(first).isEqualTo(second);

        DecisionVariant fromInput = DeterministicTrafficSplitter.selectVariant(split, null, Map.of("clienteId", "cliente-42"), null);
        assertThat(fromInput).isEqualTo(first);

        DecisionVariant fromCorr = DeterministicTrafficSplitter.selectVariant(split, null, Map.of(), "cliente-42");
        assertThat(fromCorr).isEqualTo(first);

        assertThat(DeterministicTrafficSplitter.selectVariant(split, null, Map.of(), null))
            .isEqualTo(DecisionVariant.CHAMPION);

        int challengerCount = 0;
        for (int i = 0; i < 1000; i++) {
            int bucket = DeterministicTrafficSplitter.computeBucket("exp-1", "user-" + i);
            assertThat(bucket).isBetween(0, 99);
            if (bucket < 50) {
                challengerCount++;
            }
        }
        assertThat(challengerCount).isBetween(400, 600);

        // Fronteira exata bucket vs percentual e fallback quando routingKeyField está em branco no input
        String keyForExact = "probe-0";
        int exactBucket = DeterministicTrafficSplitter.computeBucket("exp-edge", keyForExact);
        ExperimentPolicy exactEq = new ExperimentPolicy(
            "exp-edge", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, Math.max(1, exactBucket), "cid", 1L, ExperimentStatus.ACTIVE
        );
        if (exactBucket >= 1 && exactBucket <= 99) {
            assertThat(DeterministicTrafficSplitter.selectVariant(exactEq, keyForExact, Map.of(), null))
                .isEqualTo(DecisionVariant.CHAMPION);
            ExperimentPolicy exactPlusOne = new ExperimentPolicy(
                "exp-edge", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, Math.min(99, exactBucket + 1), "cid", 1L, ExperimentStatus.ACTIVE
            );
            assertThat(DeterministicTrafficSplitter.selectVariant(exactPlusOne, keyForExact, Map.of(), null))
                .isEqualTo(DecisionVariant.CHALLENGER);
        }
        assertThat(DeterministicTrafficSplitter.resolveRoutingKey("cid", "  ", Map.of("cid", "  "), "corr-9"))
            .isEqualTo("corr-9");
    }

    @Test
    void deveDetectarDivergenciasNoShadowComparisonDiff() {
        ShadowComparisonDiff.ShadowDiffResult nulls = ShadowComparisonDiff.compare(
            null, null, true, true, "r1", "r1"
        );
        assertThat(nulls.divergent()).isFalse();
        assertThat(nulls.diffFields()).isEmpty();

        ShadowComparisonDiff.ShadowDiffResult equal = ShadowComparisonDiff.compare(
            Map.of("decisao", "APROVADO"), Map.of("decisao", "APROVADO"), true, true, "r1", "r1"
        );
        assertThat(equal.divergent()).isFalse();
        assertThat(equal.diffFields()).isEmpty();

        ShadowComparisonDiff.ShadowDiffResult diff = ShadowComparisonDiff.compare(
            Map.of("decisao", "APROVADO", "limite", 1000),
            Map.of("decisao", "NEGADO", "limite", 1000, "extra", true),
            true,
            false,
            "r1",
            "r2"
        );
        assertThat(diff.divergent()).isTrue();
        assertThat(diff.diffFields()).containsExactly("_appliedRuleId", "_matched", "decisao", "extra");
    }
}
