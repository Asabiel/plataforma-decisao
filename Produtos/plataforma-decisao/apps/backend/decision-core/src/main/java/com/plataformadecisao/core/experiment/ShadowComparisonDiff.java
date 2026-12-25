package com.plataformadecisao.core.experiment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Compara resultados entre variantes Champion e Challenger no modo SHADOW (RN-023).
 */
public final class ShadowComparisonDiff {

    private ShadowComparisonDiff() {
    }

    public static ShadowDiffResult compare(
        Map<String, Object> championOutput,
        Map<String, Object> challengerOutput,
        boolean championMatched,
        boolean challengerMatched,
        String championRuleId,
        String challengerRuleId
    ) {
        List<String> diffFields = new ArrayList<>();
        if (championMatched != challengerMatched) {
            diffFields.add("_matched");
        }
        if (!Objects.equals(championRuleId, challengerRuleId)) {
            diffFields.add("_appliedRuleId");
        }
        Map<String, Object> left = championOutput == null ? Map.of() : championOutput;
        Map<String, Object> right = challengerOutput == null ? Map.of() : challengerOutput;
        Set<String> allKeys = new LinkedHashSet<>(left.keySet());
        allKeys.addAll(right.keySet());
        for (String key : allKeys) {
            if (!Objects.equals(left.get(key), right.get(key))) {
                diffFields.add(key);
            }
        }
        Collections.sort(diffFields);
        return new ShadowDiffResult(!diffFields.isEmpty(), List.copyOf(diffFields));
    }

    public record ShadowDiffResult(boolean divergent, List<String> diffFields) {
        public ShadowDiffResult {
            diffFields = diffFields == null ? List.of() : List.copyOf(diffFields);
        }
    }
}
