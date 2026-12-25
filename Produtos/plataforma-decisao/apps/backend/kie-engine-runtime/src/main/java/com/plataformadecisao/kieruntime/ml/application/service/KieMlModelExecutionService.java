package com.plataformadecisao.kieruntime.ml.application.service;

import com.plataformadecisao.core.ml.AppliedModelInfo;
import com.plataformadecisao.core.ml.MlChecksum;
import com.plataformadecisao.core.ml.MlInferenceEngine;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.onnx.OnnxModelEvaluator;
import com.plataformadecisao.core.ml.pmml.PmmlModelEvaluator;
import com.plataformadecisao.kieruntime.ml.domain.exception.KieMlModelNotReadyException;
import com.plataformadecisao.kieruntime.ml.domain.port.KieMlArtifactFetchPort;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Execução híbrida determinística de modelos {@code PMML} e {@code ONNX} em memória no {@code kie-engine-runtime} (US-028, RN-008, RN-029).
 */
public class KieMlModelExecutionService {

    public static final KieMlModelExecutionService NOOP = new KieMlModelExecutionService(KieMlArtifactFetchPort.NOOP, "default", "noop");

    private final KieMlArtifactFetchPort fetchPort;
    private final String tenantId;
    private final String engineKey;
    private final AtomicReference<List<MlModelBinding>> bindingsRef = new AtomicReference<>(List.of());
    private final ConcurrentHashMap<String, MlInferenceEngine> modelCache = new ConcurrentHashMap<>();

    public KieMlModelExecutionService(KieMlArtifactFetchPort fetchPort, String tenantId, String engineKey) {
        this.fetchPort = fetchPort == null ? KieMlArtifactFetchPort.NOOP : fetchPort;
        this.tenantId = (tenantId == null || tenantId.isBlank()) ? "default" : tenantId.trim();
        this.engineKey = engineKey;
    }

    public record MlExecutionOutcome(Map<String, Object> enrichedInput, List<AppliedModelInfo> appliedModels) {
    }

    public void updateBindings(List<MlModelBinding> bindings) {
        bindingsRef.set(bindings == null ? List.of() : List.copyOf(bindings));
    }

    public void loadModel(String modelKey, int modelVersion, MlModelFormat format, byte[] bytes, String expectedChecksumSha256) {
        if (!MlChecksum.verifySha256(bytes, expectedChecksumSha256)) {
            throw new IllegalArgumentException("Checksum SHA-256 divergente para modelo " + modelKey + ":" + modelVersion);
        }
        MlInferenceEngine compiled = format == MlModelFormat.PMML
            ? PmmlModelEvaluator.compile(bytes)
            : OnnxModelEvaluator.compile(bytes);
        modelCache.put(cacheKey(modelKey, modelVersion), compiled);
    }

    public void evictModel(String modelKey, int modelVersion) {
        modelCache.remove(cacheKey(modelKey, modelVersion));
    }

    public void refreshFromControlPlane() {
        List<MlModelBinding> fetched = fetchPort.fetchBindings(tenantId, engineKey);
        updateBindings(fetched);
        for (MlModelBinding b : fetched) {
            if (!b.enabled()) {
                continue;
            }
            String key = cacheKey(b.modelKey(), b.modelVersion());
            if (!modelCache.containsKey(key)) {
                KieMlArtifactFetchPort.FetchedArtifact artifact = fetchPort.fetchArtifact(tenantId, b.modelKey(), b.modelVersion());
                if (artifact != null && artifact.content() != null && MlChecksum.verifySha256(artifact.content(), artifact.checksumSha256())) {
                    loadModel(b.modelKey(), b.modelVersion(), b.format(), artifact.content(), artifact.checksumSha256());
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
                    throw new KieMlModelNotReadyException(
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
