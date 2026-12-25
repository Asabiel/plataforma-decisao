package com.plataformadecisao.core.experiment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Objects;

/**
 * Roteador determinístico de tráfego para experimentos SPLIT (Champion/Challenger) (RN-023).
 * Mesma {@code routingKey} para o mesmo {@code experimentId} cai sempre no mesmo bucket {@code 0..99}.
 */
public final class DeterministicTrafficSplitter {

    private DeterministicTrafficSplitter() {
    }

    public static DecisionVariant selectVariant(
        ExperimentPolicy policy,
        String explicitRoutingKey,
        Map<String, Object> input,
        String correlationId
    ) {
        Objects.requireNonNull(policy, "ExperimentPolicy é obrigatória.");
        if (policy.status() != ExperimentStatus.ACTIVE || policy.mode() == ExperimentMode.SHADOW) {
            return DecisionVariant.CHAMPION;
        }
        String routingKey = resolveRoutingKey(policy.routingKeyField(), explicitRoutingKey, input, correlationId);
        if (routingKey == null) {
            return DecisionVariant.CHAMPION;
        }
        int bucket = computeBucket(policy.experimentId(), routingKey);
        return bucket < policy.challengerPercentage() ? DecisionVariant.CHALLENGER : DecisionVariant.CHAMPION;
    }

    public static int computeBucket(String experimentId, String routingKey) {
        String key = (experimentId == null ? "" : experimentId) + ":" + (routingKey == null ? "" : routingKey);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(key.getBytes(StandardCharsets.UTF_8));
            int raw = ((hash[0] & 0xFF) << 24)
                | ((hash[1] & 0xFF) << 16)
                | ((hash[2] & 0xFF) << 8)
                | (hash[3] & 0xFF);
            long unsigned = Integer.toUnsignedLong(raw);
            return (int) (unsigned % 100L);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", ex);
        }
    }

    static String resolveRoutingKey(
        String routingKeyField,
        String explicitRoutingKey,
        Map<String, Object> input,
        String correlationId
    ) {
        if (explicitRoutingKey != null && !explicitRoutingKey.isBlank()) {
            return explicitRoutingKey.trim();
        }
        if (routingKeyField != null && !routingKeyField.isBlank() && input != null) {
            Object fromInput = input.get(routingKeyField);
            if (fromInput != null) {
                String text = String.valueOf(fromInput).trim();
                if (!text.isEmpty()) {
                    return text;
                }
            }
        }
        if (correlationId != null && !correlationId.isBlank()) {
            return correlationId.trim();
        }
        return null;
    }
}
