package com.plataformadecisao.core.ml.onnx;

import com.plataformadecisao.core.ml.MlChecksum;
import com.plataformadecisao.core.ml.MlInferenceEngine;
import com.plataformadecisao.core.ml.MlModelFormat;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Avaliador determinístico puro Java para grafos ONNX lineares/afins ({@code Gemm}/{@code MatMul} + {@code Add} + {@code Sigmoid}) (US-028, RN-029).
 */
public final class OnnxModelEvaluator implements MlInferenceEngine {

    private final List<String> inputNames;
    private final String outputName;
    private final float[] weights;
    private final float bias;
    private final boolean applySigmoid;

    private OnnxModelEvaluator(List<String> inputNames, String outputName, float[] weights, float bias, boolean applySigmoid) {
        this.inputNames = inputNames;
        this.outputName = outputName;
        this.weights = weights;
        this.bias = bias;
        this.applySigmoid = applySigmoid;
    }

    public static OnnxModelEvaluator compile(byte[] onnxBytes) {
        String checksum = MlChecksum.computeSha256(onnxBytes);
        OnnxModelValidator.ParsedOnnxModel parsed = OnnxModelValidator.parseAndValidate("runtime", 1, onnxBytes, checksum);
        OnnxModelValidator.ParsedGraph graph = parsed.graph();
        float[] weights = graph.initializers().getOrDefault("weights", new float[0]);
        float[] biasArr = graph.initializers().getOrDefault("bias", new float[]{0.0f});
        float bias = biasArr.length > 0 ? biasArr[0] : 0.0f;
        boolean sigmoid = graph.nodeOps().stream().anyMatch(op -> "Sigmoid".equalsIgnoreCase(op));
        return new OnnxModelEvaluator(graph.inputs(), graph.outputs().getFirst(), weights, bias, sigmoid);
    }

    @Override
    public MlModelFormat format() {
        return MlModelFormat.ONNX;
    }

    @Override
    public Map<String, Object> predict(Map<String, Object> inputs) {
        Map<String, Object> safe = inputs == null ? Map.of() : inputs;
        double sum = bias;
        for (int i = 0; i < inputNames.size(); i++) {
            double feature = toDouble(safe.get(inputNames.get(i)));
            double w = i < weights.length ? weights[i] : 1.0d;
            sum += feature * w;
        }
        double score = applySigmoid ? (1.0d / (1.0d + Math.exp(-sum))) : sum;
        BigDecimal rounded = BigDecimal.valueOf(score).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(outputName, rounded);
        return out;
    }

    private static double toDouble(Object raw) {
        if (raw == null) {
            return 0.0d;
        }
        if (raw instanceof Number n) {
            return n.doubleValue();
        }
        return Double.parseDouble(String.valueOf(raw).trim());
    }
}
