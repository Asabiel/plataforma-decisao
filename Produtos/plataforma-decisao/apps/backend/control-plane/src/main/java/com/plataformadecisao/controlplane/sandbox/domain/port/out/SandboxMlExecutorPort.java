package com.plataformadecisao.controlplane.sandbox.domain.port.out;

import com.plataformadecisao.core.ml.AppliedModelInfo;
import java.util.List;
import java.util.Map;

/**
 * Porta para pré-execução de modelos ML vinculados no Sandbox nativo (US-028 CA-05).
 */
public interface SandboxMlExecutorPort {

    SandboxMlExecutionResult executeBindings(String engineKey, Map<String, Object> input);

    record SandboxMlExecutionResult(Map<String, Object> enrichedInput, List<AppliedModelInfo> appliedModels) {
        public static SandboxMlExecutionResult passthrough(Map<String, Object> input) {
            return new SandboxMlExecutionResult(input == null ? Map.of() : input, List.of());
        }
    }

    SandboxMlExecutorPort NOOP = (engineKey, input) -> SandboxMlExecutionResult.passthrough(input);
}
