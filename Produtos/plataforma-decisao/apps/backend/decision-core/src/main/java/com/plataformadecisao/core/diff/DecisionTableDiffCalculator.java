package com.plataformadecisao.core.diff;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.NumericValues;
import com.plataformadecisao.core.rule.RuleCondition;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Calculador determinístico de diff estrutural entre duas versões de contrato + tabela de decisão
 * nativa usando {@code rule.id} como chave de correlação e {@code BigDecimal.compareTo} para números (RN-019).
 */
public final class DecisionTableDiffCalculator {

    private DecisionTableDiffCalculator() {
    }

    public static VersionDiffResult compare(
        EngineContract beforeContract,
        DecisionTableDefinition beforeTable,
        EngineContract afterContract,
        DecisionTableDefinition afterTable
    ) {
        Objects.requireNonNull(beforeContract, "beforeContract é obrigatório.");
        Objects.requireNonNull(beforeTable, "beforeTable é obrigatório.");
        Objects.requireNonNull(afterContract, "afterContract é obrigatório.");
        Objects.requireNonNull(afterTable, "afterTable é obrigatório.");

        List<ContractFieldDiff> contractDiffs = new ArrayList<>();
        diffInputFields(beforeContract.inputFields(), afterContract.inputFields(), contractDiffs);
        diffOutputFields(beforeContract.outputFields(), afterContract.outputFields(), contractDiffs);

        List<RuleRowDiff> ruleDiffs = diffRules(beforeTable.rules(), afterTable.rules());

        boolean hitPolicyChanged = beforeTable.hitPolicy() != afterTable.hitPolicy();
        boolean defaultOutputChanged = !mapsEqual(beforeTable.defaultOutput(), afterTable.defaultOutput());
        boolean anyContractChanged = contractDiffs.stream().anyMatch(d -> d.changeType() != DiffChangeType.UNCHANGED);
        boolean anyRuleChanged = ruleDiffs.stream().anyMatch(d -> d.changeType() != DiffChangeType.UNCHANGED);

        return new VersionDiffResult(
            hitPolicyChanged || defaultOutputChanged || anyContractChanged || anyRuleChanged,
            hitPolicyChanged,
            beforeTable.hitPolicy(),
            afterTable.hitPolicy(),
            defaultOutputChanged,
            beforeTable.defaultOutput(),
            afterTable.defaultOutput(),
            contractDiffs,
            ruleDiffs
        );
    }

    private static void diffInputFields(
        List<InputFieldDefinition> before,
        List<InputFieldDefinition> after,
        List<ContractFieldDiff> target
    ) {
        Map<String, InputFieldDefinition> beforeMap = new LinkedHashMap<>();
        before.forEach(f -> beforeMap.put(f.name(), f));
        Map<String, InputFieldDefinition> afterMap = new LinkedHashMap<>();
        after.forEach(f -> afterMap.put(f.name(), f));

        Set<String> allKeys = new LinkedHashSet<>();
        allKeys.addAll(beforeMap.keySet());
        allKeys.addAll(afterMap.keySet());

        for (String key : allKeys) {
            InputFieldDefinition b = beforeMap.get(key);
            InputFieldDefinition a = afterMap.get(key);
            if (b == null) {
                target.add(new ContractFieldDiff("INPUT", key, DiffChangeType.ADDED, null, summarizeInput(a), List.of("added")));
            } else if (a == null) {
                target.add(new ContractFieldDiff("INPUT", key, DiffChangeType.REMOVED, summarizeInput(b), null, List.of("removed")));
            } else {
                List<String> changes = new ArrayList<>();
                if (b.type() != a.type()) {
                    changes.add("type");
                }
                if (b.required() != a.required()) {
                    changes.add("required");
                }
                if (!Objects.equals(b.description(), a.description())) {
                    changes.add("description");
                }
                target.add(new ContractFieldDiff(
                    "INPUT",
                    key,
                    changes.isEmpty() ? DiffChangeType.UNCHANGED : DiffChangeType.MODIFIED,
                    summarizeInput(b),
                    summarizeInput(a),
                    changes
                ));
            }
        }
    }

    private static void diffOutputFields(
        List<OutputFieldDefinition> before,
        List<OutputFieldDefinition> after,
        List<ContractFieldDiff> target
    ) {
        Map<String, OutputFieldDefinition> beforeMap = new LinkedHashMap<>();
        before.forEach(f -> beforeMap.put(f.name(), f));
        Map<String, OutputFieldDefinition> afterMap = new LinkedHashMap<>();
        after.forEach(f -> afterMap.put(f.name(), f));

        Set<String> allKeys = new LinkedHashSet<>();
        allKeys.addAll(beforeMap.keySet());
        allKeys.addAll(afterMap.keySet());

        for (String key : allKeys) {
            OutputFieldDefinition b = beforeMap.get(key);
            OutputFieldDefinition a = afterMap.get(key);
            if (b == null) {
                target.add(new ContractFieldDiff("OUTPUT", key, DiffChangeType.ADDED, null, summarizeOutput(a), List.of("added")));
            } else if (a == null) {
                target.add(new ContractFieldDiff("OUTPUT", key, DiffChangeType.REMOVED, summarizeOutput(b), null, List.of("removed")));
            } else {
                List<String> changes = new ArrayList<>();
                if (b.type() != a.type()) {
                    changes.add("type");
                }
                if (!Objects.equals(b.description(), a.description())) {
                    changes.add("description");
                }
                target.add(new ContractFieldDiff(
                    "OUTPUT",
                    key,
                    changes.isEmpty() ? DiffChangeType.UNCHANGED : DiffChangeType.MODIFIED,
                    summarizeOutput(b),
                    summarizeOutput(a),
                    changes
                ));
            }
        }
    }

    private static List<RuleRowDiff> diffRules(List<DecisionRule> before, List<DecisionRule> after) {
        Map<String, DecisionRule> beforeMap = new LinkedHashMap<>();
        before.forEach(r -> beforeMap.put(r.id(), r));
        Map<String, DecisionRule> afterMap = new LinkedHashMap<>();
        after.forEach(r -> afterMap.put(r.id(), r));

        Set<String> allIds = new LinkedHashSet<>();
        allIds.addAll(beforeMap.keySet());
        allIds.addAll(afterMap.keySet());

        List<RuleRowDiff> diffs = new ArrayList<>(allIds.size());
        for (String ruleId : allIds) {
            DecisionRule b = beforeMap.get(ruleId);
            DecisionRule a = afterMap.get(ruleId);
            if (b == null) {
                diffs.add(new RuleRowDiff(ruleId, DiffChangeType.ADDED, null, a, List.of("added")));
            } else if (a == null) {
                diffs.add(new RuleRowDiff(ruleId, DiffChangeType.REMOVED, b, null, List.of("removed")));
            } else {
                List<String> changed = compareRuleAttributes(b, a);
                diffs.add(new RuleRowDiff(
                    ruleId,
                    changed.isEmpty() ? DiffChangeType.UNCHANGED : DiffChangeType.MODIFIED,
                    b,
                    a,
                    changed
                ));
            }
        }
        return diffs;
    }

    private static List<String> compareRuleAttributes(DecisionRule b, DecisionRule a) {
        List<String> changed = new ArrayList<>();
        if (b.order() != a.order()) {
            changed.add("order");
        }
        if (b.priority() != a.priority()) {
            changed.add("priority");
        }
        if (b.enabled() != a.enabled()) {
            changed.add("enabled");
        }
        if (!Objects.equals(b.description(), a.description())) {
            changed.add("description");
        }
        if (!conditionsEqual(b.conditions(), a.conditions())) {
            changed.add("conditions");
        }
        if (!mapsEqual(b.outputs(), a.outputs())) {
            changed.add("outputs");
        }
        return changed;
    }

    private static boolean conditionsEqual(List<RuleCondition> left, List<RuleCondition> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (int i = 0; i < left.size(); i++) {
            RuleCondition lc = left.get(i);
            RuleCondition rc = right.get(i);
            if (!Objects.equals(lc.field(), rc.field())
                || lc.operator() != rc.operator()
                || !valuesEqual(lc.value(), rc.value())) {
                return false;
            }
        }
        return true;
    }

    public static boolean mapsEqual(Map<String, Object> left, Map<String, Object> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (Map.Entry<String, Object> entry : left.entrySet()) {
            if (!right.containsKey(entry.getKey())) {
                return false;
            }
            if (!valuesEqual(entry.getValue(), right.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    private static boolean valuesEqual(Object left, Object right) {
        if (left instanceof Collection<?> lc && right instanceof Collection<?> rc) {
            if (lc.size() != rc.size()) {
                return false;
            }
            List<?> ll = List.copyOf(lc);
            List<?> rl = List.copyOf(rc);
            for (int i = 0; i < ll.size(); i++) {
                if (!valuesEqual(ll.get(i), rl.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return NumericValues.scalarEquals(left, right);
    }

    private static String summarizeInput(InputFieldDefinition field) {
        return "%s (%s)".formatted(field.type().name(), field.required() ? "obrigatório" : "opcional");
    }

    private static String summarizeOutput(OutputFieldDefinition field) {
        return field.type().name();
    }
}
