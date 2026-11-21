package com.plataformadecisao.core.publication;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.NumericValues;
import com.plataformadecisao.core.rule.RuleCondition;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Calcula checksum SHA-256 canônico e determinístico sobre {@link EngineContract} + {@link RuleDefinition}.
 * Normaliza números finitos ({@code 1000.00 == 1000}) e ordena chaves de mapas para garantir
 * verificação íntegra entre publicação no Control Plane e runtime (RN-006).
 */
public final class RuleSnapshotChecksum {

    private static final HexFormat HEX = HexFormat.of();

    private RuleSnapshotChecksum() {
    }

    public static String computeSha256(EngineContract contract, RuleDefinition ruleDefinition) {
        Objects.requireNonNull(contract, "O EngineContract é obrigatório para cálculo do checksum.");
        Objects.requireNonNull(ruleDefinition, "A RuleDefinition é obrigatória para cálculo do checksum.");

        StringBuilder canonical = new StringBuilder(512);
        appendContract(canonical, contract);
        switch (ruleDefinition) {
            case DecisionTableDefinition table -> appendDecisionTable(canonical, table);
        }

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HEX.formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", ex);
        }
    }

    private static void appendContract(StringBuilder out, EngineContract contract) {
        out.append("contract{inputs[");
        for (InputFieldDefinition field : contract.inputFields()) {
            appendString(out, field.name());
            out.append(':');
            appendString(out, field.type().name());
            out.append(':').append(field.required()).append(':');
            appendNullableString(out, field.description());
            out.append(';');
        }
        out.append("]outputs[");
        for (OutputFieldDefinition field : contract.outputFields()) {
            appendString(out, field.name());
            out.append(':');
            appendString(out, field.type().name());
            out.append(':');
            appendNullableString(out, field.description());
            out.append(';');
        }
        out.append("]}");
    }

    private static void appendDecisionTable(StringBuilder out, DecisionTableDefinition table) {
        out.append("table{type=");
        appendString(out, table.ruleType());
        out.append(";hitPolicy=");
        appendString(out, table.hitPolicy().name());
        out.append(";rules[");
        for (DecisionRule rule : table.rules()) {
            appendRule(out, rule);
        }
        out.append("];defaultOutput=");
        appendMap(out, table.defaultOutput());
        out.append('}');
    }

    private static void appendRule(StringBuilder out, DecisionRule rule) {
        out.append("rule{id=");
        appendString(out, rule.id());
        out.append(";order=").append(rule.order());
        out.append(";priority=").append(rule.priority());
        out.append(";enabled=").append(rule.enabled());
        out.append(";description=");
        appendNullableString(out, rule.description());
        out.append(";conditions[");
        for (RuleCondition condition : rule.conditions()) {
            out.append("cond{");
            appendString(out, condition.field());
            out.append(':');
            appendString(out, condition.operator().name());
            out.append(':');
            appendValue(out, condition.value());
            out.append('}');
        }
        out.append("];outputs=");
        appendMap(out, rule.outputs());
        out.append('}');
    }

    private static void appendMap(StringBuilder out, Map<String, Object> map) {
        if (map == null) {
            out.append("NULL");
            return;
        }
        TreeMap<String, Object> sorted = new TreeMap<>(map);
        out.append("M{");
        for (Map.Entry<String, Object> entry : sorted.entrySet()) {
            appendString(out, entry.getKey());
            out.append('=');
            appendValue(out, entry.getValue());
            out.append(';');
        }
        out.append('}');
    }

    private static void appendValue(StringBuilder out, Object value) {
        if (value == null) {
            out.append("NULL");
            return;
        }
        Optional<BigDecimal> numeric = NumericValues.toFiniteBigDecimal(value);
        if (numeric.isPresent()) {
            BigDecimal normalized = numeric.get().compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO
                : numeric.get().stripTrailingZeros();
            out.append("N:").append(normalized.toPlainString());
            return;
        }
        if (value instanceof Boolean bool) {
            out.append("B:").append(bool);
            return;
        }
        if (value instanceof String str) {
            out.append("S:");
            appendString(out, str);
            return;
        }
        if (value instanceof List<?> list) {
            out.append("L[");
            for (Object item : list) {
                appendValue(out, item);
                out.append(',');
            }
            out.append(']');
            return;
        }
        if (value instanceof Map<?, ?> rawMap) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                sorted.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            appendMap(out, sorted);
            return;
        }
        out.append("O:");
        appendString(out, String.valueOf(value));
    }

    private static void appendNullableString(StringBuilder out, String value) {
        if (value == null) {
            out.append("NULL");
        } else {
            appendString(out, value);
        }
    }

    private static void appendString(StringBuilder out, String value) {
        out.append(value.length()).append(':').append(value);
    }
}
