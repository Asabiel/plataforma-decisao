package com.plataformadecisao.core.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Utilitário puro de mascaramento LGPD com suporte a paths aninhados ({@code a.b.c}), listas de objetos
 * e limite máximo de profundidade para evitar stack overflow em payloads hostis (RN-025).
 */
public final class PiiMasker {

    public static final String REDACTED_VALUE = "***";
    public static final String SHA256_PREFIX = "sha256:";
    public static final int MAX_DEPTH = 16;

    private PiiMasker() {
    }

    public static Map<String, Object> maskMap(
        Map<String, Object> source,
        Set<String> fieldPaths,
        MaskingStrategy strategy,
        String salt
    ) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        MaskingStrategy effectiveStrategy = strategy == null ? MaskingStrategy.REDACT : strategy;
        Set<String> effectivePaths = fieldPaths == null ? Set.of() : fieldPaths;
        String effectiveSalt = salt == null ? "" : salt;
        return maskMapRecursive(source, "", effectivePaths, effectiveStrategy, effectiveSalt, 0);
    }

    private static Map<String, Object> maskMapRecursive(
        Map<?, ?> source,
        String prefix,
        Set<String> fieldPaths,
        MaskingStrategy strategy,
        String salt,
        int depth
    ) {
        if (depth >= MAX_DEPTH) {
            return Map.of();
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            String key = String.valueOf(entry.getKey());
            String fullPath = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = entry.getValue();

            if (value == null) {
                copy.put(key, null);
                continue;
            }
            if (strategy != MaskingStrategy.NONE && (fieldPaths.contains(fullPath) || fieldPaths.contains(key))) {
                copy.put(key, applyStrategy(value, strategy, salt));
            } else {
                copy.put(key, maskNestedValue(value, fullPath, fieldPaths, strategy, salt, depth + 1));
            }
        }
        return Collections.unmodifiableMap(copy);
    }

    private static Object maskNestedValue(
        Object value,
        String path,
        Set<String> fieldPaths,
        MaskingStrategy strategy,
        String salt,
        int depth
    ) {
        if (value instanceof Map<?, ?> nestedMap) {
            return maskMapRecursive(nestedMap, path, fieldPaths, strategy, salt, depth);
        }
        if (value instanceof List<?> list) {
            if (depth >= MAX_DEPTH) {
                return List.of();
            }
            List<Object> copied = new ArrayList<>(list.size());
            for (Object item : list) {
                if (item == null) {
                    copied.add(null);
                } else {
                    copied.add(maskNestedValue(item, path, fieldPaths, strategy, salt, depth + 1));
                }
            }
            return Collections.unmodifiableList(copied);
        }
        return value;
    }

    private static Object applyStrategy(Object value, MaskingStrategy strategy, String salt) {
        if (strategy == MaskingStrategy.REDACT) {
            return REDACTED_VALUE;
        }
        if (strategy == MaskingStrategy.SHA256_HASH) {
            return SHA256_PREFIX + sha256Hex(salt + ":" + value);
        }
        return value;
    }

    static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", ex);
        }
    }
}
