package com.plataformadecisao.core.analytics;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnalyticsCoreTest {

    @Test
    void driftPolicyDefaultsAndValidation() {
        DriftPolicy def = DriftPolicy.defaultPolicy();
        assertThat(def.enabled()).isFalse();
        assertThat(def.primaryOutputField()).isNull();
        assertThat(def.baselineWindowHours()).isEqualTo(24);
        assertThat(def.currentWindowHours()).isEqualTo(1);
        assertThat(def.maxDeltaPercent()).isEqualTo(15.0);
        assertThat(def.minSamples()).isEqualTo(100);
        assertThat(def.deadRuleWindowDays()).isEqualTo(30);

        DriftPolicy blankField = new DriftPolicy(true, "   ", 12, 2, 10.0, 50, 14);
        assertThat(blankField.primaryOutputField()).isNull();

        assertThatThrownBy(() -> new DriftPolicy(true, "status", 0, 1, 10.0, 10, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DriftPolicy(true, "status", 24, 0, 10.0, 10, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DriftPolicy(true, "status", 24, 1, 0.0, 10, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DriftPolicy(true, "status", 24, 1, 101.0, 10, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DriftPolicy(true, "status", 24, 1, 10.0, 0, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DriftPolicy(true, "status", 24, 1, 10.0, 10, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void driftDeltaCalculatorRespectsEnabledAndMinSamplesAndSortsViolations() {
        DriftPolicy disabled = DriftPolicy.defaultPolicy();
        assertThat(DriftDeltaCalculator.detect(Map.of("A", 100L), Map.of("B", 100L), disabled)).isEmpty();

        DriftPolicy enabled = new DriftPolicy(true, "decision", 24, 1, 15.0, 100, 30);
        assertThat(DriftDeltaCalculator.detect(Map.of("A", 99L), Map.of("A", 100L), enabled)).isEmpty();
        assertThat(DriftDeltaCalculator.detect(Map.of("A", 100L), Map.of("A", 99L), enabled)).isEmpty();
        assertThat(DriftDeltaCalculator.detect(null, null, enabled)).isEmpty();

        List<DriftViolation> violations = DriftDeltaCalculator.detect(
                Map.of("APROVADO", 80L, "NEGADO", 20L),
                Map.of("APROVADO", 50L, "NEGADO", 40L, "REVISAO", 10L),
                enabled
        );

        assertThat(violations).hasSize(2);
        assertThat(violations.get(0).fieldValue()).isEqualTo("APROVADO");
        assertThat(violations.get(0).baselinePercent()).isEqualTo(80.0);
        assertThat(violations.get(0).currentPercent()).isEqualTo(50.0);
        assertThat(violations.get(0).deltaPercent()).isEqualTo(30.0);
        assertThat(violations.get(0).sampleCount()).isEqualTo(100L);
        assertThat(violations.get(1).fieldValue()).isEqualTo("NEGADO");
        assertThat(violations.get(1).deltaPercent()).isEqualTo(20.0);

        // Exact threshold (15.0) should NOT trigger (> maxDeltaPercent)
        assertThat(DriftDeltaCalculator.detect(
                Map.of("APROVADO", 80L, "NEGADO", 20L),
                Map.of("APROVADO", 65L, "NEGADO", 35L),
                enabled
        )).isEmpty();
    }

    @Test
    void cardinalityCapKeepsTop50AndGroupsRemainderInOther() {
        Map<String, Long> existing = new LinkedHashMap<>();
        for (int i = 0; i < CardinalityCap.MAX_DISTINCT_VALUES; i++) {
            existing.put("v" + i, 10L);
        }
        assertThat(CardinalityCap.resolveBucket(existing, "v1")).isEqualTo("v1");
        assertThat(CardinalityCap.resolveBucket(existing, "overflow")).isEqualTo(CardinalityCap.OTHER_BUCKET);
        assertThat(CardinalityCap.resolveBucket(Map.of(), "  ")).isEqualTo("null");
        assertThat(CardinalityCap.resolveBucket(null, "abc")).isEqualTo("abc");

        existing.put(CardinalityCap.OTHER_BUCKET, 5L);
        assertThat(CardinalityCap.resolveBucket(existing, "overflow2")).isEqualTo(CardinalityCap.OTHER_BUCKET);

        Map<String, Long> raw = new LinkedHashMap<>();
        for (int i = 1; i <= 55; i++) {
            raw.put("k" + i, (long) i);
        }
        Map<String, Long> consolidated = CardinalityCap.consolidate(raw);
        assertThat(consolidated).hasSize(CardinalityCap.MAX_DISTINCT_VALUES + 1);
        assertThat(consolidated.get("k55")).isEqualTo(55L);
        assertThat(consolidated.get("k6")).isEqualTo(6L);
        assertThat(consolidated.get(CardinalityCap.OTHER_BUCKET)).isEqualTo(1 + 2 + 3 + 4 + 5L);
        assertThat(CardinalityCap.consolidate(Map.of())).isEmpty();
        assertThat(CardinalityCap.consolidate(null)).isEmpty();
    }
}
