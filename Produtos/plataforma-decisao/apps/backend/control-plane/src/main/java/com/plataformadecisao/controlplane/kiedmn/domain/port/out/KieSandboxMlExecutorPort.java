package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.core.ml.AppliedModelInfo;
import java.util.List;
import java.util.Map;

/**
 * Porta para pré-execução de modelos ML (`PMML`/`ONNX`) vinculados no Sandbox DMN (US-028 CA-05).
 */
public interface KieSandboxMlExecutorPort {

    KieSandboxMlExecutionResult executeKieBindings(String engineKey, Map<String, Object> input);

    record KieSandboxMlExecutionResult(Map<String, Object> enrichedInput, List<AppliedModelInfo> appliedModels) {
        public static KieSandboxMlExecutionResult passthrough(Map<String, Object> input) {
            return new KieSandboxMlExecutionResult(input == null ? Map.of() : input, List.of());
        }
    }

    KieSandboxMlExecutorPort NOOP = (engineKey, input) -> KieSandboxMlExecutionResult.passthrough(input);
}
