package com.plataformadecisao.controlplane.mlregistry.adapter.out.sandbox;

import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieSandboxMlExecutorPort;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelBindingService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelRegistryService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelRegistryService.DownloadedArtifact;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.SandboxMlExecutorPort;
import com.plataformadecisao.core.ml.AppliedModelInfo;
import com.plataformadecisao.core.ml.MlInferenceEngine;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.onnx.OnnxModelEvaluator;
import com.plataformadecisao.core.ml.pmml.PmmlModelEvaluator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Executa modelos ML vinculados (`ONNX`/`PMML`) durante simulações no Sandbox (US-028 CA-05).
 */
@Component
public class ControlPlaneSandboxMlExecutorAdapter implements SandboxMlExecutorPort, KieSandboxMlExecutorPort {

    private static final Logger log = LoggerFactory.getLogger(ControlPlaneSandboxMlExecutorAdapter.class);

    private final MlModelBindingService bindingService;
    private final MlModelRegistryService registryService;

    public ControlPlaneSandboxMlExecutorAdapter(
        MlModelBindingService bindingService,
        MlModelRegistryService registryService
    ) {
        this.bindingService = bindingService;
        this.registryService = registryService;
    }

    @Override
    public SandboxMlExecutionResult executeBindings(String engineKey, Map<String, Object> input) {
        MlRunResult result = execute("NATIVE", engineKey, input);
        return new SandboxMlExecutionResult(result.enrichedInput(), result.appliedModels());
    }

    @Override
    public KieSandboxMlExecutionResult executeKieBindings(String engineKey, Map<String, Object> input) {
        MlRunResult result = execute("APACHE_KIE_DMN", engineKey, input);
        return new KieSandboxMlExecutionResult(result.enrichedInput(), result.appliedModels());
    }

    private MlRunResult execute(String engineType, String engineKey, Map<String, Object> input) {
        List<MlModelBinding> bindings = bindingService.getBindings(engineType, engineKey);
        if (bindings == null || bindings.isEmpty()) {
            return new MlRunResult(input == null ? Map.of() : input, List.of());
        }

        Map<String, Object> enriched = new LinkedHashMap<>(input == null ? Map.of() : input);
        List<AppliedModelInfo> applied = new ArrayList<>();

        for (MlModelBinding binding : bindings) {
            if (!binding.enabled()) {
                continue;
            }
            long startNs = System.nanoTime();
            try {
                DownloadedArtifact artifact = registryService.downloadArtifact(binding.modelKey(), binding.modelVersion());
                MlInferenceEngine engine = binding.format() == MlModelFormat.PMML
                    ? PmmlModelEvaluator.compile(artifact.content())
                    : OnnxModelEvaluator.compile(artifact.content());

                Map<String, Object> modelInput = new LinkedHashMap<>();
                for (Map.Entry<String, String> entry : binding.inputMapping().entrySet()) {
                    if (enriched.containsKey(entry.getKey())) {
                        modelInput.put(entry.getValue(), enriched.get(entry.getKey()));
                    }
                }
                Map<String, Object> modelOutput = engine.predict(modelInput);
                for (Map.Entry<String, String> entry : binding.outputMapping().entrySet()) {
                    if (modelOutput.containsKey(entry.getKey())) {
                        enriched.put(entry.getValue(), modelOutput.get(entry.getKey()));
                    }
                }
                long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
                applied.add(new AppliedModelInfo(binding.modelKey(), binding.modelVersion(), binding.format(), latencyMs, modelOutput, false));
            } catch (Exception ex) {
                long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
                log.warn("Falha ao executar modelo ML {} v{} no Sandbox ({}): {}",
                    binding.modelKey(), binding.modelVersion(), engineKey, ex.getMessage());
                if (binding.failClosed()) {
                    throw ex instanceof RuntimeException re ? re : new IllegalStateException(ex.getMessage(), ex);
                }
                applied.add(new AppliedModelInfo(binding.modelKey(), binding.modelVersion(), binding.format(), latencyMs, Map.of(), true));
            }
        }
        return new MlRunResult(enriched, applied);
    }

    private record MlRunResult(Map<String, Object> enrichedInput, List<AppliedModelInfo> appliedModels) {
    }
}
