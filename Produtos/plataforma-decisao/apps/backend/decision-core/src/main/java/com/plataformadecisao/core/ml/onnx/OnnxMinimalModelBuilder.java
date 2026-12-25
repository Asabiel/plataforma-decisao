package com.plataformadecisao.core.ml.onnx;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Construtor utilitário de artefatos binários Protobuf {@code ModelProto} ONNX mínimos e válidos (US-028).
 */
public final class OnnxMinimalModelBuilder {

    private OnnxMinimalModelBuilder() {
    }

    public static byte[] buildLinearModel(
        String graphName,
        List<String> inputNames,
        String outputName,
        float[] weights,
        float bias,
        boolean applySigmoid
    ) {
        ByteArrayOutputStream graph = new ByteArrayOutputStream();
        writeString(graph, 2, graphName);
        writeNode(graph, "Gemm");
        if (applySigmoid) {
            writeNode(graph, "Sigmoid");
        }
        writeFloatTensor(graph, "weights", weights);
        writeFloatTensor(graph, "bias", new float[]{bias});
        for (String input : inputNames) {
            writeValueInfo(graph, 11, input);
        }
        writeValueInfo(graph, 12, outputName);

        ByteArrayOutputStream model = new ByteArrayOutputStream();
        writeVarintField(model, 1, 8L); // ir_version = 8
        writeString(model, 2, "plataforma-decisao-onnx");
        writeBytes(model, 7, graph.toByteArray());
        return model.toByteArray();
    }

    private static void writeNode(ByteArrayOutputStream out, String opType) {
        ByteArrayOutputStream node = new ByteArrayOutputStream();
        writeString(node, 4, opType);
        writeBytes(out, 1, node.toByteArray());
    }

    private static void writeValueInfo(ByteArrayOutputStream out, int fieldNumber, String name) {
        ByteArrayOutputStream vi = new ByteArrayOutputStream();
        writeString(vi, 1, name);
        writeBytes(out, fieldNumber, vi.toByteArray());
    }

    private static void writeFloatTensor(ByteArrayOutputStream out, String name, float[] values) {
        ByteArrayOutputStream tensor = new ByteArrayOutputStream();
        writeString(tensor, 8, name);
        ByteBuffer buf = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : values) {
            buf.putFloat(v);
        }
        writeBytes(tensor, 9, buf.array());
        writeBytes(out, 5, tensor.toByteArray());
    }

    private static void writeVarintField(ByteArrayOutputStream out, int fieldNumber, long value) {
        writeVarint(out, ((long) fieldNumber << 3));
        writeVarint(out, value);
    }

    private static void writeString(ByteArrayOutputStream out, int fieldNumber, String value) {
        writeBytes(out, fieldNumber, value.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeBytes(ByteArrayOutputStream out, int fieldNumber, byte[] bytes) {
        writeVarint(out, ((long) fieldNumber << 3) | 2L);
        writeVarint(out, bytes.length);
        out.write(bytes, 0, bytes.length);
    }

    private static void writeVarint(ByteArrayOutputStream out, long value) {
        long v = value;
        while ((v & ~0x7FL) != 0) {
            out.write((int) ((v & 0x7F) | 0x80));
            v >>>= 7;
        }
        out.write((int) v);
    }
}
