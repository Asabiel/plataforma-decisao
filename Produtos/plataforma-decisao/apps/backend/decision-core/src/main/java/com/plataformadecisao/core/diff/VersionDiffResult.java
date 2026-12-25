package com.plataformadecisao.core.diff;

import com.plataformadecisao.core.rule.HitPolicy;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Resultado completo do diff estrutural entre duas versões de motor nativo (US-018, RN-019).
 */
public record VersionDiffResult(
    boolean hasDifferences,
    boolean hitPolicyChanged,
    HitPolicy beforeHitPolicy,
    HitPolicy afterHitPolicy,
    boolean defaultOutputChanged,
    Map<String, Object> beforeDefaultOutput,
    Map<String, Object> afterDefaultOutput,
    List<ContractFieldDiff> contractDiffs,
    List<RuleRowDiff> ruleDiffs
) {
    public VersionDiffResult {
        Objects.requireNonNull(beforeHitPolicy, "beforeHitPolicy é obrigatório.");
        Objects.requireNonNull(afterHitPolicy, "afterHitPolicy é obrigatório.");
        beforeDefaultOutput = beforeDefaultOutput == null ? Map.of() : Map.copyOf(beforeDefaultOutput);
        afterDefaultOutput = afterDefaultOutput == null ? Map.of() : Map.copyOf(afterDefaultOutput);
        contractDiffs = contractDiffs == null ? List.of() : List.copyOf(contractDiffs);
        ruleDiffs = ruleDiffs == null ? List.of() : List.copyOf(ruleDiffs);
    }
}
