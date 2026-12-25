package com.plataformadecisao.runtime.ml.application.service;

import com.plataformadecisao.core.ml.AppliedModelInfo;
import com.plataformadecisao.core.ml.MlChecksum;
import com.plataformadecisao.core.ml.MlInferenceEngine;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.onnx.OnnxModelEvaluator;
import com.plataformadecisao.runtime.ml.domain.exception.MlModelNotReadyException;
import com.plataformadecisao.runtime.ml.domain.port.MlArtifactFetchPort;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Execução híbrida determinística de modelos {@code ONNX} em memória no {@code engine-runtime} (US-028, RN-008, RN-029).
 * Cacheia modelos pré-compilados por {@code modelKey:version} com verificação SHA-256 obrigatória.
 */
public class MlModelExecutionService {

    public static final MlModelExecutionService NOOP = new MlModelExecutionService(MlArtifactFetchPort.NOOP, "default", "noop");

    private final MlArtifactFetchPort fetchPort;
    private final String tenantId;
    private final String engineKey;
    private final AtomicReference<List<MlModelBinding>> bindingsRef = new AtomicReference<>(List.of());
    private final ConcurrentHashMap<String, MlInferenceEngine> modelCache = new ConcurrentHashMap<>();

    public MlModelExecutionService(MlArtifactFetchPort fetchPort, String tenantId, String engineKey) {
        this.fetchPort = fetchPort == null ? MlArtifactFetchPort.NOOP : fetchPort;
        this.tenantId = (tenantId == null || tenantId.isBlank()) ? "default" : tenantId.trim();
        this.engineKey = engineKey;
    }

    public record MlExecutionOutcome(Map<String, Object> enrichedInput, List<AppliedModelInfo> appliedModels) {
    }

    public void updateBindings(List<MlModelBinding> bindings) {
        bindingsRef.set(bindings == null ? List.of() : List.copyOf(bindings));
    }

    public void loadModel(String modelKey, int modelVersion, MlModelFormat format, byte[] bytes, String expectedChecksumSha256) {
        if (format != MlModelFormat.ONNX) {
            throw new IllegalArgumentException("engine-runtime nativo suporta apenas modelos ONNX.");
        }
        if (!MlChecksum.verifySha256(bytes, expectedChecksumSha256)) {
            throw new IllegalArgumentException("Checksum SHA-256 divergente para modelo " + modelKey + ":" + modelVersion);
        }
        MlInferenceEngine compiled = OnnxModelEvaluator.compile(bytes);
        modelCache.put(cacheKey(modelKey, modelVersion), compiled);
    }

    public void evictModel(String modelKey, int modelVersion) {
        modelCache.remove(cacheKey(modelKey, modelVersion));
    }

    public void refreshFromControlPlane() {
        List<MlModelBinding> fetched = fetchPort.fetchBindings(tenantId, engineKey);
        updateBindings(fetched);
        for (MlModelBinding b : fetched) {
            if (!b.enabled() || b.format() != MlModelFormat.ONNX) {
                continue;
            }
            String key = cacheKey(b.modelKey(), b.modelVersion());
            if (!modelCache.containsKey(key)) {
                MlArtifactFetchPort.FetchedArtifact artifact = fetchPort.fetchArtifact(tenantId, b.modelKey(), b.modelVersion());
                if (artifact != null && artifact.content() != null && MlChecksum.verifySha256(artifact.content(), artifact.checksumSha256())) {
                    modelCache.put(key, OnnxModelEvaluator.compile(artifact.content()));
                }
            }
        }
    }

    public MlExecutionOutcome execute(Map<String, Object> input) {
        List<MlModelBinding> bindings = bindingsRef.get();
        if (bindings.isEmpty()) {
            return new MlExecutionOutcome(input == null ? Map.of() : input, List.of());
        }
        Map<String, Object> working = new LinkedHashMap<>(input == null ? Map.of() : input);
        List<AppliedModelInfo> applied = new ArrayList<>();

        for (MlModelBinding binding : bindings) {
            if (!binding.enabled()) {
                continue;
            }
            MlInferenceEngine engine = modelCache.get(cacheKey(binding.modelKey(), binding.modelVersion()));
            if (engine == null) {
                if (binding.failClosed()) {
                    throw new MlModelNotReadyException(
                        "Modelo ML obrigatório não está carregado: " + binding.modelKey() + ":" + binding.modelVersion()
                    );
                }
                applied.add(new AppliedModelInfo(binding.modelKey(), binding.modelVersion(), binding.format(), 0L, Map.of(), true));
                continue;
            }
            Map<String, Object> modelInputs = new LinkedHashMap<>();
            binding.inputMapping().forEach((sourceField, modelField) -> {
                if (working.containsKey(sourceField)) {
                    modelInputs.put(modelField, working.get(sourceField));
                }
            });
            long started = System.nanoTime();
            Map<String, Object> rawOutputs = engine.predict(modelInputs);
            long latencyMs = Math.max(0L, (System.nanoTime() - started) / 1_000_000L);
            Map<String, Object> mappedOutputs = new LinkedHashMap<>();
            binding.outputMapping().forEach((modelOutField, targetField) -> {
                if (rawOutputs.containsKey(modelOutField)) {
                    Object value = rawOutputs.get(modelOutField);
                    working.put(targetField, value);
                    mappedOutputs.put(targetField, value);
                }
            });
            applied.add(new AppliedModelInfo(binding.modelKey(), binding.modelVersion(), binding.format(), latencyMs, mappedOutputs, false));
        }

        return new MlExecutionOutcome(working, applied);
    }

    private static String cacheKey(String modelKey, int version) {
        return modelKey + ":" + version;
    }
}
