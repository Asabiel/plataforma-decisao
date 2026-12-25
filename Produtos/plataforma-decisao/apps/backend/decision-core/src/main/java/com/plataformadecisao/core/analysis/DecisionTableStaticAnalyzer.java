package com.plataformadecisao.core.analysis;

import com.plataformadecisao.core.diff.DecisionTableDiffCalculator;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.NumericValues;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Analisador estático puro para Tabelas de Decisão nativas (US-019, RN-020).
 * Detecta gaps numéricos (BigDecimal) e booleanos, overlaps, regras inalcançáveis e condições redundantes.
 */
public final class DecisionTableStaticAnalyzer {

    public static final String ENGINE_TYPE_NATIVE = "NATIVE";
    public static final int MAX_COMBINATIONS = 10_000;

    private DecisionTableStaticAnalyzer() {
    }

    public static StaticAnalysisReport analyze(
        EngineContract contract,
        DecisionTableDefinition table,
        Integer draftVersion,
        Instant analyzedAt
    ) {
        Objects.requireNonNull(contract, "contract é obrigatório.");
        Objects.requireNonNull(table, "table é obrigatório.");
        Objects.requireNonNull(analyzedAt, "analyzedAt é obrigatório.");

        List<RuleAnalysisFinding> findings = new ArrayList<>();
        List<String> limitedFields = new ArrayList<>();

        Map<String, InputFieldDefinition> inputTypes = new LinkedHashMap<>();
        contract.inputFields().forEach(f -> inputTypes.put(f.name(), f));

        List<DecisionRule> activeRules = table.rules().stream()
            .filter(DecisionRule::enabled)
            .filter(r -> !r.isFallback())
            .sorted(effectiveOrderComparator(table.hitPolicy()))
            .toList();

        boolean hasFallback = table.rules().stream()
            .filter(DecisionRule::enabled)
            .anyMatch(DecisionRule::isFallback);

        checkRedundantConditions(activeRules, findings);

        long pairCount = ((long) activeRules.size() * (activeRules.size() - 1)) / 2;
        if (pairCount > MAX_COMBINATIONS) {
            findings.add(new RuleAnalysisFinding(
                AnalysisFindingType.ANALYSIS_TRUNCATED,
                AnalysisSeverity.WARNING,
                null,
                null,
                "Tabela possui %d pares de regras (limite: %d); verificação cruzada foi limitada.".formatted(pairCount, MAX_COMBINATIONS),
                "Divida regras complexas ou desabilite linhas não utilizadas."
            ));
        } else {
            checkOverlapsAndUnreachable(activeRules, table.hitPolicy(), inputTypes, findings);
        }

        if (!hasFallback && !activeRules.isEmpty()) {
            checkGaps(activeRules, inputTypes, findings, limitedFields);
        }

        return StaticAnalysisReport.of(ENGINE_TYPE_NATIVE, draftVersion, analyzedAt, findings, limitedFields);
    }

    private static Comparator<DecisionRule> effectiveOrderComparator(HitPolicy hitPolicy) {
        if (hitPolicy == HitPolicy.PRIORITY) {
            return Comparator.comparingInt(DecisionRule::priority).reversed()
                .thenComparingInt(DecisionRule::order);
        }
        return Comparator.comparingInt(DecisionRule::order);
    }

    private static void checkRedundantConditions(List<DecisionRule> activeRules, List<RuleAnalysisFinding> findings) {
        for (DecisionRule rule : activeRules) {
            Map<String, Integer> fieldOccurrences = new HashMap<>();
            for (RuleCondition condition : rule.conditions()) {
                int count = fieldOccurrences.merge(condition.field(), 1, Integer::sum);
                if (count > 1 && condition.operator() == ConditionOperator.EQUALS) {
                    findings.add(new RuleAnalysisFinding(
                        AnalysisFindingType.REDUNDANT_CONDITION,
                        AnalysisSeverity.WARNING,
                        rule.id(),
                        condition.field(),
                        "A regra '%s' possui múltiplas condições sobre o campo '%s' incluindo EQUALS.".formatted(rule.id(), condition.field()),
                        "Simplifique mantendo apenas a condição necessária."
                    ));
                }
                if (condition.operator() == ConditionOperator.IN && condition.value() instanceof Collection<?> items) {
                    Set<String> seen = new HashSet<>();
                    boolean hasDup = false;
                    for (Object item : items) {
                        String key = normalizeValueKey(item);
                        if (!seen.add(key)) {
                            hasDup = true;
                        }
                    }
                    if (hasDup) {
                        findings.add(new RuleAnalysisFinding(
                            AnalysisFindingType.REDUNDANT_CONDITION,
                            AnalysisSeverity.WARNING,
                            rule.id(),
                            condition.field(),
                            "A regra '%s' contém valores duplicados no operador IN do campo '%s'.".formatted(rule.id(), condition.field()),
                            "Remova valores repetidos da lista IN."
                        ));
                    }
                }
            }
        }
    }

    private static void checkOverlapsAndUnreachable(
        List<DecisionRule> sortedActiveRules,
        HitPolicy hitPolicy,
        Map<String, InputFieldDefinition> inputTypes,
        List<RuleAnalysisFinding> findings
    ) {
        Set<String> unreachableIds = new HashSet<>();
        for (int i = 0; i < sortedActiveRules.size(); i++) {
            DecisionRule earlier = sortedActiveRules.get(i);
            if (unreachableIds.contains(earlier.id())) {
                continue;
            }
            for (int j = i + 1; j < sortedActiveRules.size(); j++) {
                DecisionRule later = sortedActiveRules.get(j);
                if (later.isFallback()) {
                    continue;
                }
                if (earlier.isFallback()) {
                    unreachableIds.add(later.id());
                    findings.add(new RuleAnalysisFinding(
                        AnalysisFindingType.UNREACHABLE_RULE,
                        AnalysisSeverity.ERROR,
                        later.id(),
                        null,
                        "A regra '%s' é inalcançável porque o fallback '%s' possui precedência superior.".formatted(later.id(), earlier.id()),
                        "Reduza a prioridade ou mova a linha fallback para o final da tabela."
                    ));
                    continue;
                }
                if (rulesSubsumed(earlier, later, inputTypes)) {
                    unreachableIds.add(later.id());
                    findings.add(new RuleAnalysisFinding(
                        AnalysisFindingType.UNREACHABLE_RULE,
                        AnalysisSeverity.ERROR,
                        later.id(),
                        null,
                        "A regra '%s' é inalcançável porque já é totalmente coberta por '%s'.".formatted(later.id(), earlier.id()),
                        "Remova a regra sombreada ou ajuste sua ordem/prioridade."
                    ));
                    continue;
                }
                if (rulesCanOverlap(earlier, later, inputTypes)) {
                    boolean sameOutputs = DecisionTableDiffCalculator.mapsEqual(earlier.outputs(), later.outputs());
                    boolean conflictPriority = hitPolicy == HitPolicy.PRIORITY
                        && earlier.priority() == later.priority()
                        && !sameOutputs;
                    AnalysisSeverity severity = conflictPriority ? AnalysisSeverity.ERROR : AnalysisSeverity.WARNING;
                    String msg = conflictPriority
                        ? "Sobreposição conflitante entre '%s' e '%s' com mesma prioridade (%d) e saídas diferentes.".formatted(earlier.id(), later.id(), earlier.priority())
                        : "Sobreposição entre '%s' e '%s' (resolvida por ordem/saída equivalente).".formatted(earlier.id(), later.id());
                    findings.add(new RuleAnalysisFinding(
                        AnalysisFindingType.OVERLAP,
                        severity,
                        later.id(),
                        null,
                        msg,
                        conflictPriority ? "Defina prioridades distintas ou torne as faixas mutuamente exclusivas." : "Confirme se a precedência configurada é intencional."
                    ));
                }
            }
        }
    }

    private static void checkGaps(
        List<DecisionRule> activeRules,
        Map<String, InputFieldDefinition> inputTypes,
        List<RuleAnalysisFinding> findings,
        List<String> limitedFields
    ) {
        List<DecisionRule> conditionalRules = activeRules.stream().filter(r -> !r.isFallback()).toList();
        Map<String, List<RuleCondition>> byField = new LinkedHashMap<>();
        for (DecisionRule rule : conditionalRules) {
            for (RuleCondition c : rule.conditions()) {
                byField.computeIfAbsent(c.field(), _ -> new ArrayList<>()).add(c);
            }
        }

        for (Map.Entry<String, List<RuleCondition>> entry : byField.entrySet()) {
            String fieldName = entry.getKey();
            InputFieldDefinition def = inputTypes.get(fieldName);
            if (def == null) {
                continue;
            }
            if (def.type() == FieldType.BOOLEAN) {
                checkBooleanGaps(fieldName, conditionalRules, findings);
            } else if (def.type() == FieldType.NUMBER) {
                checkNumericGaps(fieldName, conditionalRules, findings);
            } else {
                limitedFields.add(fieldName);
            }
        }
    }

    private static void checkBooleanGaps(
        String fieldName,
        List<DecisionRule> rules,
        List<RuleAnalysisFinding> findings
    ) {
        // Verifica apenas cobertura quando regras são univariadas nesse campo booleano
        boolean coversTrue = false;
        boolean coversFalse = false;
        for (DecisionRule rule : rules) {
            if (rule.conditions().size() != 1) {
                continue;
            }
            RuleCondition c = rule.conditions().getFirst();
            if (!c.field().equals(fieldName)) {
                continue;
            }
            if (c.operator() == ConditionOperator.EQUALS && Boolean.TRUE.equals(c.value())) {
                coversTrue = true;
            } else if (c.operator() == ConditionOperator.EQUALS && Boolean.FALSE.equals(c.value())) {
                coversFalse = true;
            } else if (c.operator() == ConditionOperator.NOT_EQUALS && Boolean.TRUE.equals(c.value())) {
                coversFalse = true;
            } else if (c.operator() == ConditionOperator.NOT_EQUALS && Boolean.FALSE.equals(c.value())) {
                coversTrue = true;
            }
        }
        if ((coversTrue || coversFalse) && !(coversTrue && coversFalse)) {
            String missing = coversTrue ? "false" : "true";
            findings.add(new RuleAnalysisFinding(
                AnalysisFindingType.GAP,
                AnalysisSeverity.ERROR,
                null,
                fieldName,
                "Lacuna booleana no campo '%s': o valor '%s' não é coberto por nenhuma regra nem fallback.".formatted(fieldName, missing),
                "Adicione uma regra cobrindo '%s' ou inclua uma linha fallback.".formatted(missing)
            ));
        }
    }

    private static void checkNumericGaps(
        String fieldName,
        List<DecisionRule> rules,
        List<RuleAnalysisFinding> findings
    ) {
        List<NumericInterval> covered = new ArrayList<>();
        for (DecisionRule rule : rules) {
            List<RuleCondition> onField = rule.conditions().stream()
                .filter(c -> c.field().equals(fieldName))
                .toList();
            if (onField.isEmpty() || onField.size() != rule.conditions().size()) {
                continue;
            }
            numericIntervalFor(onField).ifPresent(covered::add);
        }
        if (covered.isEmpty()) {
            return;
        }
        covered.sort(NumericInterval::compareStart);
        NumericInterval merged = covered.getFirst();
        if (merged.lower() != null) {
            findings.add(new RuleAnalysisFinding(
                AnalysisFindingType.GAP,
                AnalysisSeverity.ERROR,
                null,
                fieldName,
                "Lacuna numérica no campo '%s': valores abaixo de %s%s não possuem regra nem fallback."
                    .formatted(fieldName, merged.lowerInclusive() ? "" : "ou iguais a ", merged.lower().stripTrailingZeros().toPlainString()),
                "Adicione cobertura para valores inferiores ou inclua uma linha fallback."
            ));
        }
        for (int i = 1; i < covered.size(); i++) {
            NumericInterval next = covered.get(i);
            if (!merged.touchesOrOverlaps(next)) {
                String gapDesc = "%s%s, %s%s".formatted(
                    merged.upperInclusive() ? "(" : "[",
                    merged.upper().stripTrailingZeros().toPlainString(),
                    next.lower().stripTrailingZeros().toPlainString(),
                    next.lowerInclusive() ? ")" : "]"
                );
                findings.add(new RuleAnalysisFinding(
                    AnalysisFindingType.GAP,
                    AnalysisSeverity.ERROR,
                    null,
                    fieldName,
                    "Lacuna numérica no campo '%s': faixa descoberta %s sem linha fallback.".formatted(fieldName, gapDesc),
                    "Ajuste os limites das regras adjacentes ou inclua uma linha fallback."
                ));
                merged = next;
            } else {
                merged = merged.mergeUpper(next);
            }
        }
        if (merged.upper() != null) {
            findings.add(new RuleAnalysisFinding(
                AnalysisFindingType.GAP,
                AnalysisSeverity.ERROR,
                null,
                fieldName,
                "Lacuna numérica no campo '%s': valores acima de %s%s não possuem regra nem fallback."
                    .formatted(fieldName, merged.upperInclusive() ? "" : "ou iguais a ", merged.upper().stripTrailingZeros().toPlainString()),
                "Adicione cobertura para valores superiores ou inclua uma linha fallback."
            ));
        }
    }

    private static boolean rulesSubsumed(
        DecisionRule earlier,
        DecisionRule later,
        Map<String, InputFieldDefinition> inputTypes
    ) {
        if (earlier.conditions().isEmpty()) {
            return true;
        }
        for (RuleCondition ec : earlier.conditions()) {
            List<RuleCondition> matchingLater = later.conditions().stream()
                .filter(lc -> lc.field().equals(ec.field()))
                .toList();
            if (matchingLater.isEmpty()) {
                return false;
            }
            InputFieldDefinition def = inputTypes.get(ec.field());
            if (def != null && def.type() == FieldType.NUMBER) {
                Optional<NumericInterval> earlierInt = numericIntervalFor(List.of(ec));
                Optional<NumericInterval> laterInt = numericIntervalFor(matchingLater);
                if (earlierInt.isPresent() && laterInt.isPresent()) {
                    if (!earlierInt.get().contains(laterInt.get())) {
                        return false;
                    }
                    continue;
                }
            }
            boolean exactMatch = matchingLater.stream().anyMatch(lc ->
                lc.operator() == ec.operator() && NumericValues.scalarEquals(lc.value(), ec.value())
            );
            if (!exactMatch) {
                return false;
            }
        }
        return true;
    }

    private static boolean rulesCanOverlap(
        DecisionRule a,
        DecisionRule b,
        Map<String, InputFieldDefinition> inputTypes
    ) {
        Set<String> fields = new HashSet<>();
        a.conditions().forEach(c -> fields.add(c.field()));
        b.conditions().forEach(c -> fields.add(c.field()));
        for (String field : fields) {
            List<RuleCondition> ac = a.conditions().stream().filter(c -> c.field().equals(field)).toList();
            List<RuleCondition> bc = b.conditions().stream().filter(c -> c.field().equals(field)).toList();
            if (ac.isEmpty() || bc.isEmpty()) {
                continue;
            }
            InputFieldDefinition def = inputTypes.get(field);
            if (def != null && def.type() == FieldType.NUMBER) {
                Optional<NumericInterval> ai = numericIntervalFor(ac);
                Optional<NumericInterval> bi = numericIntervalFor(bc);
                if (ai.isPresent() && bi.isPresent() && !ai.get().intersects(bi.get())) {
                    return false;
                }
            } else if (def != null && def.type() == FieldType.BOOLEAN) {
                Boolean ab = booleanTarget(ac);
                Boolean bb = booleanTarget(bc);
                if (ab != null && bb != null && !ab.equals(bb)) {
                    return false;
                }
            } else if (disjointEquals(ac, bc)) {
                return false;
            }
        }
        return true;
    }

    private static Boolean booleanTarget(List<RuleCondition> conditions) {
        for (RuleCondition c : conditions) {
            if (c.operator() == ConditionOperator.EQUALS && c.value() instanceof Boolean b) {
                return b;
            }
            if (c.operator() == ConditionOperator.NOT_EQUALS && c.value() instanceof Boolean b) {
                return !b;
            }
        }
        return null;
    }

    private static boolean disjointEquals(List<RuleCondition> ac, List<RuleCondition> bc) {
        for (RuleCondition a : ac) {
            if (a.operator() != ConditionOperator.EQUALS) {
                continue;
            }
            for (RuleCondition b : bc) {
                if (b.operator() == ConditionOperator.EQUALS && !Objects.equals(a.value(), b.value())) {
                    return true;
                }
            }
        }
        return false;
    }

    static Optional<NumericInterval> numericIntervalFor(List<RuleCondition> conditions) {
        BigDecimal lower = null;
        boolean lowerInc = false;
        BigDecimal upper = null;
        boolean upperInc = false;
        for (RuleCondition c : conditions) {
            Optional<BigDecimal> bdOpt = NumericValues.toFiniteBigDecimal(c.value());
            if (bdOpt.isEmpty()) {
                return Optional.empty();
            }
            BigDecimal v = bdOpt.get();
            switch (c.operator()) {
                case GREATER_THAN -> {
                    if (lower == null || v.compareTo(lower) > 0 || (v.compareTo(lower) == 0 && lowerInc)) {
                        lower = v;
                        lowerInc = false;
                    }
                }
                case GREATER_OR_EQUAL -> {
                    if (lower == null || v.compareTo(lower) > 0) {
                        lower = v;
                        lowerInc = true;
                    }
                }
                case LESS_THAN -> {
                    if (upper == null || v.compareTo(upper) < 0 || (v.compareTo(upper) == 0 && upperInc)) {
                        upper = v;
                        upperInc = false;
                    }
                }
                case LESS_OR_EQUAL -> {
                    if (upper == null || v.compareTo(upper) < 0) {
                        upper = v;
                        upperInc = true;
                    }
                }
                case EQUALS -> {
                    if (lower == null || v.compareTo(lower) > 0) {
                        lower = v;
                        lowerInc = true;
                    }
                    if (upper == null || v.compareTo(upper) < 0) {
                        upper = v;
                        upperInc = true;
                    }
                }
                default -> {
                    return Optional.empty();
                }
            }
        }
        NumericInterval result = new NumericInterval(lower, lowerInc, upper, upperInc);
        return result.isEmpty() ? Optional.empty() : Optional.of(result);
    }

    private static String normalizeValueKey(Object item) {
        return NumericValues.toFiniteBigDecimal(item)
            .map(bd -> "N:" + bd.stripTrailingZeros().toPlainString())
            .orElseGet(() -> "O:" + Objects.toString(item));
    }

    record NumericInterval(BigDecimal lower, boolean lowerInclusive, BigDecimal upper, boolean upperInclusive) {

        boolean isEmpty() {
            if (lower == null || upper == null) {
                return false;
            }
            int cmp = lower.compareTo(upper);
            return cmp > 0 || (cmp == 0 && !(lowerInclusive && upperInclusive));
        }

        int compareStart(NumericInterval other) {
            if (this.lower == null && other.lower == null) {
                return 0;
            }
            if (this.lower == null) {
                return -1;
            }
            if (other.lower == null) {
                return 1;
            }
            int cmp = this.lower.compareTo(other.lower);
            if (cmp != 0) {
                return cmp;
            }
            return Boolean.compare(other.lowerInclusive, this.lowerInclusive);
        }

        boolean touchesOrOverlaps(NumericInterval next) {
            if (this.upper == null || next.lower == null) {
                return true;
            }
            int cmp = this.upper.compareTo(next.lower);
            return cmp > 0 || (cmp == 0 && (this.upperInclusive || next.lowerInclusive));
        }

        NumericInterval mergeUpper(NumericInterval next) {
            if (this.upper == null || next.upper == null) {
                return new NumericInterval(this.lower, this.lowerInclusive, null, false);
            }
            int cmp = next.upper.compareTo(this.upper);
            if (cmp > 0 || (cmp == 0 && next.upperInclusive)) {
                return new NumericInterval(this.lower, this.lowerInclusive, next.upper, next.upperInclusive);
            }
            return this;
        }

        boolean intersects(NumericInterval other) {
            boolean upperBeforeOtherLower = this.upper != null && other.lower != null
                && (this.upper.compareTo(other.lower) < 0
                || (this.upper.compareTo(other.lower) == 0 && !(this.upperInclusive && other.lowerInclusive)));
            boolean otherUpperBeforeLower = other.upper != null && this.lower != null
                && (other.upper.compareTo(this.lower) < 0
                || (other.upper.compareTo(this.lower) == 0 && !(other.upperInclusive && this.lowerInclusive)));
            return !upperBeforeOtherLower && !otherUpperBeforeLower;
        }

        boolean contains(NumericInterval inner) {
            boolean lowerOk;
            if (this.lower == null) {
                lowerOk = true;
            } else if (inner.lower == null) {
                lowerOk = false;
            } else {
                int cmp = inner.lower.compareTo(this.lower);
                lowerOk = cmp > 0 || (cmp == 0 && (this.lowerInclusive || !inner.lowerInclusive));
            }
            boolean upperOk;
            if (this.upper == null) {
                upperOk = true;
            } else if (inner.upper == null) {
                upperOk = false;
            } else {
                int cmp = inner.upper.compareTo(this.upper);
                upperOk = cmp < 0 || (cmp == 0 && (this.upperInclusive || !inner.upperInclusive));
            }
            return lowerOk && upperOk;
        }
    }
}
