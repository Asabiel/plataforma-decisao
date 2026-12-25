package com.plataformadecisao.core.ml.onnx;

import com.plataformadecisao.core.ml.MlFieldSchema;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.MlModelMetadata;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser e validador estrutural Protobuf wire-format puro Java para {@code ModelProto} ONNX (US-028, RN-029).
 * Evita acoplamento JNI nativo frágil em ambientes Windows/JDK 25 mantendo validação binária real.
 */
public final class OnnxModelValidator {

    private OnnxModelValidator() {
    }

    public static ParsedOnnxModel parseAndValidate(String modelKey, int versionNumber, byte[] onnxBytes, String checksumSha256) {
        if (onnxBytes == null || onnxBytes.length < 4) {
            throw new IllegalArgumentException("Artefato ONNX vazio ou truncado.");
        }
        long irVersion = 0;
        String producerName = "onnx";
        ParsedGraph graph = null;

        ProtoReader reader = new ProtoReader(onnxBytes, 0, onnxBytes.length);
        while (reader.hasRemaining()) {
            int tag = reader.readVarint32();
            int fieldNumber = tag >>> 3;
            int wireType = tag & 0x07;
            if (fieldNumber == 0) {
                throw new IllegalArgumentException("Artefato ONNX inválido: tag protobuf com fieldNumber zero.");
            }
            switch (fieldNumber) {
                case 1 -> {
                    if (wireType != 0) {
                        throw new IllegalArgumentException("Campo ir_version inválido no ModelProto ONNX.");
                    }
                    irVersion = reader.readVarint64();
                }
                case 2 -> {
                    if (wireType == 2) {
                        producerName = reader.readString();
                    } else {
                        reader.skip(wireType);
                    }
                }
                case 7 -> {
                    if (wireType != 2) {
                        throw new IllegalArgumentException("Campo graph inválido no ModelProto ONNX.");
                    }
                    byte[] graphBytes = reader.readLengthDelimitedBytes();
                    graph = parseGraph(graphBytes);
                }
                default -> reader.skip(wireType);
            }
        }

        if (irVersion < 1) {
            throw new IllegalArgumentException("Artefato ONNX inválido: ir_version ausente ou < 1.");
        }
        if (graph == null) {
            throw new IllegalArgumentException("Artefato ONNX inválido: grafo (field 7) ausente.");
        }
        if (graph.inputs().isEmpty() || graph.outputs().isEmpty()) {
            throw new IllegalArgumentException("Grafo ONNX deve declarar ao menos um input e um output.");
        }

        List<MlFieldSchema> inputSchemas = graph.inputs().stream()
            .map(name -> new MlFieldSchema(name, "float", true))
            .toList();
        List<MlFieldSchema> outputSchemas = graph.outputs().stream()
            .map(name -> new MlFieldSchema(name, "float", true))
            .toList();

        MlModelMetadata metadata = new MlModelMetadata(
            modelKey,
            versionNumber,
            MlModelFormat.ONNX,
            checksumSha256,
            onnxBytes.length,
            inputSchemas,
            outputSchemas,
            "ONNX-IR-" + irVersion + "(" + producerName + ")"
        );
        return new ParsedOnnxModel(metadata, graph);
    }

    private static ParsedGraph parseGraph(byte[] bytes) {
        String name = "graph";
        List<String> inputs = new ArrayList<>();
        List<String> outputs = new ArrayList<>();
        List<String> nodeOps = new ArrayList<>();
        Map<String, float[]> initializers = new LinkedHashMap<>();

        ProtoReader reader = new ProtoReader(bytes, 0, bytes.length);
        while (reader.hasRemaining()) {
            int tag = reader.readVarint32();
            int fieldNumber = tag >>> 3;
            int wireType = tag & 0x07;
            switch (fieldNumber) {
                case 1 -> {
                    if (wireType == 2) {
                        nodeOps.add(parseNodeOpType(reader.readLengthDelimitedBytes()));
                    }
                }
                case 2 -> {
                    if (wireType == 2) {
                        name = reader.readString();
                    }
                }
                case 5 -> {
                    if (wireType == 2) {
                        TensorEntry tensor = parseTensor(reader.readLengthDelimitedBytes());
                        if (tensor != null) {
                            initializers.put(tensor.name(), tensor.values());
                        }
                    }
                }
                case 11 -> {
                    if (wireType == 2) {
                        String inputName = parseValueInfoName(reader.readLengthDelimitedBytes());
                        if (!inputName.isBlank()) {
                            inputs.add(inputName);
                        }
                    }
                }
                case 12 -> {
                    if (wireType == 2) {
                        String outputName = parseValueInfoName(reader.readLengthDelimitedBytes());
                        if (!outputName.isBlank()) {
                            outputs.add(outputName);
                        }
                    }
                }
                default -> reader.skip(wireType);
            }
        }
        return new ParsedGraph(name, List.copyOf(inputs), List.copyOf(outputs), List.copyOf(nodeOps), Map.copyOf(initializers));
    }

    private static String parseValueInfoName(byte[] bytes) {
        ProtoReader reader = new ProtoReader(bytes, 0, bytes.length);
        while (reader.hasRemaining()) {
            int tag = reader.readVarint32();
            int fieldNumber = tag >>> 3;
            int wireType = tag & 0x07;
            if (fieldNumber == 1 && wireType == 2) {
                return reader.readString();
            }
            reader.skip(wireType);
        }
        return "";
    }

    private static String parseNodeOpType(byte[] bytes) {
        ProtoReader reader = new ProtoReader(bytes, 0, bytes.length);
        while (reader.hasRemaining()) {
            int tag = reader.readVarint32();
            int fieldNumber = tag >>> 3;
            int wireType = tag & 0x07;
            if (fieldNumber == 4 && wireType == 2) {
                return reader.readString();
            }
            reader.skip(wireType);
        }
        return "Identity";
    }

    private static TensorEntry parseTensor(byte[] bytes) {
        String name = "";
        List<Float> floatList = new ArrayList<>();
        byte[] rawData = null;

        ProtoReader reader = new ProtoReader(bytes, 0, bytes.length);
        while (reader.hasRemaining()) {
            int tag = reader.readVarint32();
            int fieldNumber = tag >>> 3;
            int wireType = tag & 0x07;
            switch (fieldNumber) {
                case 8 -> {
                    if (wireType == 2) {
                        name = reader.readString();
                    }
                }
                case 4 -> {
                    if (wireType == 2) {
                        byte[] packed = reader.readLengthDelimitedBytes();
                        ByteBuffer buf = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);
                        while (buf.remaining() >= 4) {
                            floatList.add(buf.getFloat());
                        }
                    }
                }
                case 9 -> {
                    if (wireType == 2) {
                        rawData = reader.readLengthDelimitedBytes();
                    }
                }
                default -> reader.skip(wireType);
            }
        }
        if (name.isBlank()) {
            return null;
        }
        float[] values;
        if (rawData != null && rawData.length >= 4) {
            ByteBuffer buf = ByteBuffer.wrap(rawData).order(ByteOrder.LITTLE_ENDIAN);
            values = new float[rawData.length / 4];
            for (int i = 0; i < values.length; i++) {
                values[i] = buf.getFloat();
            }
        } else {
            values = new float[floatList.size()];
            for (int i = 0; i < floatList.size(); i++) {
                values[i] = floatList.get(i);
            }
        }
        return new TensorEntry(name, values);
    }

    public record ParsedOnnxModel(MlModelMetadata metadata, ParsedGraph graph) {
    }

    public record ParsedGraph(
        String name,
        List<String> inputs,
        List<String> outputs,
        List<String> nodeOps,
        Map<String, float[]> initializers
    ) {
    }

    private record TensorEntry(String name, float[] values) {
    }

    private static final class ProtoReader {
        private final byte[] data;
        private int pos;
        private final int limit;

        ProtoReader(byte[] data, int offset, int length) {
            this.data = data;
            this.pos = offset;
            this.limit = offset + length;
        }

        boolean hasRemaining() {
            return pos < limit;
        }

        int readVarint32() {
            long val = readVarint64();
            return (int) val;
        }

        long readVarint64() {
            long result = 0;
            int shift = 0;
            while (shift < 64) {
                if (pos >= limit) {
                    throw new IllegalArgumentException("Protobuf ONNX truncado ao ler varint.");
                }
                byte b = data[pos++];
                result |= (long) (b & 0x7F) << shift;
                if ((b & 0x80) == 0) {
                    return result;
                }
                shift += 7;
            }
            throw new IllegalArgumentException("Varint Protobuf ONNX inválido.");
        }

        byte[] readLengthDelimitedBytes() {
            int length = readVarint32();
            if (length < 0 || pos + length > limit) {
                throw new IllegalArgumentException("Campo length-delimited truncado no Protobuf ONNX.");
            }
            byte[] slice = new byte[length];
            System.arraycopy(data, pos, slice, 0, length);
            pos += length;
            return slice;
        }

        String readString() {
            return new String(readLengthDelimitedBytes(), StandardCharsets.UTF_8);
        }

        void skip(int wireType) {
            switch (wireType) {
                case 0 -> readVarint64();
                case 1 -> ensureAdvance(8);
                case 2 -> ensureAdvance(readVarint32());
                case 5 -> ensureAdvance(4);
                default -> throw new IllegalArgumentException("Wire type protobuf ONNX não suportado: " + wireType);
            }
        }

        private void ensureAdvance(int count) {
            if (count < 0 || pos + count > limit) {
                throw new IllegalArgumentException("Payload protobuf ONNX truncado.");
            }
            pos += count;
        }
    }
}
