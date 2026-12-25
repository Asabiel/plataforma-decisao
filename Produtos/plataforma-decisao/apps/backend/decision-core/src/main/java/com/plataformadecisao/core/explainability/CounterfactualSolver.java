package com.plataformadecisao.core.explainability;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Motor de busca contrafactual 100% determinístico baseado em perturbação limitada e distância L1 normalizada (US-029, RN-030).
 * Zero aleatoriedade e zero dependência de LLM.
 */
public final class CounterfactualSolver {

    private CounterfactualSolver() {
    }

    public static CounterfactualResult solve(
        CounterfactualRequest request,
        Function<Map<String, Object>, Map<String, Object>> evaluator
    ) {
        Objects.requireNonNull(request, "request não pode ser nulo");
        Objects.requireNonNull(evaluator, "evaluator não pode ser nulo");

        IterationBudget budget = new IterationBudget(request.maxIterations());
        Object originalOutput = evaluateTarget(request.originalInput(), request.targetOutputField(), evaluator, budget);
        if (matchesDesired(originalOutput, request.desiredOutputValue())) {
            return new CounterfactualResult(
                true,
                budget.used,
                originalOutput,
                originalOutput,
                List.of(),
                "O input original já produz o resultado desejado."
            );
        }

        List<MutableFieldConstraint> sortedFields = new ArrayList<>(request.mutableFields());
        sortedFields.sort(Comparator.comparing(MutableFieldConstraint::fieldName));

        Candidate best = null;

        // 1) Busca single-field (incluindo busca binária para NUMBER)
        for (MutableFieldConstraint field : sortedFields) {
            if (!budget.hasRemaining()) {
                break;
            }
            Candidate found = searchSingleField(request, field, evaluator, budget);
            best = pickBetter(best, found);
        }

        if (best != null) {
            return toResult(true, budget.used, originalOutput, best);
        }

        // 2) Busca combinatória determinística de 2 campos (se permitido)
        if (request.maxFieldsToChange() >= 2 && sortedFields.size() >= 2 && budget.hasRemaining()) {
            for (int i = 0; i < sortedFields.size() && budget.hasRemaining(); i++) {
                MutableFieldConstraint f1 = sortedFields.get(i);
                List<CandidateValue> vals1 = buildCoarseCandidates(request.originalInput().get(f1.fieldName()), f1, 6);
                for (int j = i + 1; j < sortedFields.size() && budget.hasRemaining(); j++) {
                    MutableFieldConstraint f2 = sortedFields.get(j);
                    List<CandidateValue> vals2 = buildCoarseCandidates(request.originalInput().get(f2.fieldName()), f2, 6);
                    for (CandidateValue v1 : vals1) {
                        for (CandidateValue v2 : vals2) {
                            if (!budget.hasRemaining()) {
                                break;
                            }
                            Map<String, Object> probe = new LinkedHashMap<>(request.originalInput());
                            probe.put(f1.fieldName(), v1.value());
                            probe.put(f2.fieldName(), v2.value());
                            Object out = evaluateTarget(probe, request.targetOutputField(), evaluator, budget);
                            if (matchesDesired(out, request.desiredOutputValue())) {
                                List<CounterfactualChange> changes = List.of(
                                    new CounterfactualChange(f1.fieldName(), request.originalInput().get(f1.fieldName()), v1.value(), v1.delta()),
                                    new CounterfactualChange(f2.fieldName(), request.originalInput().get(f2.fieldName()), v2.value(), v2.delta())
                                );
                                BigDecimal totalDelta = v1.delta().add(v2.delta(), MathContext.DECIMAL64);
                                best = pickBetter(best, new Candidate(out, changes, totalDelta, f1.fieldName() + "," + f2.fieldName()));
                            }
                        }
                    }
                }
            }
        }

        if (best != null) {
            return toResult(true, budget.used, originalOutput, best);
        }

        return new CounterfactualResult(
            false,
            budget.used,
            originalOutput,
            null,
            List.of(),
            "Nenhuma combinação dentro dos limites e iterações permitidas atingiu o resultado desejado."
        );
    }

    private static Candidate searchSingleField(
        CounterfactualRequest request,
        MutableFieldConstraint field,
        Function<Map<String, Object>, Map<String, Object>> evaluator,
        IterationBudget budget
    ) {
        Object originalVal = request.originalInput().get(field.fieldName());
        if ("NUMBER".equals(field.fieldType())) {
            return searchNumberField(request, field, originalVal, evaluator, budget);
        }
        List<CandidateValue> candidates = buildDiscreteCandidates(originalVal, field);
        Candidate best = null;
        for (CandidateValue cv : candidates) {
            if (!budget.hasRemaining()) {
                break;
            }
            Map<String, Object> probe = new LinkedHashMap<>(request.originalInput());
            probe.put(field.fieldName(), cv.value());
            Object out = evaluateTarget(probe, request.targetOutputField(), evaluator, budget);
            if (matchesDesired(out, request.desiredOutputValue())) {
                CounterfactualChange change = new CounterfactualChange(field.fieldName(), originalVal, cv.value(), cv.delta());
                best = pickBetter(best, new Candidate(out, List.of(change), cv.delta(), field.fieldName()));
            }
        }
        return best;
    }

    private static Candidate searchNumberField(
        CounterfactualRequest request,
        MutableFieldConstraint field,
        Object originalVal,
        Function<Map<String, Object>, Map<String, Object>> evaluator,
        IterationBudget budget
    ) {
        BigDecimal origin = toBigDecimal(originalVal);
        if (origin == null) {
            origin = field.minValue();
        }
        BigDecimal range = field.maxValue().subtract(field.minValue(), MathContext.DECIMAL64);
        if (range.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        BigDecimal step = field.step() != null
            ? field.step()
            : range.divide(BigDecimal.valueOf(20), 4, RoundingMode.HALF_UP).max(new BigDecimal("0.01"));

        Candidate best = null;
        // Busca em ambas as direções: acima e abaixo do original
        Candidate above = binaryOrGridSearchDirection(request, field, origin, field.maxValue(), step, range, evaluator, budget, true);
        best = pickBetter(best, above);
        Candidate below = binaryOrGridSearchDirection(request, field, origin, field.minValue(), step, range, evaluator, budget, false);
        best = pickBetter(best, below);
        return best;
    }

    private static Candidate binaryOrGridSearchDirection(
        CounterfactualRequest request,
        MutableFieldConstraint field,
        BigDecimal origin,
        BigDecimal bound,
        BigDecimal step,
        BigDecimal range,
        Function<Map<String, Object>, Map<String, Object>> evaluator,
        IterationBudget budget,
        boolean upward
    ) {
        if ((upward && origin.compareTo(bound) >= 0) || (!upward && origin.compareTo(bound) <= 0)) {
            return null;
        }
        // Testa primeiro o extremo para detectar se a direção alcança o alvo
        BigDecimal hitVal = null;
        Object hitOut = null;
        int gridSamples = 16;
        BigDecimal lastMiss = origin;
        for (int s = 1; s <= gridSamples && budget.hasRemaining(); s++) {
            BigDecimal fraction = BigDecimal.valueOf(s).divide(BigDecimal.valueOf(gridSamples), 6, RoundingMode.HALF_UP);
            BigDecimal candidate = origin.add(bound.subtract(origin, MathContext.DECIMAL64).multiply(fraction, MathContext.DECIMAL64));
            candidate = alignAndClamp(candidate, field.minValue(), field.maxValue(), step);
            Map<String, Object> probe = new LinkedHashMap<>(request.originalInput());
            probe.put(field.fieldName(), candidate);
            Object out = evaluateTarget(probe, request.targetOutputField(), evaluator, budget);
            if (matchesDesired(out, request.desiredOutputValue())) {
                hitVal = candidate;
                hitOut = out;
                break;
            }
            lastMiss = candidate;
        }
        if (hitVal == null) {
            return null;
        }

        // Refinamento binário entre lastMiss e hitVal
        BigDecimal lo = lastMiss;
        BigDecimal hi = hitVal;
        for (int iter = 0; iter < 16 && budget.hasRemaining(); iter++) {
            if (hi.subtract(lo, MathContext.DECIMAL64).abs().compareTo(step) <= 0) {
                break;
            }
            BigDecimal mid = alignAndClamp(
                lo.add(hi, MathContext.DECIMAL64).divide(BigDecimal.valueOf(2), 6, RoundingMode.HALF_UP),
                field.minValue(),
                field.maxValue(),
                step
            );
            if (mid.compareTo(lo) == 0 || mid.compareTo(hi) == 0) {
                break;
            }
            Map<String, Object> probe = new LinkedHashMap<>(request.originalInput());
            probe.put(field.fieldName(), mid);
            Object out = evaluateTarget(probe, request.targetOutputField(), evaluator, budget);
            if (matchesDesired(out, request.desiredOutputValue())) {
                hi = mid;
                hitOut = out;
            } else {
                lo = mid;
            }
        }
        BigDecimal delta = hi.subtract(origin, MathContext.DECIMAL64).abs().divide(range, 6, RoundingMode.HALF_UP);
        CounterfactualChange change = new CounterfactualChange(field.fieldName(), request.originalInput().get(field.fieldName()), hi, delta);
        return new Candidate(hitOut, List.of(change), delta, field.fieldName());
    }

    private static List<CandidateValue> buildCoarseCandidates(Object originalVal, MutableFieldConstraint field, int maxPoints) {
        if (!"NUMBER".equals(field.fieldType())) {
            return buildDiscreteCandidates(originalVal, field);
        }
        List<CandidateValue> list = new ArrayList<>();
        BigDecimal origin = toBigDecimal(originalVal);
        if (origin == null) {
            origin = field.minValue();
        }
        BigDecimal range = field.maxValue().subtract(field.minValue(), MathContext.DECIMAL64);
        if (range.compareTo(BigDecimal.ZERO) == 0) {
            return list;
        }
        BigDecimal step = field.step() != null ? field.step() : new BigDecimal("0.01");
        for (int i = 0; i <= maxPoints; i++) {
            BigDecimal fraction = BigDecimal.valueOf(i).divide(BigDecimal.valueOf(maxPoints), 6, RoundingMode.HALF_UP);
            BigDecimal val = alignAndClamp(
                field.minValue().add(range.multiply(fraction, MathContext.DECIMAL64)),
                field.minValue(),
                field.maxValue(),
                step
            );
            if (val.compareTo(origin) != 0) {
                BigDecimal delta = val.subtract(origin, MathContext.DECIMAL64).abs().divide(range, 6, RoundingMode.HALF_UP);
                list.add(new CandidateValue(val, delta));
            }
        }
        list.sort(Comparator.comparing(CandidateValue::delta));
        return list;
    }

    private static List<CandidateValue> buildDiscreteCandidates(Object originalVal, MutableFieldConstraint field) {
        List<CandidateValue> candidates = new ArrayList<>();
        if ("BOOLEAN".equals(field.fieldType())) {
            boolean current = originalVal instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(originalVal));
            candidates.add(new CandidateValue(!current, BigDecimal.ONE));
            return candidates;
        }
        for (Object allowed : field.allowedValues()) {
            if (!Objects.equals(allowed, originalVal)) {
                candidates.add(new CandidateValue(allowed, BigDecimal.ONE));
            }
        }
        return candidates;
    }

    private static BigDecimal alignAndClamp(BigDecimal value, BigDecimal min, BigDecimal max, BigDecimal step) {
        BigDecimal clamped = value.max(min).min(max);
        BigDecimal steps = clamped.subtract(min, MathContext.DECIMAL64)
            .divide(step, 0, RoundingMode.HALF_UP);
        BigDecimal aligned = min.add(steps.multiply(step, MathContext.DECIMAL64), MathContext.DECIMAL64);
        return aligned.max(min).min(max).stripTrailingZeros();
    }

    private static Object evaluateTarget(
        Map<String, Object> input,
        String targetField,
        Function<Map<String, Object>, Map<String, Object>> evaluator,
        IterationBudget budget
    ) {
        budget.consume();
        Map<String, Object> outputs = evaluator.apply(input);
        return outputs == null ? null : outputs.get(targetField);
    }

    static boolean matchesDesired(Object actual, Object desired) {
        if (actual == null && desired == null) {
            return true;
        }
        if (actual == null || desired == null) {
            return false;
        }
        if (actual instanceof Number a && desired instanceof Number d) {
            return new BigDecimal(a.toString()).compareTo(new BigDecimal(d.toString())) == 0;
        }
        return Objects.equals(String.valueOf(actual), String.valueOf(desired));
    }

    private static BigDecimal toBigDecimal(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof BigDecimal bd) {
            return bd;
        }
        if (raw instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        try {
            return new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Candidate pickBetter(Candidate current, Candidate challenger) {
        if (challenger == null) {
            return current;
        }
        if (current == null) {
            return challenger;
        }
        int cmpDelta = challenger.totalDelta().compareTo(current.totalDelta());
        if (cmpDelta != 0) {
            return cmpDelta < 0 ? challenger : current;
        }
        return challenger.tieKey().compareTo(current.tieKey()) < 0 ? challenger : current;
    }

    private static CounterfactualResult toResult(boolean achieved, int iterations, Object originalOut, Candidate best) {
        StringBuilder sb = new StringBuilder("Alteração mínima encontrada: ");
        for (int i = 0; i < best.changes().size(); i++) {
            CounterfactualChange ch = best.changes().get(i);
            if (i > 0) {
                sb.append("; ");
            }
            sb.append(ch.fieldName()).append(": ")
                .append(formatValue(ch.originalValue()))
                .append(" -> ")
                .append(formatValue(ch.suggestedValue()));
        }
        return new CounterfactualResult(achieved, iterations, originalOut, best.achievedOutput(), best.changes(), sb.toString());
    }

    private static String formatValue(Object value) {
        if (value instanceof BigDecimal bd) {
            return bd.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(value);
    }

    private static final class IterationBudget {
        private final int max;
        private int used;

        IterationBudget(int max) {
            this.max = max;
        }

        boolean hasRemaining() {
            return used < max;
        }

        void consume() {
            used++;
        }
    }

    private record CandidateValue(Object value, BigDecimal delta) {
    }

    private record Candidate(Object achievedOutput, List<CounterfactualChange> changes, BigDecimal totalDelta, String tieKey) {
    }
}
