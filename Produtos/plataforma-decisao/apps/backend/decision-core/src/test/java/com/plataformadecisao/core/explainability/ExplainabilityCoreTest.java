package com.plataformadecisao.core.explainability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class ExplainabilityCoreTest {

    @Test
    void shouldReturnImmediatelyWhenOriginalInputAlreadyMatches() {
        CounterfactualRequest req = new CounterfactualRequest(
            Map.of("score", 750),
            "decisao",
            "APROVADO",
            List.of(new MutableFieldConstraint("score", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(1000), BigDecimal.TEN, null)),
            100,
            1
        );
        CounterfactualResult res = CounterfactualSolver.solve(req, in -> Map.of("decisao", "APROVADO"));
        assertThat(res.achieved()).isTrue();
        assertThat(res.changes()).isEmpty();
        assertThat(res.iterationsExecuted()).isEqualTo(1);
    }

    @Test
    void shouldFindMinimalSingleNumericChangeViaBinarySearch() {
        Function<Map<String, Object>, Map<String, Object>> eval = in -> {
            BigDecimal score = new BigDecimal(in.get("score").toString());
            return Map.of("decisao", score.compareTo(BigDecimal.valueOf(700)) >= 0 ? "APROVADO" : "NEGADO");
        };
        CounterfactualRequest req = new CounterfactualRequest(
            Map.of("score", 500),
            "decisao",
            "APROVADO",
            List.of(new MutableFieldConstraint("score", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(1000), BigDecimal.TEN, null)),
            200,
            1
        );
        CounterfactualResult res = CounterfactualSolver.solve(req, eval);
        assertThat(res.achieved()).isTrue();
        assertThat(res.achievedOutputValue()).isEqualTo("APROVADO");
        assertThat(res.originalOutputValue()).isEqualTo("NEGADO");
        assertThat(res.changes()).hasSize(1);
        CounterfactualChange ch = res.changes().getFirst();
        assertThat(ch.fieldName()).isEqualTo("score");
        assertThat(new BigDecimal(ch.suggestedValue().toString())).isEqualByComparingTo("700");
        assertThat(ch.normalizedDelta()).isEqualByComparingTo("0.2");
        assertThat(res.summary()).contains("score: 500 -> 700");

        // origin == minValue and origin == maxValue
        CounterfactualRequest atMax = new CounterfactualRequest(
            Map.of("score", 1000),
            "decisao",
            "APROVADO",
            List.of(new MutableFieldConstraint("score", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(1000), BigDecimal.TEN, null)),
            100,
            1
        );
        CounterfactualResult atMaxRes = CounterfactualSolver.solve(atMax, in ->
            Map.of("decisao", new BigDecimal(in.get("score").toString()).compareTo(BigDecimal.valueOf(100)) <= 0 ? "APROVADO" : "NEGADO")
        );
        assertThat(atMaxRes.achieved()).isTrue();
        assertThat(new BigDecimal(atMaxRes.changes().getFirst().suggestedValue().toString())).isEqualByComparingTo("100");
    }

    @Test
    void shouldFlipBooleanOrPickDiscreteAndFallbackToTwoFieldSearch() {
        Function<Map<String, Object>, Map<String, Object>> evalBool = in ->
            Map.of("decisao", Boolean.TRUE.equals(in.get("temGarantia")) ? "APROVADO" : "NEGADO");
        CounterfactualRequest boolReq = new CounterfactualRequest(
            Map.of("temGarantia", false),
            "decisao",
            "APROVADO",
            List.of(new MutableFieldConstraint("temGarantia", "BOOLEAN", null, null, null, List.of())),
            50,
            1
        );
        CounterfactualResult boolRes = CounterfactualSolver.solve(boolReq, evalBool);
        assertThat(boolRes.achieved()).isTrue();
        assertThat(boolRes.changes().getFirst().suggestedValue()).isEqualTo(true);

        Function<Map<String, Object>, Map<String, Object>> evalTwo = in -> {
            BigDecimal renda = new BigDecimal(in.get("renda").toString());
            String seg = String.valueOf(in.get("segmento"));
            boolean ok = renda.compareTo(BigDecimal.valueOf(8000)) >= 0 && "VIP".equals(seg);
            return Map.of("decisao", ok ? "APROVADO" : "NEGADO");
        };
        CounterfactualRequest twoReq = new CounterfactualRequest(
            Map.of("renda", 2000, "segmento", "PADRAO"),
            "decisao",
            "APROVADO",
            List.of(
                new MutableFieldConstraint("renda", "NUMBER", BigDecimal.valueOf(1000), BigDecimal.valueOf(10000), BigDecimal.valueOf(500), null),
                new MutableFieldConstraint("segmento", "STRING", null, null, null, List.of("PADRAO", "VIP"))
            ),
            400,
            2
        );
        CounterfactualResult twoRes = CounterfactualSolver.solve(twoReq, evalTwo);
        assertThat(twoRes.achieved()).isTrue();
        assertThat(twoRes.changes()).hasSize(2);
        assertThat(twoRes.summary()).contains(";");
        assertThat(twoRes.iterationsExecuted()).isGreaterThan(0);
    }

    @Test
    void shouldCoverDownwardSearchTieBreakingBudgetAndMatchingHelpers() {
        // Downward binary search (reducing numeric field to achieve target)
        Function<Map<String, Object>, Map<String, Object>> evalDown = in -> {
            BigDecimal divida = new BigDecimal(in.get("divida").toString());
            return Map.of("decisao", divida.compareTo(BigDecimal.valueOf(300)) <= 0 ? "APROVADO" : "NEGADO");
        };
        CounterfactualRequest downReq = new CounterfactualRequest(
            Map.of("divida", 800),
            "decisao",
            "APROVADO",
            List.of(new MutableFieldConstraint("divida", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(1000), BigDecimal.TEN, null)),
            200,
            1
        );
        CounterfactualResult downRes = CounterfactualSolver.solve(downReq, evalDown);
        assertThat(downRes.achieved()).isTrue();
        assertThat(new BigDecimal(downRes.changes().getFirst().suggestedValue().toString())).isEqualByComparingTo("300");

        // Tie-breaking between two single-field options with exact same normalized delta
        Function<Map<String, Object>, Map<String, Object>> evalTie = in -> {
            int a = new BigDecimal(in.get("a").toString()).intValue();
            int b = new BigDecimal(in.get("b").toString()).intValue();
            return Map.of("out", (a >= 50 || b >= 50) ? 1 : 0);
        };
        CounterfactualRequest tieReq = new CounterfactualRequest(
            Map.of("a", 0, "b", 0),
            "out",
            1,
            List.of(
                new MutableFieldConstraint("b", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.TEN, null),
                new MutableFieldConstraint("a", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.TEN, null)
            ),
            200,
            2
        );
        CounterfactualResult tieRes = CounterfactualSolver.solve(tieReq, evalTie);
        assertThat(tieRes.achieved()).isTrue();
        assertThat(tieRes.changes()).hasSize(1);
        assertThat(tieRes.changes().getFirst().fieldName()).isEqualTo("a");

        // Budget exhaustion
        CounterfactualRequest tinyBudget = new CounterfactualRequest(
            Map.of("a", 0, "b", 0),
            "out",
            "OK",
            List.of(
                new MutableFieldConstraint("a", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.ONE, null),
                new MutableFieldConstraint("b", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.ONE, null)
            ),
            1,
            2
        );
        CounterfactualResult tinyRes = CounterfactualSolver.solve(tinyBudget, in -> Map.of("out", "NO"));
        assertThat(tinyRes.achieved()).isFalse();
        assertThat(tinyRes.iterationsExecuted()).isEqualTo(1);

        // Numeric/null/boolean matching & non-numeric original fallback
        assertThat(CounterfactualSolver.matchesDesired(null, null)).isTrue();
        assertThat(CounterfactualSolver.matchesDesired(null, "A")).isFalse();
        assertThat(CounterfactualSolver.matchesDesired("A", null)).isFalse();
        assertThat(CounterfactualSolver.matchesDesired(new BigDecimal("1.0"), 1)).isTrue();
        assertThat(CounterfactualSolver.matchesDesired(2, 1)).isFalse();

        // Non-numeric origin + step null + equal min/max
        CounterfactualRequest edgeReq = new CounterfactualRequest(
            Map.of("x", "invalid"),
            "ok",
            true,
            List.of(
                new MutableFieldConstraint("x", "NUMBER", BigDecimal.ZERO, BigDecimal.TEN, null, null),
                new MutableFieldConstraint("y", "NUMBER", BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, null)
            ),
            100,
            1
        );
        CounterfactualResult edgeRes = CounterfactualSolver.solve(edgeReq, in -> {
            Object raw = in.get("x");
            if (!(raw instanceof Number)) {
                return Map.of("ok", false);
            }
            BigDecimal x = new BigDecimal(raw.toString());
            return Map.of("ok", x.compareTo(BigDecimal.valueOf(5)) >= 0);
        });
        assertThat(edgeRes.achieved()).isTrue();
        assertThat(edgeRes.changes().getFirst().fieldName()).isEqualTo("x");

        // LIST discrete candidate with same value skipped
        CounterfactualRequest listReq = new CounterfactualRequest(
            Map.of("uf", "RJ"),
            "out",
            "OK",
            List.of(new MutableFieldConstraint("uf", "LIST", null, null, null, List.of("RJ", "SP"))),
            20,
            1
        );
        CounterfactualResult listRes = CounterfactualSolver.solve(listReq, in -> Map.of("out", "SP".equals(in.get("uf")) ? "OK" : "NO"));
        assertThat(listRes.achieved()).isTrue();
        assertThat(listRes.changes().getFirst().suggestedValue()).isEqualTo("SP");

        // String numeric original + binary search preferring smaller delta + normalizedDelta check
        CounterfactualRequest strNumReq = new CounterfactualRequest(
            Map.of("score", "500"),
            "decisao",
            "OK",
            List.of(new MutableFieldConstraint("score", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(1000), BigDecimal.TEN, null)),
            200,
            1
        );
        CounterfactualResult strNumRes = CounterfactualSolver.solve(strNumReq, in -> {
            BigDecimal s = new BigDecimal(in.get("score").toString());
            boolean ok = s.compareTo(BigDecimal.valueOf(450)) <= 0 || s.compareTo(BigDecimal.valueOf(800)) >= 0;
            return Map.of("decisao", ok ? "OK" : "NO");
        });
        assertThat(strNumRes.achieved()).isTrue();
        assertThat(new BigDecimal(strNumRes.changes().getFirst().suggestedValue().toString())).isEqualByComparingTo("450");
        assertThat(strNumRes.changes().getFirst().normalizedDelta()).isEqualByComparingTo("0.05");

        // Exact step alignment, exact original BigDecimal, null evaluator output
        CounterfactualRequest nullEvalReq = new CounterfactualRequest(
            Map.of("x", new BigDecimal("10")),
            "out",
            "OK",
            List.of(new MutableFieldConstraint("x", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(20), BigDecimal.valueOf(5), null)),
            10,
            1
        );
        CounterfactualResult nullEvalRes = CounterfactualSolver.solve(nullEvalReq, in -> null);
        assertThat(nullEvalRes.achieved()).isFalse();
        assertThat(nullEvalRes.originalOutputValue()).isNull();

        // Two-field search where second candidate pair is better (smaller total delta)
        CounterfactualRequest twoBetterReq = new CounterfactualRequest(
            Map.of("a", 0, "b", 0, "c", 0),
            "out",
            "OK",
            List.of(
                new MutableFieldConstraint("a", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.TEN, null),
                new MutableFieldConstraint("b", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.TEN, null),
                new MutableFieldConstraint("c", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.TEN, null)
            ),
            500,
            2
        );
        CounterfactualResult twoBetterRes = CounterfactualSolver.solve(twoBetterReq, in -> {
            int a = new BigDecimal(in.get("a").toString()).intValue();
            int b = new BigDecimal(in.get("b").toString()).intValue();
            int c = new BigDecimal(in.get("c").toString()).intValue();
            boolean ok = (a >= 90 && b >= 90) || (b >= 30 && c >= 30);
            return Map.of("out", ok ? "OK" : "NO");
        });
        assertThat(twoBetterRes.achieved()).isTrue();
        assertThat(twoBetterRes.changes()).extracting(CounterfactualChange::fieldName).containsExactly("b", "c");

        // Record defaults
        CounterfactualChange chDefault = new CounterfactualChange("f", 1, 2, null);
        assertThat(chDefault.normalizedDelta()).isEqualByComparingTo("0");
        CounterfactualResult resDefault = new CounterfactualResult(false, 1, null, null, null, null);
        assertThat(resDefault.changes()).isEmpty();
        assertThat(resDefault.summary()).isEmpty();

        // 1-field search where second alphabetical field has smaller normalized delta than first
        CounterfactualRequest secondSmallerReq = new CounterfactualRequest(
            Map.of("a", 0, "b", 0),
            "out",
            "OK",
            List.of(
                new MutableFieldConstraint("a", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.TEN, null),
                new MutableFieldConstraint("b", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(100), BigDecimal.TEN, null)
            ),
            200,
            1
        );
        CounterfactualResult secondSmallerRes = CounterfactualSolver.solve(secondSmallerReq, in -> {
            int a = new BigDecimal(in.get("a").toString()).intValue();
            int b = new BigDecimal(in.get("b").toString()).intValue();
            return Map.of("out", (a >= 80 || b >= 20) ? "OK" : "NO");
        });
        assertThat(secondSmallerRes.achieved()).isTrue();
        assertThat(secondSmallerRes.changes().getFirst().fieldName()).isEqualTo("b");

        // 2-field search with one fixed numeric field (min == max)
        CounterfactualRequest fixedRangeReq = new CounterfactualRequest(
            Map.of("a", 5, "b", 0),
            "out",
            "OK",
            List.of(
                new MutableFieldConstraint("a", "NUMBER", BigDecimal.valueOf(5), BigDecimal.valueOf(5), BigDecimal.ONE, null),
                new MutableFieldConstraint("b", "NUMBER", BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ONE, null)
            ),
            50,
            2
        );
        CounterfactualResult fixedRangeRes = CounterfactualSolver.solve(fixedRangeReq, in -> Map.of("out", "NO"));
        assertThat(fixedRangeRes.achieved()).isFalse();
    }

    @Test
    void shouldReturnUnachievedAndValidateConstraints() {
        CounterfactualRequest impossible = new CounterfactualRequest(
            Map.of("score", 500),
            "decisao",
            "IMPOSSIVEL",
            List.of(new MutableFieldConstraint("score", "NUMBER", BigDecimal.valueOf(100), BigDecimal.valueOf(600), BigDecimal.valueOf(50), null)),
            200,
            1
        );
        CounterfactualResult res = CounterfactualSolver.solve(impossible, in -> Map.of("decisao", "NEGADO"));
        assertThat(res.achieved()).isFalse();
        assertThat(res.changes()).isEmpty();
        assertThat(res.achievedOutputValue()).isNull();

        assertThatThrownBy(() -> new MutableFieldConstraint("", "NUMBER", BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MutableFieldConstraint("x", "INVALID", null, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MutableFieldConstraint("x", "NUMBER", BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MutableFieldConstraint("x", "NUMBER", BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CounterfactualRequest(Map.of(), "", "A", List.of(new MutableFieldConstraint("a", "BOOLEAN", null, null, null, null)), 10, 1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CounterfactualRequest(Map.of(), "out", "A", List.of(), 10, 1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CounterfactualRequest(Map.of(), "out", "A", List.of(new MutableFieldConstraint("a", "BOOLEAN", null, null, null, null)), 0, 1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CounterfactualRequest(Map.of(), "out", "A", List.of(new MutableFieldConstraint("a", "BOOLEAN", null, null, null, null)), 10, 4))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
